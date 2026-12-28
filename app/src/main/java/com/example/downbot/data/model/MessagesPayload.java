package com.example.downbot.data.model;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public class MessagesPayload {
    @SerializedName("messages")
    public List<Message> messages;
}
