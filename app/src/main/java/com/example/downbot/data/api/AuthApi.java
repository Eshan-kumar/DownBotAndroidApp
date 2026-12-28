package com.example.downbot.data.api;

import com.example.downbot.data.model.ApiResponse;
import com.example.downbot.data.model.AuthPayload;
import com.example.downbot.data.model.LoginRequest;
import com.example.downbot.data.model.RegisterRequest;
import com.example.downbot.data.model.UserPayload;
import java.util.Map;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;

public interface AuthApi {
    @POST("auth/register")
    Call<ApiResponse<AuthPayload>> register(@Body RegisterRequest body);

    @POST("auth/login")
    Call<ApiResponse<AuthPayload>> login(@Body LoginRequest body);

    @POST("auth/refresh")
    Call<ApiResponse<AuthPayload>> refresh();

    @POST("auth/logout")
    Call<ApiResponse<Map<String, Object>>> logout();

    @GET("auth/me")
    Call<ApiResponse<UserPayload>> me();
}
