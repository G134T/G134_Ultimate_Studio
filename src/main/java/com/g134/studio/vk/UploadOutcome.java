package com.g134.studio.vk;

public final class UploadOutcome {
    public final boolean success;
    public final String message;
    public final Integer photoId;

    public UploadOutcome(boolean success, String message, Integer photoId) {
        this.success = success;
        this.message = message;
        this.photoId = photoId;
    }

    public static UploadOutcome ok(int photoId) {
        return new UploadOutcome(true, "Фото загружено", photoId);
    }

    public static UploadOutcome fail(String message) {
        return new UploadOutcome(false, message, null);
    }
}
