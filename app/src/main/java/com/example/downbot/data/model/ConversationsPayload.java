package com.example.downbot.data.model;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public class ConversationsPayload {
    @SerializedName("conversations")
    public List<Conversation> conversations;
}
