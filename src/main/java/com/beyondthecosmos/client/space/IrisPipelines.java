package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.mixin.HeldWorldMinecraftAccess;
import com.beyondthecosmos.space.CelestialBodies;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

final class IrisPipelines {
    static void forget(ResourceKey<Level> dimension) {
        if (!ModList.get().isLoaded("iris") || dimension.equals(CelestialBodies.SPACE)) return;
        try {
            Object manager = Class.forName("net.irisshaders.iris.Iris").getMethod("getPipelineManager").invoke(null);
            var byWorld = manager.getClass().getDeclaredField("pipelinesPerDimension");
            var drawing = manager.getClass().getDeclaredField("pipeline");
            byWorld.setAccessible(true);
            drawing.setAccessible(true);
            Object current = drawing.get(manager);
            var pipelines = ((Map<?, ?>) byWorld.get(manager)).entrySet().iterator();
            while (pipelines.hasNext()) {
                var entry = pipelines.next();
                Object id = entry.getKey(), pipeline = entry.getValue();
                if (pipeline == current || !dimension.location().getNamespace().equals(id.getClass().getMethod("getNamespace").invoke(id))
                        || !dimension.location().getPath().equals(id.getClass().getMethod("getName").invoke(id))) continue;
                pipelines.remove();
                pipeline.getClass().getMethod("destroy").invoke(pipeline);
                BeyondTheCosmos.LOGGER.debug("Let go of Iris's pipeline for {}", dimension.location());
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            BeyondTheCosmos.LOGGER.debug("Could not let go of Iris's pipeline for {}", dimension.location(), e);
        }
    }

    static int prebuilt;
    static long prebuildNanos;

    static boolean has(ResourceKey<Level> dimension) {
        if (!ShaderPacks.inUse()) return true;
        try {
            Object manager = Class.forName("net.irisshaders.iris.Iris").getMethod("getPipelineManager").invoke(null);
            var byWorld = manager.getClass().getDeclaredField("pipelinesPerDimension");
            byWorld.setAccessible(true);
            return ((Map<?, ?>) byWorld.get(manager)).containsKey(id(dimension));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }

    static void prebuild(ResourceKey<Level> dimension) {
        if (!ShaderPacks.inUse()) return;
        var game = Minecraft.getInstance();
        var renderer = game.levelRenderer;
        try {
            Object manager = Class.forName("net.irisshaders.iris.Iris").getMethod("getPipelineManager").invoke(null);
            var drawing = manager.getClass().getDeclaredField("pipeline");
            drawing.setAccessible(true);
            Object current = drawing.get(manager);
            if (current == null) return;
            Object id = id(dimension);
            Object[] before = settings();
            long start = System.nanoTime();
            ((HeldWorldMinecraftAccess) game).cosmos$setLevelRenderer(null);
            try {
                manager.getClass().getMethod("preparePipeline", id.getClass()).invoke(manager, id);
                BUILT_SETTINGS.put(dimension, settings());
            } finally {
                ((HeldWorldMinecraftAccess) game).cosmos$setLevelRenderer(renderer);
                restore(before);
                drawing.set(manager, current);
            }
            prebuildNanos = System.nanoTime() - start;
            prebuilt++;
            BeyondTheCosmos.LOGGER.info("Built Iris's pipeline for {} ahead ({} ms)", dimension.location(), prebuildNanos / 1_000_000);
        } catch (ReflectiveOperationException | RuntimeException e) {
            BeyondTheCosmos.LOGGER.warn("Could not build Iris's pipeline for {} ahead", dimension.location(), e);
        }
    }

    private static final Map<ResourceKey<Level>, Object[]> BUILT_SETTINGS = new HashMap<>();

    static void swappedInto(ResourceKey<Level> dimension) {
        Object[] built = BUILT_SETTINGS.remove(dimension);
        if (built == null || !has(dimension)) return;
        try {
            restore(built);
        } catch (ReflectiveOperationException | RuntimeException e) {
            BeyondTheCosmos.LOGGER.warn("Could not hand over Iris's settings for {}", dimension.location(), e);
        }
    }

    private static Object[] settings() throws ReflectiveOperationException {
        var fields = settingsFields();
        Object instance = settingsInstance();
        Object[] values = new Object[fields.length];
        for (int i = 0; i < fields.length; i++) values[i] = fields[i].get(instance);
        return values;
    }
    private static void restore(Object[] values) throws ReflectiveOperationException {
        var fields = settingsFields();
        Object instance = settingsInstance();
        for (int i = 0; i < fields.length; i++) fields[i].set(instance, values[i]);
    }
    private static Object settingsInstance() throws ReflectiveOperationException {
        return Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings").getField("INSTANCE").get(null);
    }
    private static Field[] fields;
    private static Field[] settingsFields() throws ReflectiveOperationException {
        if (fields == null) {
            var all = new ArrayList<Field>();
            for (var field : Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings").getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                field.setAccessible(true);
                all.add(field);
            }
            fields = all.toArray(new Field[0]);
        }
        return fields;
    }

    private static Object id(ResourceKey<Level> dimension) throws ReflectiveOperationException {
        return Class.forName("net.irisshaders.iris.shaderpack.materialmap.NamespacedId").getConstructor(String.class, String.class)
                .newInstance(dimension.location().getNamespace(), dimension.location().getPath());
    }

    private IrisPipelines() {}
}
