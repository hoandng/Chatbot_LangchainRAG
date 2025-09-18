package com.example.ai_chatbot;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;

import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.navigation.NavigationView;
import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class MainActivity extends AppCompatActivity {

    // ===== UI =====
    private RecyclerView recyclerView;
    private EditText inputEditText;
    private Button sendButton;
    private ChatAdapter adapter;

    // ===== Networking =====
    private final OkHttpClient http = new OkHttpClient();
    private final Gson gson = new Gson();
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    //Endpoints
    private static final String CHAT_ENDPOINT         = "http://10.0.2.2:8000/ask";
    private static final String INGEST_URLS_ENDPOINT  = "http://10.0.2.2:8000/ingest_urls";
    private static final String INGEST_FILE_ENDPOINT  = "http://10.0.2.2:8000/ingest_file";

    // File picker request code
    private static final int REQ_PICK_FILE = 2025;

    // ===== Lifecycle =====
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // 1) Drawer + Toolbar (hamburger)
        DrawerLayout drawerLayout = findViewById(R.id.drawerLayout);
        NavigationView navigationView = findViewById(R.id.navigationView);
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                this, drawerLayout, toolbar,
                R.string.navigation_drawer_open, R.string.navigation_drawer_close
        );
        drawerLayout.addDrawerListener(toggle);
        toggle.syncState();

        navigationView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_ingest_url) {
                drawerLayout.closeDrawer(GravityCompat.START);
                showUrlDialog();
                return true;
            } else if (id == R.id.nav_ingest_file) {
                drawerLayout.closeDrawer(GravityCompat.START);
                pickFileForIngest();
                return true;
            }
            return false;
        });

        // 2) Chat UI
        recyclerView   = findViewById(R.id.recyclerView);
        inputEditText  = findViewById(R.id.inputEditText);
        sendButton     = findViewById(R.id.sendButton);

        adapter = new ChatAdapter();
        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        recyclerView.setLayoutManager(lm);
        recyclerView.setAdapter(adapter);

        // Send bằng nút hoặc Enter
        sendButton.setOnClickListener(v -> sendCurrentMessage());
        inputEditText.setOnEditorActionListener((v, actionId, event) -> {
            boolean isEnter = event != null &&
                    event.getKeyCode() == KeyEvent.KEYCODE_ENTER &&
                    event.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId == EditorInfo.IME_ACTION_SEND || isEnter) {
                sendCurrentMessage();
                return true;
            }
            return false;
        });
    }

    // ========================= Chat =========================
    private void sendCurrentMessage() {
        String text = inputEditText.getText().toString().trim();
        if (text.isEmpty()) return;

        // Hiển thị ngay tin của user
        adapter.addMessage(new Message(text, Message.Sender.USER));
        recyclerView.scrollToPosition(adapter.getItemCount() - 1);
        inputEditText.setText("");

        // Body đúng schema: { "question": "..." }
        AskRequest payload = new AskRequest(text);
        String json = gson.toJson(payload);

        Request req = new Request.Builder()
                .url(CHAT_ENDPOINT)
                .post(RequestBody.create(json, JSON))
                .build();

        http.newCall(req).enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> {
                    adapter.addMessage(new Message("(Lỗi mạng: " + e.getMessage() + ")", Message.Sender.BOT));
                    recyclerView.scrollToPosition(adapter.getItemCount() - 1);
                });
            }

            @Override public void onResponse(Call call, Response response) throws IOException {
                String ans;
                String bodyStr = response.body() != null ? response.body().string() : "";
                if (!response.isSuccessful()) {
                    // Hiển thị mã lỗi + chi tiết server trả
                    ans = "(HTTP " + response.code() + ") " + bodyStr;
                } else {
                    try {
                        AskResponse resp = gson.fromJson(bodyStr, AskResponse.class);
                        ans = (resp != null && resp.answer != null) ? resp.answer : bodyStr;
                    } catch (Exception parseEx) {
                        // Nếu server trả text thuần
                        ans = bodyStr;
                    }
                }
                final String finalAns = ans;
                runOnUiThread(() -> {
                    adapter.addMessage(new Message(finalAns, Message.Sender.BOT));
                    recyclerView.scrollToPosition(adapter.getItemCount() - 1);
                });
            }
        });
    }

    // DTO khớp với /ask
    static class AskRequest {
        @SerializedName("question") String question;
        AskRequest(String question) { this.question = question; }
    }
    static class AskResponse { @SerializedName("answer") String answer; }

    // ===================== Ingest from URLs =====================
    private void showUrlDialog() {
        final EditText input = new EditText(this);
        input.setHint("Mỗi dòng 1 URL");
        input.setMinLines(3);

        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Crawl từ URL")
                .setView(input)
                .setPositiveButton("Gửi", (d, w) -> {
                    String raw = input.getText().toString();
                    // Chuẩn hoá: cắt dòng trống, trim
                    String[] lines = raw.split("\\r?\\n");
                    List<String> list = new ArrayList<>();
                    for (String s : lines) {
                        if (s != null) {
                            s = s.trim();
                            if (!s.isEmpty()) list.add(s);
                        }
                    }
                    if (list.isEmpty()) {
                        adapter.addMessage(new Message("(Không có URL hợp lệ)", Message.Sender.BOT));
                        return;
                    }
                    ingestUrls(list.toArray(new String[0]));
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    // Body đúng: { "urls": ["...", "..."] }
    private void ingestUrls(String[] urls) {
        String json = gson.toJson(new IngestUrlsBody(urls));
        Request req = new Request.Builder()
                .url(INGEST_URLS_ENDPOINT)
                .post(RequestBody.create(json, JSON))
                .build();

        http.newCall(req).enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> adapter.addMessage(new Message("(Ingest URLs lỗi: " + e.getMessage() + ")", Message.Sender.BOT)));
            }
            @Override public void onResponse(Call call, Response response) throws IOException {
                String resp = response.body() != null ? response.body().string() : "";
                runOnUiThread(() -> adapter.addMessage(new Message("Success: " + response.code() + " - " + resp, Message.Sender.BOT)));
            }
        });
    }

    // DTO khớp /ingest_urls
    static class IngestUrlsBody {
        @SerializedName("urls") String[] urls;
        IngestUrlsBody(String[] urls) { this.urls = urls; }
    }

    // ===================== Ingest from File =====================
    private void pickFileForIngest() {
        // ACTION_OPEN_DOCUMENT cho phép chọn từ Storage Access Framework
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        // Chấp nhận PDF/TXT/MD (có thể mở rộng)
        String[] mimeTypes = new String[]{"application/pdf", "text/plain", "text/markdown"};
        intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
        startActivityForResult(intent, REQ_PICK_FILE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_FILE && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) uploadFileToIngest(uri);
        }
    }

    private void uploadFileToIngest(Uri uri) {
        String displayName = getDisplayName(uri);
        if (displayName == null) displayName = "upload.bin";

        try (InputStream is = getContentResolver().openInputStream(uri)) {
            // Đọc toàn bộ bytes (tương thích mọi API)
            byte[] bytes = readAllBytesCompat(is);

            // MIME type từ ContentResolver; fallback nếu null
            String mime = getContentResolver().getType(uri);
            if (mime == null || mime.trim().isEmpty()) mime = "application/octet-stream";

            RequestBody fileBody = RequestBody.create(bytes, MediaType.parse(mime));
            MultipartBody multipart = new MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("file", displayName, fileBody)
                    .build();

            Request req = new Request.Builder()
                    .url(INGEST_FILE_ENDPOINT)
                    .post(multipart)
                    .build();

            http.newCall(req).enqueue(new Callback() {
                @Override public void onFailure(Call call, IOException e) {
                    runOnUiThread(() ->
                            adapter.addMessage(new Message("(Ingest file lỗi: " + e.getMessage() + ")", Message.Sender.BOT)));
                }
                @Override public void onResponse(Call call, Response response) throws IOException {
                    String body = response.body() != null ? response.body().string() : "";
                    runOnUiThread(() ->
                            adapter.addMessage(new Message("Ingest file: " + response.code() + " - " + body, Message.Sender.BOT)));
                }
            });

        } catch (Exception e) {
            adapter.addMessage(new Message("(Không đọc được file: " + e.getMessage() + ")", Message.Sender.BOT));
        }
    }

    // Lấy tên hiển thị của file từ SAF (nếu có)
    private @Nullable String getDisplayName(Uri uri) {
        Cursor c = getContentResolver().query(uri, null, null, null, null);
        if (c != null) {
            int nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
            String n = null;
            if (nameIdx >= 0 && c.moveToFirst()) n = c.getString(nameIdx);
            c.close();
            return n;
        }
        return null;
    }

    // Đọc toàn bộ InputStream cho mọi API (thay vì is.readAllBytes())
    private static byte[] readAllBytesCompat(InputStream is) throws IOException {
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int n;
        while ((n = is.read(chunk)) != -1) buf.write(chunk, 0, n);
        return buf.toByteArray();
    }
}
