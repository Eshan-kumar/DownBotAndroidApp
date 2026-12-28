package com.example.downbot.data.model;

import com.google.gson.annotations.SerializedName;
import java.util.Collections;
import java.util.List;

public class ApiError {
    @SerializedName("success")
    public boolean success;

    @SerializedName("message")
    public String message;

    @SerializedName("errors")
    public List<FieldError> errors;

    public List<FieldError> getErrors() {
        return errors != null ? errors : Collections.emptyList();
    }

    public static class FieldError {
        @SerializedName("field")
        public String field;

        @SerializedName("message")
        public String message;
    }
}
