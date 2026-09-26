package com.g134.studio.vk;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class VkAuth {
    public static final String API_VERSION = "5.199";
    public static final String SCOPE = "photos,wall,groups,offline,friends";

    public static final Map<String, String> APP_IDS = Map.copyOf(apps());

    private VkAuth() {
    }

    private static Map<String, String> apps() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("Kate Mobile", "4083558");
        map.put("VK Admin", "6121396");
        map.put("VK Android", "2685278");
        map.put("G134 Kate", "5459875");
        return map;
    }

    public static String authUrl(String appId) {
        return "https://oauth.vk.com/authorize"
                + "?client_id=" + appId
                + "&display=mobile"
                + "&redirect_uri=https://oauth.vk.com/blank.html"
                + "&scope=" + SCOPE
                + "&response_type=token"
                + "&v=" + API_VERSION;
    }

    public static TokenExtract extract(String url) {
        if (url == null) {
            return new TokenExtract(null, null);
        }
        Matcher token = Pattern.compile("access_token=([^&]+)").matcher(url);
        Matcher user = Pattern.compile("user_id=([^&]+)").matcher(url);
        String t = token.find() ? token.group(1) : null;
        Integer id = null;
        if (user.find()) {
            try {
                id = Integer.parseInt(user.group(1));
            } catch (NumberFormatException ignored) {
            }
        }
        return new TokenExtract(t, id);
    }

    public record TokenExtract(String token, Integer userId) {
    }
}
