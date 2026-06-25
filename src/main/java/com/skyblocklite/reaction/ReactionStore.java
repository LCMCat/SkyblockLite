package com.skyblocklite.reaction;

import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * File I/O for .sblreact recordings. Files live under
 *   <game dir>/skyblocklite/recordings/<name>.sblreact
 */
public final class ReactionStore {

    private ReactionStore() {}

    public static Path getRecordingsDir() {
        Path base;
        try {
            base = Paths.get(MinecraftClient.getInstance().runDirectory.getAbsolutePath());
        } catch (Throwable t) {
            base = Paths.get(".");
        }
        return base.resolve("skyblocklite").resolve("recordings");
    }

    public static Path getRecordingFile(String name) {
        return getRecordingsDir().resolve(safeName(name) + ".sblreact");
    }

    public static void write(Path file, List<Action> actions) throws IOException {
        Files.createDirectories(file.getParent());
        StringBuilder sb = new StringBuilder();
        sb.append("# SkyblockLite reaction recording\n");
        sb.append("# format: <timeMs>;<TYPE>;<a>;<b>;<c>\n");
        for (Action a : actions) {
            sb.append(a.serialize()).append('\n');
        }
        Files.writeString(file, sb.toString());
    }

    public static List<Action> read(Path file) throws IOException {
        List<String> lines = Files.readAllLines(file);
        List<Action> out = new ArrayList<>();
        for (String line : lines) {
            if (line == null || line.isEmpty() || line.startsWith("#")) continue;
            try {
                out.add(Action.deserialize(line));
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    public static List<String> listNames() {
        Path dir = getRecordingsDir();
        if (!Files.isDirectory(dir)) return new ArrayList<>();
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.toString().endsWith(".sblreact"))
                    .map(p -> {
                        String n = p.getFileName().toString();
                        return n.substring(0, n.length() - ".sblreact".length());
                    })
                    .sorted()
                    .collect(Collectors.toList());
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }

    public static boolean delete(String name) {
        try {
            return Files.deleteIfExists(getRecordingFile(name));
        } catch (IOException e) {
            return false;
        }
    }

    private static String safeName(String name) {
        return name.replaceAll("[^a-zA-Z0-9_\\-]", "_");
    }
}
