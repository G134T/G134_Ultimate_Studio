package com.g134.studio.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TokenStore {
    private static final Pattern ACCESS = Pattern.compile("access_token=([^&]+)");
    private static final Pattern HASH_ACCESS = Pattern.compile("#access_token=([^&]+)");

    private final Path configFile;
    private final Map<String, TokenInfo> tokens = new LinkedHashMap<>();

    public TokenStore(Path configFile) {
        this.configFile = configFile;
        load();
    }

    public synchronized Map<String, TokenInfo> load() {
        tokens.clear();
        try {
            if (configFile.getParent() != null) {
                Files.createDirectories(configFile.getParent());
            }
            if (!Files.exists(configFile)) {
                Files.writeString(configFile, "[Tokens]\n", StandardCharsets.UTF_8);
                return Map.of();
            }
            boolean inTokens = false;
            for (String rawLine : Files.readAllLines(configFile, StandardCharsets.UTF_8)) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) {
                    continue;
                }
                if (line.startsWith("[") && line.endsWith("]")) {
                    inTokens = line.equalsIgnoreCase("[Tokens]");
                    continue;
                }
                if (!inTokens) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String name = line.substring(0, eq).trim();
                String value = stripQuotes(line.substring(eq + 1).trim());
                String cleaned = cleanToken(value);
                if (name.isEmpty() || cleaned == null) {
                    continue;
                }
                tokens.put(name, new TokenInfo(name, cleaned, LocalDateTime.now().toString(), true));
            }
        } catch (IOException e) {
            System.err.println("TokenStore load: " + e.getMessage());
        }
        return snapshot();
    }

    public synchronized boolean save(String name, String rawToken) {
        String cleaned = cleanToken(rawToken);
        if (cleaned == null) {
            return false;
        }
        tokens.put(name, new TokenInfo(name, cleaned, LocalDateTime.now().toString(), true));
        return rewrite();
    }

    public synchronized boolean remove(String name) {
        tokens.remove(name);
        return rewrite();
    }

    public synchronized Map<String, TokenInfo> snapshot() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(tokens));
    }

    public synchronized List<String> names() {
        return new ArrayList<>(tokens.keySet());
    }

    public synchronized boolean isEmpty() {
        return tokens.isEmpty();
    }

    public static String cleanToken(String raw) {
        if (raw == null) {
            return null;
        }
        String token = raw.trim();
        if (token.isEmpty()) {
            return null;
        }
        Matcher hash = HASH_ACCESS.matcher(token);
        if (hash.find()) {
            token = hash.group(1);
        } else {
            Matcher acc = ACCESS.matcher(token);
            if (acc.find()) {
                token = acc.group(1);
            }
        }
        if (token.startsWith("{")) {
            String extracted = CryptoBox.extractFromJson(token);
            if (extracted != null) {
                token = extracted;
            }
        }
        if (CryptoBox.isEncrypted(token)) {
            String decrypted = CryptoBox.decrypt(token);
            if (decrypted != null && decrypted.length() > 20) {
                return decrypted;
            }
        }
        return token.length() > 20 ? token : null;
    }

    private boolean rewrite() {
        try {
            List<String> keep = new ArrayList<>();
            if (Files.exists(configFile)) {
                boolean skipTokens = false;
                for (String line : Files.readAllLines(configFile, StandardCharsets.UTF_8)) {
                    String trimmed = line.trim();
                    if (trimmed.equalsIgnoreCase("[Tokens]")) {
                        skipTokens = true;
                        continue;
                    }
                    if (skipTokens && trimmed.startsWith("[") && trimmed.endsWith("]")) {
                        skipTokens = false;
                    }
                    if (!skipTokens && !trimmed.equalsIgnoreCase("[Tokens]")) {
                        keep.add(line);
                    }
                }
            }
            while (!keep.isEmpty() && keep.get(keep.size() - 1).isBlank()) {
                keep.remove(keep.size() - 1);
            }
            if (!keep.isEmpty()) {
                keep.add("");
            }
            keep.add("[Tokens]");
            for (TokenInfo info : tokens.values()) {
                keep.add(info.getName() + " = " + CryptoBox.encrypt(info.getToken()));
            }
            Files.write(configFile, keep, StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            System.err.println("TokenStore rewrite: " + e.getMessage());
            return false;
        }
    }

    private static String stripQuotes(String value) {
        if ((value.startsWith("\"") && value.endsWith("\"")) || (value.startsWith("'") && value.endsWith("'"))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    public static Path defaultConfig() {
        Path cwd = Path.of(System.getProperty("user.dir", "."));
        Path nested = cwd.resolve("config").resolve("config.ini");
        Path flat = cwd.resolve("config.ini");
        if (Files.exists(nested)) {
            return nested;
        }
        if (Files.exists(flat)) {
            return flat;
        }
        return nested;
    }

    public static String localeHint() {
        return Locale.getDefault().getLanguage();
    }
}
