package com.skyblocklite.failsafe;

import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Writes a complete failsafe incident log to <game dir>/FailsafeLog/<timestamp>.txt
 * Captures events from detection through reaction and 30s after the reaction ends.
 */
public final class FailsafeLog {

    private static final DateTimeFormatter FILE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    private static FailsafeLog instance;

    public static FailsafeLog getInstance() {
        if (instance == null) instance = new FailsafeLog();
        return instance;
    }

    private final ConcurrentLinkedQueue<Entry> entries = new ConcurrentLinkedQueue<>();
    private String currentFileBaseName;
    private boolean active = false;
    private long reactionEndTime = 0L;
    private boolean finalizedScheduled = false;

    private FailsafeLog() {}

    public static Path getLogDir() {
        Path base;
        try {
            base = Paths.get(MinecraftClient.getInstance().runDirectory.getAbsolutePath());
        } catch (Throwable t) {
            base = Paths.get(".");
        }
        return base.resolve("FailsafeLog");
    }

    /** Begin a new incident log. */
    public synchronized void begin(String failsafeName) {
        entries.clear();
        active = true;
        finalizedScheduled = false;
        reactionEndTime = 0L;
        currentFileBaseName = LocalDateTime.now().format(FILE_FMT) + "_" + safe(failsafeName);
        log("Detection", failsafeName + " detection fired");
    }

    public synchronized void log(String phase, String message) {
        if (!active) return;
        String ts = LocalDateTime.now().format(TIME_FMT);
        entries.add(new Entry(ts, phase, message));
    }

    /** Mark the moment the reaction ends; schedules finalization 30s later. */
    public synchronized void markReactionEnd() {
        if (!active) return;
        log("Recovery", "Reaction finished");
        reactionEndTime = System.currentTimeMillis();
        finalizedScheduled = true;
    }

    /** Called every tick to check the 30s post-reaction window. */
    public synchronized void tick() {
        if (!active || !finalizedScheduled) return;
        if (System.currentTimeMillis() - reactionEndTime >= 30_000L) {
            flush();
        }
    }

    /** Force-flush and close the current incident log. */
    public synchronized void flush() {
        if (!active) return;
        log("Recovery", "30s post-reaction window elapsed; closing log");
        try {
            Path dir = getLogDir();
            Files.createDirectories(dir);
            Path file = dir.resolve(currentFileBaseName + ".txt");
            StringBuilder sb = new StringBuilder();
            sb.append("SkyblockLite Failsafe Log\n");
            sb.append("Incident: ").append(currentFileBaseName).append("\n");
            sb.append("================================================\n");
            for (Entry e : entries) {
                sb.append('[').append(e.ts).append("] [").append(e.phase).append("] ").append(e.message).append('\n');
            }
            Files.writeString(file, sb.toString());
        } catch (IOException ignored) {
        }
        active = false;
        finalizedScheduled = false;
        entries.clear();
    }

    public boolean isActive() { return active; }

    private static String safe(String s) {
        return s == null ? "unknown" : s.replaceAll("[^a-zA-Z0-9_\\-]", "_");
    }

    private record Entry(String ts, String phase, String message) {}
}
