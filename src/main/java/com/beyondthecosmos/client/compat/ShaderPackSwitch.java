package com.beyondthecosmos.client.compat;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.space.PackSkyLayer;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.GiantWorld;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Shader packs on Earth and Mars, this mod's own look in space and on the Moon. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class ShaderPackSwitch {
    private static final Path MARKER = FMLPaths.CONFIGDIR.get().resolve(BeyondTheCosmos.MOD_ID + "-shaders-paused");
    private static boolean started;
    private static ResourceKey<Level> lastWorld;
    private static int pauses, resumes, everyPackOffPauses;

    public static boolean packOff(ResourceKey<Level> world) {
        if (world.equals(CelestialBodies.MARS_DIMENSION)) return !option(CosmosClientConfig.SHADER_PACKS_ON_MARS, true);
        boolean edition = PackSkyLayer.edition() || paused() && pausedEdition();
        if (GiantWorld.is(world)) return !edition;
        if (everyPackOff(world)) return true;
        if (world.equals(CelestialBodies.VENUS_DIMENSION)) return !option(CosmosClientConfig.SHADER_PACKS_ON_VENUS, false) && !edition;
        return CelestialBodies.isCosmos(world) && !option(CosmosClientConfig.SHADER_PACKS_IN_SPACE, false) && !edition;
    }

    public static boolean everyPackOff(ResourceKey<Level> world) {
        return world.equals(CelestialBodies.TITAN_DIMENSION) || gargantuas(world);
    }

    private static boolean gargantuas(ResourceKey<Level> world) {
        return CelestialBodies.forSurface(world).filter(CelestialBodies::gargantuaPlanet).isPresent();
    }

    public static boolean paused() { return Files.exists(MARKER); }
    private static Boolean pausedEdition;
    private static boolean pausedEdition() {
        if (pausedEdition == null) {
            boolean edition = false;
            try {
                edition = Files.exists(MARKER) && Files.readString(MARKER).contains(EDITION);
            } catch (IOException unread) {
                BeyondTheCosmos.LOGGER.warn("Could not read {}", MARKER, unread);
            }
            pausedEdition = edition;
        }
        return pausedEdition;
    }
    private static final String EDITION = "edition=true";

    public static int pauses() { return pauses; }
    public static int resumes() { return resumes; }
    public static int everyPackOffPauses() { return everyPackOffPauses; }

    @SubscribeEvent
    public static void beforeFrame(RenderFrameEvent.Pre event) {
        if (!ShaderPacks.available()) return;
        var game = Minecraft.getInstance();
        ResourceKey<Level> world = game.level == null ? null : game.level.dimension();
        if (started && Objects.equals(world, lastWorld)) return;
        started = true;
        lastWorld = world;
        boolean away = world != null && packOff(world);
        if (away && ShaderPacks.enabled()) {
            boolean edition = PackSkyLayer.edition();
            mark(true, edition);
            pauses++;
            if (everyPackOff(world)) everyPackOffPauses++;
            BeyondTheCosmos.LOGGER.info("Shader pack switched off in {} (back on {})", world.location(),
                    edition ? "when you leave it" : "when you leave it for Earth or Mars");
            ShaderPacks.setEnabled(false);
            String told = "message.beyondthecosmos.shaders_paused";
            if (world.equals(CelestialBodies.VENUS_DIMENSION)) told = "message.beyondthecosmos.shaders_paused_venus";
            if (world.equals(CelestialBodies.JUPITER_DIMENSION)) told = "message.beyondthecosmos.shaders_paused_jupiter";
            if (world.equals(CelestialBodies.SATURN_DIMENSION)) told = "message.beyondthecosmos.shaders_paused_saturn";
            if (world.equals(CelestialBodies.TITAN_DIMENSION)) told = "message.beyondthecosmos.shaders_paused_titan";
            if (gargantuas(world)) told = "message.beyondthecosmos.shaders_paused_gargantua";
            if (game.player != null) game.player.displayClientMessage(Component.translatable(told), true);
        } else if (!away && paused()) {
            mark(false, false);
            resumes++;
            BeyondTheCosmos.LOGGER.info("Shader pack switched back on{}", world == null ? "" : " in " + world.location());
            ShaderPacks.setEnabled(true);
        }
    }

    private static boolean option(ModConfigSpec.BooleanValue value, boolean fallback) {
        try {
            return value.get();
        } catch (IllegalStateException notLoaded) {
            return fallback;
        }
    }

    private static void mark(boolean paused, boolean edition) {
        pausedEdition = paused && edition;
        try {
            if (paused) Files.writeString(MARKER, "Beyond the Cosmos switched the shader pack off beyond Earth; it switches it back on at Earth.\n"
                    + (edition ? EDITION + "\n" : ""));
            else Files.deleteIfExists(MARKER);
        } catch (IOException failed) {
            BeyondTheCosmos.LOGGER.warn("Could not {} {}", paused ? "write" : "remove", MARKER, failed);
        }
    }

    private ShaderPackSwitch() {}
}
