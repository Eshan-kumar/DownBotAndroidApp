package com.example.downbot.data.api;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.example.downbot.BuildConfig;
import com.example.downbot.data.model.ApiResponse;
import com.example.downbot.data.model.AuthPayload;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import okhttp3.Authenticator;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.Route;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Shared singleton providing Retrofit APIs, persistent refresh cookies,
 * Bearer auth header injection, and single-flight 401 refresh/retry.
 */
public class ApiClient {
    private static volatile ApiClient instance;

    private final TokenStore tokenStore;
    private final TokenCookieJar cookieJar;
    private final Gson gson;
    private final OkHttpClient authHttpClient;
    private final OkHttpClient httpClient;
    private final OkHttpClient streamHttpClient;
    private final AuthApi rawAuthApi;
    private final AuthApi authApi;
    private final ConversationApi conversationApi;
    private final Object refreshLock = new Object();

    public static ApiClient getInstance(Context context) {
        if (instance == null) {
            synchronized (ApiClient.class) {
                if (instance == null) {
                    instance = new ApiClient(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private ApiClient(Context appContext) {
        this.tokenStore = new TokenStore(appContext);
        this.cookieJar = new TokenCookieJar(tokenStore);
        this.gson = new Gson();

        HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
        logging.setLevel(BuildConfig.DEBUG
                ? HttpLoggingInterceptor.Level.BASIC
                : HttpLoggingInterceptor.Level.NONE);

        // Plain client for unauthenticated endpoints & token refresh (prevents refresh loops).
        this.authHttpClient = new OkHttpClient.Builder()
                .cookieJar(cookieJar)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build();

        Interceptor bearerInterceptor = chain -> {
            Request original = chain.request();
            String token = tokenStore.getAccessToken();
            if (token == null || token.isEmpty() || original.header("Authorization") != null) {
                return chain.proceed(original);
            }
            Request authorized = original.newBuilder()
                    .header("Authorization", "Bearer " + token)
                    .build();
            return chain.proceed(authorized);
        };

        Authenticator tokenAuthenticator = (Route route, Response response) -> refreshAndRetry(response);

        this.httpClient = new OkHttpClient.Builder()
                .cookieJar(cookieJar)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(bearerInterceptor)
                .addInterceptor(logging)
                .authenticator(tokenAuthenticator)
                .build();

        // Longer read timeout for SSE streaming responses.
        this.streamHttpClient = new OkHttpClient.Builder()
                .cookieJar(cookieJar)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(bearerInterceptor)
                .build();

        Retrofit rawRetrofit = new Retrofit.Builder()
                .baseUrl(BuildConfig.API_BASE_URL)
                .client(authHttpClient)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build();

        Retrofit protectedRetrofit = new Retrofit.Builder()
                .baseUrl(BuildConfig.API_BASE_URL)
                .client(httpClient)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build();

        this.rawAuthApi = rawRetrofit.create(AuthApi.class);
        this.authApi = protectedRetrofit.create(AuthApi.class);
        this.conversationApi = protectedRetrofit.create(ConversationApi.class);
    }

    @Nullable
    private Request refreshAndRetry(@NonNull Response response) {
        if (responseCount(response) >= 2) return null;
        String path = response.request().url().encodedPath();
        if (path.endsWith("/auth/login") || path.endsWith("/auth/register")
                || path.endsWith("/auth/refresh") || path.endsWith("/auth/logout")) {
            return null;
        }

        String failedAuth = response.request().header("Authorization");
        synchronized (refreshLock) {
            String currentToken = tokenStore.getAccessToken();
            // Another request already rotated the token while we waited for the lock.
            if (currentToken != null && !currentToken.isEmpty()
                    && !("Bearer " + currentToken).equals(failedAuth)) {
                return response.request().newBuilder()
                        .header("Authorization", "Bearer " + currentToken)
                        .build();
            }

            if (!refreshSessionBlocking()) {
                return null;
            }
            String newToken = tokenStore.getAccessToken();
            if (newToken == null || newToken.isEmpty()) return null;
            return response.request().newBuilder()
                    .header("Authorization", "Bearer " + newToken)
                    .build();
        }
    }

    /**
     * Synchronously rotates the refresh cookie and updates TokenStore.
     * Must be called off the main thread.
     */
    public boolean refreshSessionBlocking() {
        synchronized (refreshLock) {
            try {
                retrofit2.Response<ApiResponse<AuthPayload>> refreshResponse = rawAuthApi.refresh().execute();
                if (refreshResponse.isSuccessful() && refreshResponse.body() != null
                        && refreshResponse.body().data != null
                        && refreshResponse.body().data.accessToken != null) {
                    AuthPayload payload = refreshResponse.body().data;
                    tokenStore.setSession(payload.user, payload.accessToken);
                    return true;
                }
                if (refreshResponse.code() == 401) {
                    tokenStore.clearAll();
                }
                return false;
            } catch (IOException e) {
                return false;
            }
        }
    }

    private int responseCount(Response response) {
        int count = 1;
        Response prior = response.priorResponse();
        while (prior != null) {
            count++;
            prior = prior.priorResponse();
        }
        return count;
    }

    public TokenStore getTokenStore() {
        return tokenStore;
    }

    public Gson getGson() {
        return gson;
    }

    public AuthApi getRawAuthApi() {
        return rawAuthApi;
    }

    public AuthApi getAuthApi() {
        return authApi;
    }

    public ConversationApi getConversationApi() {
        return conversationApi;
    }

    public OkHttpClient getStreamHttpClient() {
        return streamHttpClient;
    }
}
