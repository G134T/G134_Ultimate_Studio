package com.g134.studio.vk;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.mime.MultipartEntityBuilder;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;

import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public final class VkClient implements AutoCloseable {
    private static final String API = "https://api.vk.com/method/";
    private static final String VERSION = "5.199";

    private final String token;
    private final boolean safeMode;
    private final CloseableHttpClient http;
    private long lastRequestMs;
    private int consecutiveErrors;
    private double backoff = 1.0;

    public VkClient(String token, boolean safeMode) {
        this.token = token;
        this.safeMode = safeMode;
        this.http = HttpClients.custom()
                .setUserAgent(randomUa())
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setConnectTimeout(30_000)
                        .setSocketTimeout(90_000)
                        .build())
                .build();
    }

    public UploadOutcome uploadPhoto(String albumUrl, String photoPath) {
        try {
            AlbumRef album = AlbumRef.parse(albumUrl);
            if (!album.isValid()) {
                return UploadOutcome.fail("Кривая ссылка на альбом: " + albumUrl);
            }
            File file = new File(photoPath);
            if (!file.isFile()) {
                return UploadOutcome.fail("Файла нет: " + photoPath);
            }
            String uploadUrl = getUploadServer(album);
            if (uploadUrl == null) {
                return UploadOutcome.fail("Не дали upload_url. Токен дохлый или нет прав photos.");
            }
            JsonObject uploaded = uploadFile(uploadUrl, file);
            if (uploaded == null) {
                return UploadOutcome.fail("Сервер ВК не принял файл");
            }
            Integer photoId = savePhoto(album, uploaded);
            if (photoId == null) {
                return UploadOutcome.fail("photos.save вернул пустоту");
            }
            return UploadOutcome.ok(photoId);
        } catch (Exception e) {
            return UploadOutcome.fail(e.getMessage() == null ? "unknown" : e.getMessage());
        }
    }

    private String getUploadServer(AlbumRef album) throws Exception {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("album_id", String.valueOf(album.albumId));
        if (album.ownerId != null && album.ownerId < 0) {
            params.put("group_id", String.valueOf(-album.ownerId));
        }
        JsonElement response = call("photos.getUploadServer", params);
        if (response != null && response.isJsonObject() && response.getAsJsonObject().has("upload_url")) {
            return response.getAsJsonObject().get("upload_url").getAsString().replace("\\/", "/");
        }
        return null;
    }

    private JsonObject uploadFile(String uploadUrl, File file) throws Exception {
        String[] fields = {"file1", "photo", "file"};
        for (String field : fields) {
            JsonObject result = postMultipart(uploadUrl, field, file);
            if (result != null && result.has("server") && result.has("hash")) {
                return result;
            }
            Thread.sleep(400 + ThreadLocalRandom.current().nextInt(600));
        }
        return null;
    }

    private JsonObject postMultipart(String uploadUrl, String field, File file) throws Exception {
        HttpPost post = new HttpPost(uploadUrl);
        post.setEntity(MultipartEntityBuilder.create()
                .addBinaryBody(field, file, ContentType.IMAGE_JPEG, file.getName())
                .build());
        try (CloseableHttpResponse response = http.execute(post)) {
            String body = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
            if (response.getStatusLine().getStatusCode() != 200) {
                return null;
            }
            JsonElement parsed = JsonParser.parseString(body);
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        }
    }

    private Integer savePhoto(AlbumRef album, JsonObject uploaded) throws Exception {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("album_id", String.valueOf(album.albumId));
        params.put("server", text(uploaded, "server"));
        params.put("photos_list", text(uploaded, "photos_list"));
        params.put("hash", text(uploaded, "hash"));
        if (album.ownerId != null && album.ownerId < 0) {
            params.put("group_id", String.valueOf(-album.ownerId));
        }
        JsonElement response = call("photos.save", params);
        if (response != null && response.isJsonArray()) {
            JsonArray arr = response.getAsJsonArray();
            if (!arr.isEmpty() && arr.get(0).isJsonObject() && arr.get(0).getAsJsonObject().has("id")) {
                return arr.get(0).getAsJsonObject().get("id").getAsInt();
            }
        }
        return null;
    }

    public JsonObject usersGet() throws Exception {
        JsonElement response = call("users.get", Map.of());
        if (response != null && response.isJsonArray() && !response.getAsJsonArray().isEmpty()) {
            return response.getAsJsonArray().get(0).getAsJsonObject();
        }
        return null;
    }

    public boolean tokenAlive() {
        try {
            return usersGet() != null;
        } catch (Exception e) {
            return false;
        }
    }

    private JsonElement call(String method, Map<String, String> params) throws Exception {
        rateLimit();
        StringBuilder query = new StringBuilder();
        for (Map.Entry<String, String> e : params.entrySet()) {
            if (query.length() > 0) {
                query.append('&');
            }
            query.append(e.getKey()).append('=').append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
        }
        if (query.length() > 0) {
            query.append('&');
        }
        query.append("access_token=").append(URLEncoder.encode(token, StandardCharsets.UTF_8))
                .append("&v=").append(VERSION);

        HttpGet get = new HttpGet(API + method + "?" + query);
        try (CloseableHttpResponse response = http.execute(get)) {
            String body = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            if (root.has("error")) {
                JsonObject err = root.getAsJsonObject("error");
                int code = err.has("error_code") ? err.get("error_code").getAsInt() : -1;
                String msg = err.has("error_msg") ? err.get("error_msg").getAsString() : "VK error";
                handleError(code);
                throw new IllegalStateException("VK " + code + ": " + msg);
            }
            consecutiveErrors = 0;
            backoff = Math.max(1.0, backoff * 0.9);
            return root.get("response");
        }
    }

    private void handleError(int code) throws InterruptedException {
        consecutiveErrors++;
        if (code == 6 || code == 9) {
            backoff = Math.min(backoff * 1.5, 60.0);
            Thread.sleep(3000 + ThreadLocalRandom.current().nextLong(4000));
        }
    }

    private void rateLimit() throws InterruptedException {
        long now = System.currentTimeMillis();
        double base = safeMode ? 18.0 : 0.4;
        double jitter = safeMode ? 7.0 : 0.6;
        double target = consecutiveErrors > 2 ? backoff : base + ThreadLocalRandom.current().nextDouble(0, jitter);
        double elapsed = (now - lastRequestMs) / 1000.0;
        if (elapsed < target) {
            Thread.sleep((long) ((target - elapsed) * 1000));
        }
        lastRequestMs = System.currentTimeMillis();
    }

    private static String text(JsonObject obj, String key) {
        return obj.has(key) ? obj.get(key).getAsString() : "";
    }

    private static String randomUa() {
        String[] uas = {
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/122.0.0.0 Safari/537.36",
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/122.0.0.0 Safari/537.36"
        };
        return uas[ThreadLocalRandom.current().nextInt(uas.length)];
    }

    @Override
    public void close() {
        try {
            http.close();
        } catch (Exception ignored) {
        }
    }
}
