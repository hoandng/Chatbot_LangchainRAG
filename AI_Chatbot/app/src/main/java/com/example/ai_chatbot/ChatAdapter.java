package com.example.ai_chatbot;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class ChatAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_USER = 1;
    private static final int TYPE_BOT = 2;

    private final List<Message> items = new ArrayList<>();

    public void addMessage(Message msg) {
        items.add(msg);
        notifyItemInserted(items.size() - 1);
    }

    @Override
    public int getItemViewType(int position) {
        return items.get(position).getSender() == Message.Sender.USER ? TYPE_USER : TYPE_BOT;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_USER) {
            View v = inf.inflate(R.layout.item_message_user, parent, false);
            return new UserVH(v);
        } else {
            View v = inf.inflate(R.layout.item_message_bot, parent, false);
            return new BotVH(v);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Message m = items.get(position);
        if (holder instanceof UserVH) {
            ((UserVH) holder).text.setText(m.getText());
        } else if (holder instanceof BotVH) {
            ((BotVH) holder).text.setText(m.getText());
        }
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class UserVH extends RecyclerView.ViewHolder {
        TextView text;
        UserVH(@NonNull View itemView) {
            super(itemView);
            text = itemView.findViewById(R.id.messageText);
        }
    }

    static class BotVH extends RecyclerView.ViewHolder {
        TextView text;
        BotVH(@NonNull View itemView) {
            super(itemView);
            text = itemView.findViewById(R.id.messageText);
        }
    }
}
