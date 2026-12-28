package com.example.downbot.data.api;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;
import com.example.downbot.data.model.User;

/**
 * Keeps the short-lived access token in memory and persists the refresh cookie
 * using EncryptedSharedPreferences (with a fallback if Keystore is unavailable).
 */
public class TokenStore {
    private static final String PREFS_NAME = "downbot_secure_session";
    private static final String KEY_REFRESH_COOKIE = "refresh_cookie";

    private final SharedPreferences prefs;
    private volatile String accessToken;
    private volatile User currentUser;

    public TokenStore(Context context) {
        Context appContext = context.getApplicationContext();
        SharedPreferences securePrefs;
        try {
            MasterKey masterKey = new MasterKey.Builder(appContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            securePrefs = EncryptedSharedPreferences.create(
                    appContext,
                    PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
        } catch (Exception e) {
            securePrefs = appContext.getSharedPreferences(PREFS_NAME + "_fallback", Context.MODE_PRIVATE);
        }
        this.prefs = securePrefs;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public void setSession(User user, String accessToken) {
        this.currentUser = user;
        this.accessToken = accessToken;
    }

    public void setCurrentUser(User user) {
        this.currentUser = user;
    }

    public String getRefreshCookieHeader() {
        return prefs.getString(KEY_REFRESH_COOKIE, null);
    }

    public void saveRefreshCookieHeader(String cookieHeader) {
        prefs.edit().putString(KEY_REFRESH_COOKIE, cookieHeader).apply();
    }

    public void clearRefreshCookie() {
        prefs.edit().remove(KEY_REFRESH_COOKIE).apply();
    }

    public void clearAll() {
        this.accessToken = null;
        this.currentUser = null;
        clearRefreshCookie();
    }
}
