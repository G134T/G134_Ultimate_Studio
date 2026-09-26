package com.g134.studio.core;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Простое AES-хранилище токенов. Ключ зашит в приложение — это не банковский сейф,
 * а чтобы config.ini не светил сырые vk1.a.* при шаринге скринов.
 */
public final class CryptoBox {
    private static final String SALT = "g134_open_studio_salt_2026";
    private static final String PASSWORD = "g134_open_key_48";
    private static final int ITERATIONS = 80_000;
    private static final int KEY_LENGTH = 256;
    private static final String TRANSFORMATION = "AES/CBC/PKCS5Padding";

    private static final Pattern TOKEN_IN_JSON = Pattern.compile(
            "\"(?:token|access_token|value)\"\\s*:\\s*\"([^\"]+)\""
    );

    private CryptoBox() {
    }

    private static SecretKeySpec key() throws Exception {
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        PBEKeySpec spec = new PBEKeySpec(PASSWORD.toCharArray(), SALT.getBytes(StandardCharsets.UTF_8), ITERATIONS, KEY_LENGTH);
        return new SecretKeySpec(factory.generateSecret(spec).getEncoded(), "AES");
    }

    private static IvParameterSpec iv() {
        return new IvParameterSpec(new byte[16]);
    }

    public static String encrypt(String token) {
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key(), iv());
            return Base64.getEncoder().encodeToString(cipher.doFinal(token.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return token;
        }
    }

    public static String decrypt(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        if (looksPlain(raw)) {
            return raw;
        }
        if (raw.trim().startsWith("{")) {
            String extracted = extractFromJson(raw);
            if (extracted != null) {
                return extracted;
            }
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key(), iv());
            String decoded = new String(cipher.doFinal(Base64.getDecoder().decode(raw)), StandardCharsets.UTF_8);
            if (decoded.trim().startsWith("{")) {
                String extracted = extractFromJson(decoded);
                return extracted != null ? extracted : decoded;
            }
            return decoded;
        } catch (Exception e) {
            return looksPlain(raw) ? raw : null;
        }
    }

    public static boolean isEncrypted(String text) {
        return text != null
                && text.length() > 50
                && text.matches("^[A-Za-z0-9+/=]+$")
                && !text.startsWith("vk1.a.")
                && !text.startsWith("{");
    }

    public static String extractFromJson(String json) {
        Matcher m = TOKEN_IN_JSON.matcher(json);
        if (m.find()) {
            String token = m.group(1);
            return token.length() > 10 ? token : null;
        }
        return null;
    }

    public static String mask(String token) {
        if (token == null) {
            return "***";
        }
        if (token.length() > 20) {
            return token.substring(0, 10) + "..." + token.substring(token.length() - 6);
        }
        if (token.length() > 10) {
            return token.substring(0, 6) + "...";
        }
        return "***";
    }

    private static boolean looksPlain(String text) {
        return text.length() > 20 && (
                text.startsWith("vk1.a.")
                        || text.contains("access_token=")
                        || text.matches("^[A-Za-z0-9_.-]+$")
        );
    }
}
