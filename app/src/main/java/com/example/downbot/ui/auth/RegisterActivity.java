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
import com.example.downbot.data.model.ApiError;
import com.example.downbot.data.model.ApiResponse;
import com.example.downbot.data.model.AuthPayload;
import com.example.downbot.data.model.RegisterRequest;
import com.example.downbot.databinding.ActivityRegisterBinding;
import com.example.downbot.ui.chat.ChatActivity;
import java.nio.charset.StandardCharsets;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class RegisterActivity extends AppCompatActivity {
    private ActivityRegisterBinding binding;
    private ApiClient apiClient;
    private boolean pending;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRegisterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        apiClient = ApiClient.getInstance(this);

        binding.submitButton.setOnClickListener(v -> submit());
        binding.loginLink.setOnClickListener(v -> {
            startActivity(new Intent(this, LoginActivity.class));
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
        binding.nameLayout.setError(null);
        binding.emailLayout.setError(null);
        binding.passwordLayout.setError(null);
        binding.errorBanner.setVisibility(View.GONE);

        String name = binding.nameInput.getText() != null
                ? binding.nameInput.getText().toString().trim()
                : "";
        String email = binding.emailInput.getText() != null
                ? binding.emailInput.getText().toString().trim()
                : "";
        String password = binding.passwordInput.getText() != null
                ? binding.passwordInput.getText().toString()
                : "";

        boolean valid = true;
        if (name.length() < 2 || name.length() > 50) {
            binding.nameLayout.setError("Name must be 2–50 characters");
            valid = false;
        }
        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.emailLayout.setError("Enter a valid email address");
            valid = false;
        }
        if (password.length() < 8) {
            binding.passwordLayout.setError("Use at least 8 characters");
            valid = false;
        } else if (!password.matches(".*[A-Za-z].*")) {
            binding.passwordLayout.setError("Include at least one letter");
            valid = false;
        } else if (!password.matches(".*\\d.*")) {
            binding.passwordLayout.setError("Include at least one number");
            valid = false;
        } else if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            binding.passwordLayout.setError("Password must be at most 72 bytes");
            valid = false;
        }
        if (!valid) return;

        setLoading(true);
        apiClient.getRawAuthApi().register(new RegisterRequest(name, email, password))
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
                            Intent intent = new Intent(RegisterActivity.this, ChatActivity.class);
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(intent);
                        } else {
                            handleApiError(response);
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

    private void handleApiError(Response<?> response) {
        ApiError error = ApiErrorParser.parse(response);
        if (error == null) {
            showBanner("Downbot is temporarily unavailable. Please try again.");
            return;
        }
        boolean mappedField = false;
        for (ApiError.FieldError fieldError : error.getErrors()) {
            if ("name".equals(fieldError.field)) {
                binding.nameLayout.setError(fieldError.message);
                mappedField = true;
            } else if ("email".equals(fieldError.field)) {
                binding.emailLayout.setError(fieldError.message);
                mappedField = true;
            } else if ("password".equals(fieldError.field)) {
                binding.passwordLayout.setError(fieldError.message);
                mappedField = true;
            }
        }
        if (!mappedField) {
            showBanner(error.message);
        }
    }

    private void setLoading(boolean loading) {
        pending = loading;
        binding.submitButton.setEnabled(!loading);
        binding.submitButton.setText(loading ? R.string.register_pending : R.string.register_action);
    }

    private void showBanner(String message) {
        binding.errorBanner.setText(message);
        binding.errorBanner.setVisibility(View.VISIBLE);
    }
}
