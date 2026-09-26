package com.g134.studio.core;

public final class TokenInfo {
    private final String name;
    private final String token;
    private final String addedAt;
    private volatile boolean valid;

    public TokenInfo(String name, String token, String addedAt, boolean valid) {
        this.name = name;
        this.token = token;
        this.addedAt = addedAt;
        this.valid = valid;
    }

    public String getName() {
        return name;
    }

    public String getToken() {
        return token;
    }

    public String getAddedAt() {
        return addedAt;
    }

    public boolean isValid() {
        return valid;
    }

    public void setValid(boolean valid) {
        this.valid = valid;
    }
}
