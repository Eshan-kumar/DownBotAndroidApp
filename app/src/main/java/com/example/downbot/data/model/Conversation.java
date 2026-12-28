package com.example.downbot.data.model;

import com.google.gson.annotations.SerializedName;

public class Conversation {
    @SerializedName(value = "_id", alternate = {"id"})
    public String id;

    @SerializedName("user")
    public String user;

    @SerializedName("title")
    public String title;

    @SerializedName("lastMessage")
    public String lastMessage;

    @SerializedName("createdAt")
    public String createdAt;

    @SerializedName("lastUpdate")
    public String lastUpdate;

    public Conversation() {}

    public Conversation(String id, String title, String createdAt) {
        this.id = id;
        this.title = title;
        this.createdAt = createdAt;
    }

    public String getDisplayTitle() {
        return (title != null && !title.trim().isEmpty()) ? title.trim() : "New conversation";
    }
}
