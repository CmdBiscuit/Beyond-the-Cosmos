package com.beyondthecosmos.client.map;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CubeFace;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** The worlds' own painted cube faces, for the map. */
final class MapTextures {
    private static final Map<String, ResourceLocation> LOADED = new HashMap<>();

    static ResourceLocation face(MapWorld world, CubeFace face) {
        ResourceLocation source = world.body() == null ? world.texture() : world.body().textureForFace(face);
        return LOADED.computeIfAbsent(source.getPath(), path -> load(source, world.id() + (world.body() == null ? "" : "_" + face.name().toLowerCase(Locale.ROOT))));
    }
    static ResourceLocation front(MapWorld world) {
        ResourceLocation source = world.texture();
        return LOADED.computeIfAbsent(source.getPath(), path -> load(source, world.id()));
    }

    private static ResourceLocation load(ResourceLocation source, String name) {
        var id = CelestialBodies.id("map/" + name);
        var game = Minecraft.getInstance();
        try (var stream = game.getResourceManager().open(source)) {
            var levels = new ArrayList<NativeImage>();
            levels.add(NativeImage.read(NativeImage.Format.RGBA, stream));
            while (levels.getLast().getWidth() > 4 && levels.getLast().getHeight() > 4) levels.add(half(levels.getLast()));
            var texture = new Mipmapped();
            int size = levels.getFirst().getWidth();
            TextureUtil.prepareImage(texture.getId(), levels.size() - 1, size, levels.getFirst().getHeight());
            for (int level = 0; level < levels.size(); level++) {
                var image = levels.get(level);
                image.upload(level, 0, 0, 0, 0, image.getWidth(), image.getHeight(), true, true, true, true);
            }
            game.getTextureManager().register(id, texture);
        } catch (Exception failure) {
            BeyondTheCosmos.LOGGER.warn("Solar system map: could not load {}", source, failure);
            return source;
        }
        return id;
    }
    private static NativeImage half(NativeImage image) {
        int width = image.getWidth() / 2, height = image.getHeight() / 2;
        var smaller = new NativeImage(NativeImage.Format.RGBA, width, height, false);
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++) {
                int a = image.getPixelRGBA(2 * x, 2 * y), b = image.getPixelRGBA(2 * x + 1, 2 * y),
                        c = image.getPixelRGBA(2 * x, 2 * y + 1), d = image.getPixelRGBA(2 * x + 1, 2 * y + 1);
                int pixel = 0;
                for (int shift = 0; shift < 32; shift += 8)
                    pixel |= ((((a >>> shift) & 0xFF) + ((b >>> shift) & 0xFF) + ((c >>> shift) & 0xFF) + ((d >>> shift) & 0xFF) + 2) / 4) << shift;
                smaller.setPixelRGBA(x, y, pixel);
            }
        return smaller;
    }
    private static final class Mipmapped extends AbstractTexture {
        @Override public void load(ResourceManager manager) {}
    }
    private MapTextures() {}
}
