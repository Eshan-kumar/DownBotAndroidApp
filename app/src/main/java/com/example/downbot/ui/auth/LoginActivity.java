package com.example.downbot.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import com.example.downbot.R;
import com.example.downbot.data.api.ApiClient;
import com.example.downbot.data.api.ApiErrorParser;
import com.example.downbot.data.model.ApiResponse;
import com.example.downbot.data.model.AuthPayload;
import com.example.downbot.data.model.LoginRequest;
import com.example.downbot.databinding.ActivityLoginBinding;
import com.example.downbot.ui.chat.ChatActivity;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LoginActivity extends AppCompatActivity {
    public static final String EXTRA_SESSION_MESSAGE = "extra_session_message";

    private ActivityLoginBinding binding;
    private ApiClient apiClient;
    private boolean pending;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        apiClient = ApiClient.getInstance(this);

        String sessionMessage = getIntent().getStringExtra(EXTRA_SESSION_MESSAGE);
        if (sessionMessage != null && !sessionMessage.isEmpty()) {
            showBanner(sessionMessage);
        }

        binding.submitButton.setOnClickListener(v -> submit());
        binding.registerLink.setOnClickListener(v -> {
            startActivity(new Intent(this, RegisterActivity.class));
            finish();
        });
        binding.passwordInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit();
                return true;
            }
            return false;
        });
    }

    private void submit() {
        if (pending) return;
        binding.emailLayout.setError(null);
        binding.passwordLayout.setError(null);
        binding.errorBanner.setVisibility(View.GONE);

        String email = binding.emailInput.getText() != null
                ? binding.emailInput.getText().toString().trim()
                : "";
        String password = binding.passwordInput.getText() != null
                ? binding.passwordInput.getText().toString()
                : "";

        boolean valid = true;
        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.emailLayout.setError("Enter a valid email address");
            valid = false;
        }
        if (password.isEmpty()) {
            binding.passwordLayout.setError("Enter your password");
            valid = false;
        }
        if (!valid) return;

        setLoading(true);
        apiClient.getRawAuthApi().login(new LoginRequest(email, password))
                .enqueue(new Callback<ApiResponse<AuthPayload>>() {
                    @Override
                    public void onResponse(
                            @NonNull Call<ApiResponse<AuthPayload>> call,
                            @NonNull Response<ApiResponse<AuthPayload>> response
                    ) {
                        if (isFinishing() || isDestroyed()) return;
                        setLoading(false);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().data != null
                                && response.body().data.accessToken != null) {
                            AuthPayload payload = response.body().data;
                            apiClient.getTokenStore().setSession(payload.user, payload.accessToken);
                            Intent intent = new Intent(LoginActivity.this, ChatActivity.class);
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(intent);
                        } else {
                            showBanner(ApiErrorParser.messageFrom(response));
                        }
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<ApiResponse<AuthPayload>> call,
                            @NonNull Throwable t
                    ) {
                        if (isFinishing() || isDestroyed()) return;
                        setLoading(false);
                        showBanner(ApiErrorParser.messageFrom(t));
                    }
                });
    }

    private void setLoading(boolean loading) {
        pending = loading;
        binding.submitButton.setEnabled(!loading);
        binding.submitButton.setText(loading ? R.string.login_pending : R.string.login_action);
    }

    private void showBanner(String message) {
        binding.errorBanner.setText(message);
        binding.errorBanner.setVisibility(View.VISIBLE);
    }
}
