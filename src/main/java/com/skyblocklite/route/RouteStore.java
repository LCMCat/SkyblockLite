package com.skyblocklite.route;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.skyblocklite.SkyblockLite;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * File I/O for routes. Files live under
 *   <game dir>/skyblocklite/routes/<name>.json
 */
public final class RouteStore {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private RouteStore() {}

    public static Path getRoutesDir() {
        return FabricLoader.getInstance().getGameDir().resolve("skyblocklite").resolve("routes");
    }

    public static Path getRouteFile(String name) {
        return getRoutesDir().resolve(safeName(name) + ".json");
    }

    public static void save(Route route) throws IOException {
        Path file = getRouteFile(route.getName());
        Files.createDirectories(file.getParent());
        try (Writer w = Files.newBufferedWriter(file)) {
            GSON.toJson(RouteData.from(route), w);
        }
    }

    public static Route load(String name) throws IOException {
        Path file = getRouteFile(name);
        if (!Files.exists(file)) return null;
        try (Reader r = Files.newBufferedReader(file)) {
            RouteData data = GSON.fromJson(r, RouteData.class);
            if (data == null) return null;
            return data.toRoute(name);
        }
    }

    public static List<String> listNames() {
        Path dir = getRoutesDir();
        if (!Files.isDirectory(dir)) return new ArrayList<>();
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.toString().endsWith(".json"))
                    .map(p -> {
                        String n = p.getFileName().toString();
                        return n.substring(0, n.length() - ".json".length());
                    })
                    .sorted()
                    .collect(Collectors.toList());
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }

    public static boolean delete(String name) {
        try {
            return Files.deleteIfExists(getRouteFile(name));
        } catch (IOException e) {
            SkyblockLite.LOGGER.error("Failed to delete route {}", name, e);
            return false;
        }
    }

    public static boolean exists(String name) {
        return Files.exists(getRouteFile(name));
    }

    private static String safeName(String name) {
        return name.replaceAll("[^a-zA-Z0-9_\\-]", "_");
    }

    // ────────────── JSON POJO ──────────────

    static class RouteData {
        String mode;
        double[][] nodes;

        static RouteData from(Route route) {
            RouteData d = new RouteData();
            d.mode = route.getMode().name();
            // AOTV nodes store [x, y, z] (block coords); NORMAL keeps [x, z] for backward compat.
            boolean writeY = route.getMode() == RouteMode.AOTV;
            d.nodes = new double[route.size()][];
            for (int i = 0; i < route.size(); i++) {
                RouteNode n = route.get(i);
                if (writeY) {
                    d.nodes[i] = new double[] { n.x, n.y, n.z };
                } else {
                    d.nodes[i] = new double[] { n.x, n.z };
                }
            }
            return d;
        }

        Route toRoute(String name) {
            RouteMode m = RouteMode.NORMAL;
            if (mode != null) {
                try { m = RouteMode.valueOf(mode); } catch (Exception ignored) {}
            }
            Route r = new Route(name, m);
            if (nodes != null) {
                for (double[] p : nodes) {
                    if (p == null) continue;
                    if (p.length >= 3) {
                        r.add(new RouteNode(p[0], p[1], p[2]));
                    } else if (p.length == 2) {
                        r.add(new RouteNode(p[0], p[1]));
                    }
                }
            }
            return r;
        }
    }
}
