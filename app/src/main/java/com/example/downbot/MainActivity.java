package com.example.downbot;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import com.example.downbot.data.api.ApiClient;
import com.example.downbot.data.api.ApiErrorParser;
import com.example.downbot.data.model.ApiResponse;
import com.example.downbot.data.model.AuthPayload;
import com.example.downbot.databinding.ActivityMainBinding;
import com.example.downbot.ui.auth.LoginActivity;
import com.example.downbot.ui.chat.ChatActivity;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Session gate launcher: restores an existing refresh cookie into an access token
 * and routes to ChatActivity or LoginActivity. Shows a retry state on outages.
 */
public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;
    private ApiClient apiClient;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        apiClient = ApiClient.getInstance(this);
        binding.retryButton.setOnClickListener(v -> checkSession());

        checkSession();
    }

    private void checkSession() {
        String existingCookie = apiClient.getTokenStore().getRefreshCookieHeader();
        if (existingCookie == null || existingCookie.isEmpty()) {
            goToLogin();
            return;
        }

        binding.loadingGroup.setVisibility(View.VISIBLE);
        binding.errorGroup.setVisibility(View.GONE);

        apiClient.getRawAuthApi().refresh().enqueue(new Callback<ApiResponse<AuthPayload>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<AuthPayload>> call,
                    @NonNull Response<ApiResponse<AuthPayload>> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null
                        && response.body().data != null
                        && response.body().data.accessToken != null) {
                    AuthPayload payload = response.body().data;
                    apiClient.getTokenStore().setSession(payload.user, payload.accessToken);
                    goToChat();
                } else if (response.code() == 401) {
                    apiClient.getTokenStore().clearAll();
                    goToLogin();
                } else {
                    showError(ApiErrorParser.messageFrom(response));
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ApiResponse<AuthPayload>> call,
                    @NonNull Throwable t
            ) {
                if (isFinishing() || isDestroyed()) return;
                showError(ApiErrorParser.messageFrom(t));
            }
        });
    }

    private void showError(String message) {
        binding.loadingGroup.setVisibility(View.GONE);
        binding.errorGroup.setVisibility(View.VISIBLE);
        binding.errorText.setText(message);
    }

    private void goToLogin() {
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    private void goToChat() {
        startActivity(new Intent(this, ChatActivity.class));
        finish();
    }
}
