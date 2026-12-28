package com.example.downbot.data.api;

import androidx.annotation.NonNull;
import java.util.Collections;
import java.util.List;
import okhttp3.Cookie;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;

/**
 * Persists Downbot's HttpOnly refreshToken cookie so the existing
 * /api/v1/auth/refresh and /api/v1/auth/logout endpoints work without changes.
 */
public class TokenCookieJar implements CookieJar {
    private static final String REFRESH_COOKIE_NAME = "refreshToken";

    private final TokenStore tokenStore;

    public TokenCookieJar(TokenStore tokenStore) {
        this.tokenStore = tokenStore;
    }

    @Override
    public void saveFromResponse(@NonNull HttpUrl url, @NonNull List<Cookie> cookies) {
        for (Cookie cookie : cookies) {
            if (REFRESH_COOKIE_NAME.equals(cookie.name())) {
                if (cookie.value().isEmpty() || cookie.expiresAt() <= System.currentTimeMillis()) {
                    tokenStore.clearRefreshCookie();
                } else {
                    tokenStore.saveRefreshCookieHeader(cookie.toString());
                }
            }
        }
    }

    @NonNull
    @Override
    public List<Cookie> loadForRequest(@NonNull HttpUrl url) {
        if (!url.encodedPath().startsWith("/api/v1/auth")) {
            return Collections.emptyList();
        }
        String raw = tokenStore.getRefreshCookieHeader();
        if (raw == null || raw.isEmpty()) {
            return Collections.emptyList();
        }
        Cookie parsed = Cookie.parse(url, raw);
        if (parsed == null || parsed.expiresAt() <= System.currentTimeMillis()) {
            tokenStore.clearRefreshCookie();
            return Collections.emptyList();
        }
        return Collections.singletonList(parsed);
    }
}
