package com.example.downbot.data.api;

import com.example.downbot.data.model.ApiResponse;
import com.example.downbot.data.model.ConversationsPayload;
import com.example.downbot.data.model.MessagesPayload;
import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Path;

public interface ConversationApi {
    @GET("conversation")
    Call<ApiResponse<ConversationsPayload>> listConversations();

    @GET("conversation/messages/{conversationId}")
    Call<ApiResponse<MessagesPayload>> getMessages(@Path("conversationId") String conversationId);
}
