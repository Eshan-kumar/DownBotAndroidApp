package com.example.downbot.data.model;

import com.google.gson.annotations.SerializedName;

public class Message {
    public static final String ROLE_USER = "user";
    public static final String ROLE_ASSISTANT = "assistant";

    @SerializedName(value = "_id", alternate = {"id"})
    public String id;

    @SerializedName("role")
    public String role;

    @SerializedName("content")
    public String content;

    @SerializedName("conversation")
    public String conversation;

    @SerializedName("createdAt")
    public String createdAt;

    public boolean isStreaming;
    public boolean isPending;
    public String errorMessage;

    public Message() {}

    public Message(String id, String role, String content) {
        this.id = id;
        this.role = role;
        this.content = content;
    }
}
