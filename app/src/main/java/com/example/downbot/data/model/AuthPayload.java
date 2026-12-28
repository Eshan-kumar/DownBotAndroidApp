package com.example.downbot.data.model;

import com.google.gson.annotations.SerializedName;

public class AuthPayload {
    @SerializedName("user")
    public User user;

    @SerializedName("accessToken")
    public String accessToken;
}
