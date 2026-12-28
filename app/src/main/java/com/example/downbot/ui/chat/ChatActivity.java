package com.example.downbot.ui.chat;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.example.downbot.data.api.ApiClient;
import com.example.downbot.data.api.ApiErrorParser;
import com.example.downbot.data.api.SseChatClient;
import com.example.downbot.data.model.ApiResponse;
import com.example.downbot.data.model.Conversation;
import com.example.downbot.data.model.ConversationsPayload;
import com.example.downbot.data.model.Message;
import com.example.downbot.data.model.MessagesPayload;
import com.example.downbot.data.model.User;
import com.example.downbot.databinding.ActivityChatBinding;
import com.example.downbot.ui.auth.AccountActivity;
import com.example.downbot.ui.auth.LoginActivity;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ChatActivity extends AppCompatActivity {
    private ActivityChatBinding binding;
    private ApiClient apiClient;
    private SseChatClient sseChatClient;
    private ConversationAdapter conversationAdapter;
    private MessageAdapter messageAdapter;

    private String currentConversationId;
    private SseChatClient.StreamHandle activeStream;
    private boolean isStreaming;
    private Message streamingAssistantMessage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        apiClient = ApiClient.getInstance(this);
        sseChatClient = new SseChatClient(apiClient);

        setupSidebar();
        setupThread();
        setupComposer();
        renderUserFooter();
        loadConversations();
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderUserFooter();
    }

    @Override
    protected void onDestroy() {
        cancelStream();
        super.onDestroy();
    }

    private void setupSidebar() {
        conversationAdapter = new ConversationAdapter(conversation -> {
            binding.drawerLayout.closeDrawer(GravityCompat.START);
            if (conversation.id != null && !conversation.id.equals(currentConversationId)) {
                selectConversation(conversation);
            }
        });
        binding.conversationsRecycler.setLayoutManager(new LinearLayoutManager(this));
        binding.conversationsRecycler.setAdapter(conversationAdapter);

        binding.menuButton.setOnClickListener(v -> binding.drawerLayout.openDrawer(GravityCompat.START));
        binding.newChatButton.setOnClickListener(v -> startNewChat());
        binding.conversationsRetryButton.setOnClickListener(v -> loadConversations());
        binding.accountButton.setOnClickListener(v -> {
            binding.drawerLayout.closeDrawer(GravityCompat.START);
            startActivity(new Intent(this, AccountActivity.class));
        });
        binding.sidebarLogoutButton.setOnClickListener(v -> signOut());
    }

    private void setupThread() {
        messageAdapter = new MessageAdapter(this);
        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(false);
        binding.messagesRecycler.setLayoutManager(lm);
        binding.messagesRecycler.setAdapter(messageAdapter);
        binding.messagesRecycler.setItemAnimator(null);

        binding.messagesRetryButton.setOnClickListener(v -> {
            if (currentConversationId != null) {
                loadMessages(currentConversationId);
            }
        });
    }

    private void setupComposer() {
        binding.composerInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateSendButton();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        binding.sendButton.setOnClickListener(v -> sendCurrentMessage());
        updateSendButton();
    }

    private void renderUserFooter() {
        User user = apiClient.getTokenStore().getCurrentUser();
        String name = (user != null && user.name != null) ? user.name.trim() : "";
        binding.sidebarUserName.setText(name.isEmpty() ? "Account" : name);
        binding.sidebarAvatar.setText(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT));
    }

    private void updateSendButton() {
        CharSequence text = binding.composerInput.getText();
        boolean ready = !isStreaming && text != null && text.toString().trim().length() > 0;
        binding.sendButton.setEnabled(ready);
        binding.sendButton.setAlpha(ready ? 1.0f : 0.4f);
    }

    private void loadConversations() {
        binding.conversationsError.setVisibility(View.GONE);
        apiClient.getConversationApi().listConversations()
                .enqueue(new Callback<ApiResponse<ConversationsPayload>>() {
                    @Override
                    public void onResponse(
                            @NonNull Call<ApiResponse<ConversationsPayload>> call,
                            @NonNull Response<ApiResponse<ConversationsPayload>> response
                    ) {
                        if (isFinishing() || isDestroyed()) return;
                        if (response.isSuccessful() && response.body() != null
                                && response.body().data != null) {
                            List<Conversation> list = response.body().data.conversations != null
                                    ? response.body().data.conversations
                                    : Collections.emptyList();
                            conversationAdapter.setConversations(list);
                            binding.conversationsEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                        } else if (response.code() == 401) {
                            redirectToLogin("Your session has expired. Please sign in again.");
                        } else {
                            showConversationsError(ApiErrorParser.messageFrom(response));
                        }
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<ApiResponse<ConversationsPayload>> call,
                            @NonNull Throwable t
                    ) {
                        if (isFinishing() || isDestroyed()) return;
                        showConversationsError(ApiErrorParser.messageFrom(t));
                    }
                });
    }

    private void showConversationsError(String message) {
        binding.conversationsError.setVisibility(View.VISIBLE);
        binding.conversationsErrorText.setText(message);
    }

    private void startNewChat() {
        cancelStream();
        currentConversationId = null;
        conversationAdapter.setSelectedId(null);
        binding.headerTitle.setText("New conversation");
        messageAdapter.setMessages(Collections.emptyList());
        showThreadContent();
        binding.drawerLayout.closeDrawer(GravityCompat.START);
        updateSendButton();
    }

    private void selectConversation(Conversation conversation) {
        cancelStream();
        currentConversationId = conversation.id;
        conversationAdapter.setSelectedId(conversation.id);
        binding.headerTitle.setText(conversation.getDisplayTitle());
        loadMessages(conversation.id);
    }

    private void loadMessages(String conversationId) {
        binding.messagesLoading.setVisibility(View.VISIBLE);
        binding.messagesError.setVisibility(View.GONE);
        binding.emptyState.setVisibility(View.GONE);
        binding.messagesRecycler.setVisibility(View.GONE);

        apiClient.getConversationApi().getMessages(conversationId)
                .enqueue(new Callback<ApiResponse<MessagesPayload>>() {
                    @Override
                    public void onResponse(
                            @NonNull Call<ApiResponse<MessagesPayload>> call,
                            @NonNull Response<ApiResponse<MessagesPayload>> response
                    ) {
                        if (isFinishing() || isDestroyed()) return;
                        if (!conversationId.equals(currentConversationId)) return;

                        binding.messagesLoading.setVisibility(View.GONE);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().data != null) {
                            List<Message> messages = response.body().data.messages != null
                                    ? response.body().data.messages
                                    : Collections.emptyList();
                            messageAdapter.setMessages(messages);
                            showThreadContent();
                            scrollToBottom();
                        } else if (response.code() == 401) {
                            redirectToLogin("Your session has expired. Please sign in again.");
                        } else {
                            binding.messagesError.setVisibility(View.VISIBLE);
                            binding.messagesErrorText.setText(ApiErrorParser.messageFrom(response));
                        }
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<ApiResponse<MessagesPayload>> call,
                            @NonNull Throwable t
                    ) {
                        if (isFinishing() || isDestroyed()) return;
                        if (!conversationId.equals(currentConversationId)) return;
                        binding.messagesLoading.setVisibility(View.GONE);
                        binding.messagesError.setVisibility(View.VISIBLE);
                        binding.messagesErrorText.setText(ApiErrorParser.messageFrom(t));
                    }
                });
    }

    private void sendCurrentMessage() {
        if (isStreaming) return;
        Editable editable = binding.composerInput.getText();
        String content = editable != null ? editable.toString().trim() : "";
        if (content.isEmpty()) return;

        binding.composerInput.setText("");

        Message userMsg = new Message(UUID.randomUUID().toString(), Message.ROLE_USER, content);
        messageAdapter.addMessage(userMsg);

        Message assistantMsg = new Message(UUID.randomUUID().toString(), Message.ROLE_ASSISTANT, "");
        assistantMsg.isPending = true;
        assistantMsg.isStreaming = true;
        streamingAssistantMessage = assistantMsg;
        messageAdapter.addMessage(assistantMsg);

        showThreadContent();
        scrollToBottom();

        isStreaming = true;
        updateSendButton();

        activeStream = sseChatClient.sendMessage(content, currentConversationId, new SseChatClient.StreamListener() {
            @Override
            public void onConversation(String conversationId, String title) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || streamingAssistantMessage == null) return;
                    currentConversationId = conversationId;
                    binding.headerTitle.setText(title);
                    conversationAdapter.prependIfAbsent(new Conversation(conversationId, title, null));
                    conversationAdapter.setSelectedId(conversationId);
                    binding.conversationsEmpty.setVisibility(View.GONE);
                });
            }

            @Override
            public void onToken(String text) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || streamingAssistantMessage == null) return;
                    streamingAssistantMessage.isPending = false;
                    streamingAssistantMessage.content += text;
                    messageAdapter.updateLastMessage();
                    scrollToBottom();
                });
            }

            @Override
            public void onComplete() {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (streamingAssistantMessage != null) {
                        streamingAssistantMessage.isPending = false;
                        streamingAssistantMessage.isStreaming = false;
                        messageAdapter.updateLastMessage();
                        streamingAssistantMessage = null;
                    }
                    isStreaming = false;
                    activeStream = null;
                    updateSendButton();
                });
            }

            @Override
            public void onError(String message, boolean sessionExpired) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (sessionExpired) {
                        redirectToLogin(message);
                        return;
                    }
                    if (streamingAssistantMessage != null) {
                        streamingAssistantMessage.isPending = false;
                        streamingAssistantMessage.isStreaming = false;
                        streamingAssistantMessage.errorMessage = message;
                        messageAdapter.updateLastMessage();
                        streamingAssistantMessage = null;
                    }
                    isStreaming = false;
                    activeStream = null;
                    updateSendButton();
                    scrollToBottom();
                });
            }
        });
    }

    private void cancelStream() {
        if (activeStream != null) {
            activeStream.cancel();
            activeStream = null;
        }
        isStreaming = false;
        streamingAssistantMessage = null;
    }

    private void showThreadContent() {
        binding.messagesLoading.setVisibility(View.GONE);
        binding.messagesError.setVisibility(View.GONE);
        boolean empty = messageAdapter.getMessageCount() == 0;
        binding.emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.messagesRecycler.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void scrollToBottom() {
        int count = messageAdapter.getItemCount();
        if (count > 0) {
            binding.messagesRecycler.post(() -> binding.messagesRecycler.scrollToPosition(count - 1));
        }
    }

    private void signOut() {
        cancelStream();
        binding.sidebarLogoutButton.setEnabled(false);
        apiClient.getRawAuthApi().logout().enqueue(new Callback<ApiResponse<Map<String, Object>>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<Map<String, Object>>> call,
                    @NonNull Response<ApiResponse<Map<String, Object>>> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() || response.code() == 401) {
                    redirectToLogin(null);
                } else {
                    binding.sidebarLogoutButton.setEnabled(true);
                    Toast.makeText(ChatActivity.this, ApiErrorParser.messageFrom(response), Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ApiResponse<Map<String, Object>>> call,
                    @NonNull Throwable t
            ) {
                if (isFinishing() || isDestroyed()) return;
                binding.sidebarLogoutButton.setEnabled(true);
                Toast.makeText(ChatActivity.this, ApiErrorParser.messageFrom(t), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void redirectToLogin(String message) {
        cancelStream();
        apiClient.getTokenStore().clearAll();
        Intent intent = new Intent(this, LoginActivity.class);
        if (message != null) {
            intent.putExtra(LoginActivity.EXTRA_SESSION_MESSAGE, message);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
    }
}
