package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** How thick the air is round a thruster's nozzle, which shapes its plume. */
final class PlumeAir {
    private static final String[] WORLDS = {"earth", "space", "moon", "mars", "venus", "mercury", "jupiter", "saturn", "rhea", "dione", "iapetus",
            "io", "europa", "ganymede", "callisto"};
    private record Air(double base, double[] heights, double[] values, double[] slopes) {}
    private static Map<ResourceKey<Level>, Air> worlds;

    static float pressure(Level level, double height) {
        if (worlds == null) worlds = read();
        Air air = worlds.get(level.dimension());
        if (air == null) return 1;
        if (air.heights().length == 0) return (float) air.base();
        return (float) (air.base() * curve(air, height));
    }
    static boolean airy(Level level) {
        if (worlds == null) worlds = read();
        Air air = worlds.get(level.dimension());
        if (air == null) return true;
        double most = air.heights().length == 0 ? 1 : Arrays.stream(air.values()).max().orElse(0);
        return air.base() * most > 0;
    }

    private static double curve(Air air, double y) {
        double[] h = air.heights(), v = air.values(), s = air.slopes();
        if (y <= h[0]) return v[0];
        int last = h.length - 1;
        if (y >= h[last]) return v[last];
        int i = 0;
        while (y > h[i + 1]) i++;
        double span = h[i + 1] - h[i], t = (y - h[i]) / span, t2 = t * t, t3 = t2 * t;
        return (2 * t3 - 3 * t2 + 1) * v[i] + (t3 - 2 * t2 + t) * span * s[i] + (-2 * t3 + 3 * t2) * v[i + 1] + (t3 - t2) * span * s[i + 1];
    }

    private static Map<ResourceKey<Level>, Air> read() {
        Map<ResourceKey<Level>, Air> found = new HashMap<>();
        for (String world : WORLDS) {
            String path = "/data/" + BeyondTheCosmos.MOD_ID + "/dimension_physics/" + world + ".json";
            try (var stream = PlumeAir.class.getResourceAsStream(path)) {
                if (stream == null) {
                    BeyondTheCosmos.LOGGER.warn("Plumes: no {} in the mod", path);
                    continue;
                }
                JsonObject json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                var points = json.has("pressure_function") ? json.getAsJsonArray("pressure_function") : new JsonArray();
                double[] heights = new double[points.size()], values = new double[points.size()], slopes = new double[points.size()];
                for (int i = 0; i < points.size(); i++) {
                    JsonObject point = points.get(i).getAsJsonObject();
                    heights[i] = point.get("altitude").getAsDouble();
                    values[i] = point.get("value").getAsDouble();
                    slopes[i] = point.has("slope") ? point.get("slope").getAsDouble() : 0;
                }
                found.put(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(json.get("dimension").getAsString())),
                        new Air(json.get("base_pressure").getAsDouble(), heights, values, slopes));
            } catch (Exception e) {
                BeyondTheCosmos.LOGGER.warn("Plumes: could not read {}", path, e);
            }
        }
        return found;
    }

    private PlumeAir() {}
}
