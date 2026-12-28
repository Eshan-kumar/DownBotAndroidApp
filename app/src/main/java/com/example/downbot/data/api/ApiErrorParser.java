package com.example.downbot.data.api;

import com.example.downbot.data.model.ApiError;
import com.google.gson.Gson;
import java.io.IOException;
import okhttp3.ResponseBody;
import retrofit2.Response;

public final class ApiErrorParser {
    private static final Gson GSON = new Gson();

    private ApiErrorParser() {}

    public static ApiError parse(Response<?> response) {
        if (response == null) return null;
        ResponseBody errorBody = response.errorBody();
        if (errorBody == null) return null;
        try {
            String raw = errorBody.string();
            return parseJson(raw);
        } catch (IOException e) {
            return null;
        }
    }

    public static ApiError parseJson(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        try {
            ApiError error = GSON.fromJson(raw, ApiError.class);
            if (error != null && error.message != null && !error.message.trim().isEmpty()) {
                return error;
            }
        } catch (Exception ignored) {
            // Fall through to generic message.
        }
        return null;
    }

    public static String messageFrom(Response<?> response) {
        ApiError error = parse(response);
        if (error != null) return error.message;
        return "Downbot is temporarily unavailable. Please try again.";
    }

    public static String messageFrom(Throwable throwable) {
        if (throwable instanceof IOException) {
            return "We could not reach Downbot. Check your connection and server status.";
        }
        return "Something went wrong. Please try again.";
    }
}
