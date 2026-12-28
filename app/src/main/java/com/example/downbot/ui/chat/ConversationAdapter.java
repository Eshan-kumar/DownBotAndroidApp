package com.example.downbot.ui.chat;

import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.example.downbot.R;
import com.example.downbot.data.model.Conversation;
import com.example.downbot.databinding.ItemConversationBinding;
import java.util.ArrayList;
import java.util.List;

public class ConversationAdapter extends RecyclerView.Adapter<ConversationAdapter.ViewHolder> {
    public interface OnConversationClickListener {
        void onConversationClick(Conversation conversation);
    }

    private final List<Conversation> items = new ArrayList<>();
    private final OnConversationClickListener listener;
    private String selectedId;

    public ConversationAdapter(OnConversationClickListener listener) {
        this.listener = listener;
    }

    public void setConversations(List<Conversation> conversations) {
        items.clear();
        if (conversations != null) {
            items.addAll(conversations);
        }
        notifyDataSetChanged();
    }

    public void prependIfAbsent(Conversation conversation) {
        if (conversation == null || conversation.id == null) return;
        for (Conversation item : items) {
            if (conversation.id.equals(item.id)) return;
        }
        items.add(0, conversation);
        notifyItemInserted(0);
    }

    public void setSelectedId(String selectedId) {
        this.selectedId = selectedId;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemConversationBinding binding = ItemConversationBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false
        );
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Conversation conversation = items.get(position);
        boolean active = conversation.id != null && conversation.id.equals(selectedId);

        holder.binding.conversationTitle.setText(conversation.getDisplayTitle());
        holder.binding.conversationTitle.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
        holder.binding.conversationTitle.setTextColor(ContextCompat.getColor(
                holder.itemView.getContext(),
                active ? R.color.downbot_forest : R.color.downbot_ink
        ));
        holder.binding.itemRoot.setBackgroundResource(
                active ? R.drawable.bg_sidebar_item_active : android.R.color.transparent
        );
        holder.itemView.setOnClickListener(v -> listener.onConversationClick(conversation));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ItemConversationBinding binding;

        ViewHolder(ItemConversationBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
