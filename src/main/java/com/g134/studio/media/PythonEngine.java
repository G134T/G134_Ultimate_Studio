package com.g134.studio.media;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Мост JVM → Python ffmpeg_worker.py
 */
public final class PythonEngine {
    private volatile Process process;

    public interface Listener {
        void onEvent(JsonObject event);
    }

    public VideoMeta probe(String videoPath) throws Exception {
        final VideoMeta[] box = new VideoMeta[1];
        run(List.of("--cmd", "probe", "--input", videoPath), event -> {
            if ("info".equals(text(event, "type"))) {
                box[0] = VideoMeta.from(event);
            }
        });
        if (box[0] == null) {
            throw new IllegalStateException("Python не вернул info по видео");
        }
        return box[0];
    }

    public int extract(String videoPath, String outputDir, String format, int maxFrames, Listener listener) throws Exception {
        List<String> args = new ArrayList<>();
        args.add("--cmd");
        args.add("extract");
        args.add("--input");
        args.add(videoPath);
        args.add("--output");
        args.add(outputDir);
        args.add("--format");
        args.add(format);
        if (maxFrames > 0) {
            args.add("--max-frames");
            args.add(String.valueOf(maxFrames));
        }
        final int[] frames = {-1};
        int code = run(args, event -> {
            String type = text(event, "type");
            if ("done".equals(type)) {
                frames[0] = event.has("frames") ? event.get("frames").getAsInt() : 0;
            }
            listener.onEvent(event);
        });
        if (code != 0 && frames[0] < 0) {
            throw new IllegalStateException("Python engine вернул код " + code);
        }
        return Math.max(frames[0], 0);
    }

    public void cancel() {
        Process p = process;
        if (p != null && p.isAlive()) {
            p.destroy();
        }
    }

    private int run(List<String> extraArgs, Consumer<JsonObject> onEvent) throws Exception {
        Path script = locateScript();
        String python = locatePython();
        List<String> cmd = new ArrayList<>();
        cmd.add(python);
        cmd.add("-u");
        cmd.add(script.toAbsolutePath().toString());
        cmd.addAll(extraArgs);

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        process = pb.start();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || !line.startsWith("{")) {
                    continue;
                }
                JsonObject event = JsonParser.parseString(line).getAsJsonObject();
                if ("error".equals(text(event, "type"))) {
                    throw new IllegalStateException(text(event, "message"));
                }
                onEvent.accept(event);
            }
        }
        process.waitFor(2, TimeUnit.HOURS);
        return process.exitValue();
    }

    private static String text(JsonObject obj, String key) {
        return obj.has(key) ? obj.get(key).getAsString() : "";
    }

    static Path locateScript() {
        Path cwd = Path.of(System.getProperty("user.dir", "."));
        List<Path> candidates = List.of(
                cwd.resolve("python/engine/ffmpeg_worker.py"),
                cwd.resolve("build/python/engine/ffmpeg_worker.py"),
                cwd.resolve("src/main/resources/python/engine/ffmpeg_worker.py")
        );
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) {
                return p;
            }
        }
        throw new IllegalStateException("Не найден python/engine/ffmpeg_worker.py");
    }

    static String locatePython() {
        String[] names = isWindows()
                ? new String[]{"py", "python", "python3"}
                : new String[]{"python3", "python"};
        for (String name : names) {
            try {
                Process p = new ProcessBuilder(name, "--version").start();
                if (p.waitFor(4, TimeUnit.SECONDS) && p.exitValue() == 0) {
                    return name;
                }
            } catch (Exception ignored) {
            }
        }
        throw new IllegalStateException("Python не найден. Поставь python3 и проверь PATH.");
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }
}
