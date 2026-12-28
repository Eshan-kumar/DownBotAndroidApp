package com.example.downbot.data.api;

import com.example.downbot.BuildConfig;
import com.example.downbot.data.model.ApiError;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.BufferedSource;

/**
 * Streams SSE responses from POST /api/v1/conversation on a background thread.
 * Handles:
 *  - {"conversationId":"...","title":"..."}
 *  - {"chunk":"..."} or {"chunk":[{"text":"..."}]}
 *  - {"error":"..."}
 */
public class SseChatClient {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    public interface StreamListener {
        void onConversation(String conversationId, String title);
        void onToken(String text);
        void onComplete();
        void onError(String message, boolean sessionExpired);
    }

    public static class StreamHandle {
        private final AtomicBoolean cancelled = new AtomicBoolean(false);
        private volatile Call currentCall;

        void setCall(Call call) {
            this.currentCall = call;
            if (cancelled.get() && call != null) {
                call.cancel();
            }
        }

        public void cancel() {
            cancelled.set(true);
            Call call = currentCall;
            if (call != null) {
                call.cancel();
            }
        }

        public boolean isCancelled() {
            return cancelled.get();
        }
    }

    private final ApiClient apiClient;
    private final ExecutorService executor = Executors.newCachedThreadPool();

    public SseChatClient(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public StreamHandle sendMessage(String content, String conversationId, StreamListener listener) {
        StreamHandle handle = new StreamHandle();
        executor.execute(() -> executeStream(content, conversationId, false, handle, listener));
        return handle;
    }

    private void executeStream(
            String content,
            String conversationId,
            boolean retried,
            StreamHandle handle,
            StreamListener listener
    ) {
        if (handle.isCancelled()) return;

        JsonObject bodyJson = new JsonObject();
        bodyJson.addProperty("content", content);
        if (conversationId != null && !conversationId.trim().isEmpty()) {
            bodyJson.addProperty("conversation", conversationId);
        }

        Request.Builder builder = new Request.Builder()
                .url(BuildConfig.API_BASE_URL + "conversation")
                .header("Accept", "text/event-stream")
                .post(RequestBody.create(bodyJson.toString(), JSON));

        String token = apiClient.getTokenStore().getAccessToken();
        if (token != null && !token.isEmpty()) {
            builder.header("Authorization", "Bearer " + token);
        }

        Call call = apiClient.getStreamHttpClient().newCall(builder.build());
        handle.setCall(call);

        try (Response response = call.execute()) {
            if (handle.isCancelled()) return;

            if (response.code() == 401 && !retried) {
                boolean refreshed = apiClient.refreshSessionBlocking();
                if (refreshed) {
                    executeStream(content, conversationId, true, handle, listener);
                    return;
                }
                listener.onError("Your session has expired. Please sign in again.", true);
                return;
            }

            if (!response.isSuccessful()) {
                String raw = response.body() != null ? response.body().string() : null;
                ApiError apiError = ApiErrorParser.parseJson(raw);
                String message = apiError != null
                        ? apiError.message
                        : "Downbot is temporarily unavailable. Please try again.";
                listener.onError(message, response.code() == 401);
                return;
            }

            ResponseBody body = response.body();
            if (body == null) {
                listener.onError("Empty response from server.", false);
                return;
            }

            BufferedSource source = body.source();
            StringBuilder dataBuffer = new StringBuilder();
            while (!handle.isCancelled()) {
                String line = source.readUtf8Line();
                if (line == null) {
                    if (dataBuffer.length() > 0) {
                        if (!processEvent(dataBuffer.toString(), listener)) return;
                    }
                    break;
                }
                if (line.isEmpty()) {
                    if (dataBuffer.length() > 0) {
                        String payload = dataBuffer.toString();
                        dataBuffer.setLength(0);
                        if (!processEvent(payload, listener)) return;
                    }
                } else if (line.startsWith("data:")) {
                    if (dataBuffer.length() > 0) dataBuffer.append('\n');
                    dataBuffer.append(line.substring(5).trim());
                }
            }

            if (!handle.isCancelled()) {
                listener.onComplete();
            }
        } catch (IOException e) {
            if (!handle.isCancelled()) {
                listener.onError("We could not reach Downbot. Check your connection and try again.", false);
            }
        }
    }

    /**
     * @return false if an error event terminated the stream.
     */
    private boolean processEvent(String json, StreamListener listener) {
        try {
            JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            if (obj.has("conversationId") && !obj.get("conversationId").isJsonNull()) {
                String id = obj.get("conversationId").getAsString();
                String title = (obj.has("title") && !obj.get("title").isJsonNull())
                        ? obj.get("title").getAsString()
                        : "New conversation";
                listener.onConversation(id, title);
            } else if (obj.has("error") && !obj.get("error").isJsonNull()) {
                listener.onError(obj.get("error").getAsString(), false);
                return false;
            } else if (obj.has("chunk") && !obj.get("chunk").isJsonNull()) {
                String text = extractChunkText(obj.get("chunk"));
                if (!text.isEmpty()) {
                    listener.onToken(text);
                }
            }
        } catch (Exception ignored) {
            // Skip malformed SSE payloads without killing the whole stream.
        }
        return true;
    }

    private String extractChunkText(JsonElement element) {
        if (element.isJsonPrimitive()) {
            return element.getAsString();
        }
        if (element.isJsonArray()) {
            StringBuilder sb = new StringBuilder();
            JsonArray arr = element.getAsJsonArray();
            for (JsonElement part : arr) {
                if (part.isJsonPrimitive()) {
                    sb.append(part.getAsString());
                } else if (part.isJsonObject()) {
                    JsonObject obj = part.getAsJsonObject();
                    if (obj.has("text") && !obj.get("text").isJsonNull()) {
                        sb.append(obj.get("text").getAsString());
                    }
                }
            }
            return sb.toString();
        }
        return "";
    }
}
