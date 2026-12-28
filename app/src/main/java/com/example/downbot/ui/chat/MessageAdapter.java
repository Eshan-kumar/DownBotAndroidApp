package com.example.downbot.ui.chat;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.downbot.data.model.Message;
import com.example.downbot.databinding.ItemMessageAssistantBinding;
import com.example.downbot.databinding.ItemMessageUserBinding;
import io.noties.markwon.Markwon;
import io.noties.markwon.ext.tables.TablePlugin;
import java.util.ArrayList;
import java.util.List;

public class MessageAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int TYPE_USER = 1;
    private static final int TYPE_ASSISTANT = 2;

    private final List<Message> items = new ArrayList<>();
    private final Markwon markwon;

    public MessageAdapter(Context context) {
        this.markwon = Markwon.builder(context)
                .usePlugin(TablePlugin.create(context))
                .build();
    }

    public void setMessages(List<Message> messages) {
        items.clear();
        if (messages != null) {
            for (Message m : messages) {
                if (Message.ROLE_USER.equals(m.role) || Message.ROLE_ASSISTANT.equals(m.role)) {
                    items.add(m);
                }
            }
        }
        notifyDataSetChanged();
    }

    public int addMessage(Message message) {
        items.add(message);
        int index = items.size() - 1;
        notifyItemInserted(index);
        return index;
    }

    public void updateLastMessage() {
        if (!items.isEmpty()) {
            notifyItemChanged(items.size() - 1);
        }
    }

    public int getMessageCount() {
        return items.size();
    }

    @Override
    public int getItemViewType(int position) {
        return Message.ROLE_USER.equals(items.get(position).role) ? TYPE_USER : TYPE_ASSISTANT;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_USER) {
            return new UserViewHolder(ItemMessageUserBinding.inflate(inflater, parent, false));
        }
        return new AssistantViewHolder(ItemMessageAssistantBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Message message = items.get(position);
        if (holder instanceof UserViewHolder) {
            ((UserViewHolder) holder).binding.userMessageText.setText(
                    message.content != null ? message.content : ""
            );
        } else if (holder instanceof AssistantViewHolder) {
            ItemMessageAssistantBinding b = ((AssistantViewHolder) holder).binding;
            boolean hasContent = message.content != null && !message.content.isEmpty();

            b.thinkingRow.setVisibility(message.isPending && !hasContent ? View.VISIBLE : View.GONE);

            if (hasContent) {
                b.assistantMessageText.setVisibility(View.VISIBLE);
                markwon.setMarkdown(b.assistantMessageText, message.content);
            } else {
                b.assistantMessageText.setVisibility(View.GONE);
                b.assistantMessageText.setText("");
            }

            if (message.errorMessage != null && !message.errorMessage.isEmpty()) {
                b.assistantErrorText.setVisibility(View.VISIBLE);
                b.assistantErrorText.setText(message.errorMessage);
            } else {
                b.assistantErrorText.setVisibility(View.GONE);
            }
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class UserViewHolder extends RecyclerView.ViewHolder {
        final ItemMessageUserBinding binding;

        UserViewHolder(ItemMessageUserBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }

    static class AssistantViewHolder extends RecyclerView.ViewHolder {
        final ItemMessageAssistantBinding binding;

        AssistantViewHolder(ItemMessageAssistantBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
