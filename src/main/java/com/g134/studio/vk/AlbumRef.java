package com.g134.studio.vk;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AlbumRef {
    private static final Pattern ALBUM = Pattern.compile("album(-?\\d+)_(\\d+)");

    public final Integer ownerId;
    public final Integer albumId;

    public AlbumRef(Integer ownerId, Integer albumId) {
        this.ownerId = ownerId;
        this.albumId = albumId;
    }

    public boolean isValid() {
        return albumId != null;
    }

    public static AlbumRef parse(String url) {
        if (url == null) {
            return new AlbumRef(null, null);
        }
        String normalized = url.replace("vk.ru", "vk.com");
        Matcher m = ALBUM.matcher(normalized);
        if (!m.find()) {
            return new AlbumRef(null, null);
        }
        int owner = Integer.parseInt(m.group(1));
        int album = Integer.parseInt(m.group(2));
        // vk.com/album-123_456 — минус уже есть у сообщества.
        // vk.com/album123_456 — пользователь, owner положительный.
        return new AlbumRef(owner, album);
    }
}
