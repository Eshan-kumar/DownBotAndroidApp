package com.example.downbot.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import com.example.downbot.R;
import com.example.downbot.data.api.ApiClient;
import com.example.downbot.data.api.ApiErrorParser;
import com.example.downbot.data.model.ApiResponse;
import com.example.downbot.data.model.User;
import com.example.downbot.data.model.UserPayload;
import com.example.downbot.databinding.ActivityAccountBinding;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AccountActivity extends AppCompatActivity {
    private ActivityAccountBinding binding;
    private ApiClient apiClient;
    private boolean pending;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAccountBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        apiClient = ApiClient.getInstance(this);
        renderUser(apiClient.getTokenStore().getCurrentUser());

        binding.backButton.setOnClickListener(v -> finish());
        binding.refreshButton.setOnClickListener(v -> reloadProfile());
        binding.signOutButton.setOnClickListener(v -> signOut());
    }

    private void renderUser(User user) {
        String name = (user != null && user.name != null) ? user.name.trim() : "";
        String firstName = name.isEmpty() ? "there" : name.split("\\s+")[0];
        binding.greetingText.setText("You're home, " + firstName + ".");
        binding.avatarInitial.setText(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT));
        binding.nameValue.setText(name.isEmpty() ? "—" : name);
        binding.emailValue.setText((user != null && user.email != null) ? user.email : "—");
        binding.memberSinceValue.setText(formatDate(user != null ? user.createdAt : null));
    }

    private String formatDate(String iso) {
        if (iso == null || iso.isEmpty()) return "—";
        try {
            SimpleDateFormat parser = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            parser.setTimeZone(TimeZone.getTimeZone("UTC"));
            String trimmed = iso.length() >= 19 ? iso.substring(0, 19) : iso;
            Date date = parser.parse(trimmed);
            if (date == null) return iso;
            return new SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()).format(date);
        } catch (Exception e) {
            return iso;
        }
    }

    private void reloadProfile() {
        if (pending) return;
        pending = true;
        binding.errorBanner.setVisibility(View.GONE);
        binding.noticeText.setVisibility(View.GONE);
        binding.refreshButton.setText(R.string.refreshing_profile);

        apiClient.getAuthApi().me().enqueue(new Callback<ApiResponse<UserPayload>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<UserPayload>> call,
                    @NonNull Response<ApiResponse<UserPayload>> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                pending = false;
                binding.refreshButton.setText(R.string.refresh_profile);
                if (response.isSuccessful() && response.body() != null
                        && response.body().data != null
                        && response.body().data.user != null) {
                    User user = response.body().data.user;
                    apiClient.getTokenStore().setCurrentUser(user);
                    renderUser(user);
                    binding.noticeText.setText("Your account details are up to date.");
                    binding.noticeText.setVisibility(View.VISIBLE);
                } else if (response.code() == 401) {
                    forceToLogin("Your session has expired. Please sign in again.");
                } else {
                    showBanner(ApiErrorParser.messageFrom(response));
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ApiResponse<UserPayload>> call,
                    @NonNull Throwable t
            ) {
                if (isFinishing() || isDestroyed()) return;
                pending = false;
                binding.refreshButton.setText(R.string.refresh_profile);
                showBanner(ApiErrorParser.messageFrom(t));
            }
        });
    }

    private void signOut() {
        if (pending) return;
        pending = true;
        binding.errorBanner.setVisibility(View.GONE);
        binding.signOutButton.setEnabled(false);
        binding.signOutButton.setText(R.string.signing_out);

        apiClient.getRawAuthApi().logout().enqueue(new Callback<ApiResponse<Map<String, Object>>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<Map<String, Object>>> call,
                    @NonNull Response<ApiResponse<Map<String, Object>>> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() || response.code() == 401) {
                    forceToLogin(null);
                } else {
                    pending = false;
                    binding.signOutButton.setEnabled(true);
                    binding.signOutButton.setText(R.string.sign_out);
                    showBanner(ApiErrorParser.messageFrom(response));
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ApiResponse<Map<String, Object>>> call,
                    @NonNull Throwable t
            ) {
                if (isFinishing() || isDestroyed()) return;
                pending = false;
                binding.signOutButton.setEnabled(true);
                binding.signOutButton.setText(R.string.sign_out);
                showBanner(ApiErrorParser.messageFrom(t));
            }
        });
    }

    private void forceToLogin(String message) {
        apiClient.getTokenStore().clearAll();
        Intent intent = new Intent(this, LoginActivity.class);
        if (message != null) {
            intent.putExtra(LoginActivity.EXTRA_SESSION_MESSAGE, message);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
    }

    private void showBanner(String message) {
        binding.errorBanner.setText(message);
        binding.errorBanner.setVisibility(View.VISIBLE);
    }
}
