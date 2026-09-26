package com.g134.studio.media;

import com.google.gson.JsonObject;

public final class VideoMeta {
    public final String fileName;
    public final long fileSize;
    public final double duration;
    public final int width;
    public final int height;
    public final double fps;
    public final String codec;
    public final long bitrate;
    public final String format;
    public final int totalFrames;

    public VideoMeta(String fileName, long fileSize, double duration, int width, int height,
                     double fps, String codec, long bitrate, String format, int totalFrames) {
        this.fileName = fileName;
        this.fileSize = fileSize;
        this.duration = duration;
        this.width = width;
        this.height = height;
        this.fps = fps;
        this.codec = codec;
        this.bitrate = bitrate;
        this.format = format;
        this.totalFrames = totalFrames;
    }

    public static VideoMeta from(JsonObject o) {
        return new VideoMeta(
                str(o, "fileName"),
                lng(o, "fileSize"),
                dbl(o, "duration"),
                num(o, "width"),
                num(o, "height"),
                dbl(o, "fps"),
                str(o, "codec"),
                lng(o, "bitrate"),
                str(o, "format"),
                num(o, "totalFrames")
        );
    }

    public String durationLabel() {
        int total = (int) Math.round(duration);
        int h = total / 3600;
        int m = (total % 3600) / 60;
        int s = total % 60;
        return h > 0 ? String.format("%02d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) ? o.get(k).getAsString() : "";
    }

    private static int num(JsonObject o, String k) {
        return o.has(k) ? o.get(k).getAsInt() : 0;
    }

    private static long lng(JsonObject o, String k) {
        return o.has(k) ? o.get(k).getAsLong() : 0L;
    }

    private static double dbl(JsonObject o, String k) {
        return o.has(k) ? o.get(k).getAsDouble() : 0.0;
    }
}
