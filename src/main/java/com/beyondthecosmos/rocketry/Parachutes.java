package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.ParachuteBlock.Kind;
import com.beyondthecosmos.rocketry.ParachuteBlock.Stage;
import com.beyondthecosmos.rocketry.sable.SableParachutes;
import com.beyondthecosmos.rocketry.sable.SableRocketry;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.SpaceFrame;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

/** Parachutes: when one may open and when it tears. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class Parachutes {
    public static final double SAFE = 0.85;
    public static final double MIN_DENSITY = 0.0002;
    public static final double TEARS_FROM = 0.1;
    public static final int[] DEPLOY_HEIGHTS = {150, 300, 500, 800, 1200};
    public static final int DEPLOY_HEIGHT = 300;

    public enum Safety { SAFE, RISKY, UNSAFE }

    public static double strain(Kind kind, Atmosphere.Air air, double speed) {
        if (!CosmosConfig.get(CosmosConfig.PARACHUTES_TEAR)) return 0;
        double push = 0.5 * air.density() * speed * speed;
        return Math.max(speed / (kind.machMax * air.sound()), push / kind.pressureMax) / CosmosConfig.get(CosmosConfig.PARACHUTE_STRENGTH);
    }
    public static Safety safety(double strain) { return strain <= SAFE ? Safety.SAFE : strain <= 1 ? Safety.RISKY : Safety.UNSAFE; }
    public static double tearSpeed(Kind kind, Atmosphere.Air air) {
        if (!CosmosConfig.get(CosmosConfig.PARACHUTES_TEAR)) return Double.POSITIVE_INFINITY;
        double strength = CosmosConfig.get(CosmosConfig.PARACHUTE_STRENGTH);
        double bySound = kind.machMax * air.sound() * strength;
        return air.density() <= 0 ? bySound : Math.min(bySound, Math.sqrt(2 * kind.pressureMax * strength / air.density()));
    }
    public static double dragShare(double opening) {
        double t = Mth.clamp(opening, 0, 1);
        return 0.03 + 0.97 * Math.pow(t, 2.5);
    }
    public static double heightAboveGround(Level level, Vec3 at, @Nullable Atmosphere.Air air, double time) {
        if (level.dimension().equals(CelestialBodies.SPACE)) {
            if (air == null) return Double.POSITIVE_INFINITY;
            var body = air.body();
            return body.distanceToSurface(SpaceFrame.toTrue(at, time), time) * body.surfaceScale();
        }
        int x = Mth.floor(at.x), z = Mth.floor(at.z);
        var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        int ground = chunk != null ? chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1 : level.getSeaLevel();
        return at.y - ground;
    }

    public record Motion(Vec3 at, Vec3 velocity) {}
    public static Motion motion(ParachuteBlockEntity chute) {
        Vec3 mouth = chute.mouth();
        if (sable()) {
            var moving = SableParachutes.motion(chute, mouth);
            if (moving != null) return moving;
        }
        return new Motion(mouth, Vec3.ZERO);
    }

    private static final Map<ResourceKey<Level>, Set<ParachuteBlockEntity>> LOADED = new HashMap<>();
    static void add(ParachuteBlockEntity chute) {
        if (chute.getLevel() != null) LOADED.computeIfAbsent(chute.getLevel().dimension(), d -> Collections.newSetFromMap(new IdentityHashMap<>())).add(chute);
    }
    static void remove(ParachuteBlockEntity chute) {
        var chutes = chute.getLevel() == null ? null : LOADED.get(chute.getLevel().dimension());
        if (chutes != null) chutes.remove(chute);
    }
    public static List<ParachuteBlockEntity> loaded(Level level) {
        var chutes = LOADED.get(level.dimension());
        if (chutes == null || chutes.isEmpty()) return List.of();
        chutes.removeIf(chute -> chute.isRemoved() || chute.getLevel() != level || sable() && SableRocketry.leftBehind(chute));
        return new ArrayList<>(chutes);
    }
    public static List<ParachuteBlockEntity> open(Level level) {
        var chutes = LOADED.get(level.dimension());
        if (chutes == null || chutes.isEmpty()) return List.of();
        List<ParachuteBlockEntity> open = new ArrayList<>();
        for (var chute : chutes) if (!chute.isRemoved() && chute.stage() == Stage.OPEN) open.add(chute);
        return open;
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { LOADED.clear(); }

    public static Component press(ControlPanelBlockEntity panel) {
        List<ParachuteBlockEntity> chutes = sable() ? SableParachutes.onCraftOf(panel) : List.of();
        if (chutes.isEmpty()) return Component.translatable("message.beyondthecosmos.chutes_none");
        int[] counts = new int[Stage.values().length];
        for (var chute : chutes) counts[chute.stage().ordinal()]++;
        if (counts[Stage.PACKED.ordinal()] > 0) {
            int lowest = Integer.MAX_VALUE;
            for (var chute : chutes) if (chute.stage() == Stage.PACKED) {
                chute.arm();
                if (chute.kind().main()) lowest = Math.min(lowest, chute.deployHeight());
            }
            return lowest == Integer.MAX_VALUE ? Component.translatable("message.beyondthecosmos.chutes_armed", counts[Stage.PACKED.ordinal()])
                    : Component.translatable("message.beyondthecosmos.chutes_armed_main", counts[Stage.PACKED.ordinal()], lowest);
        }
        if (counts[Stage.ARMED.ordinal()] > 0) {
            for (var chute : chutes) if (chute.stage() == Stage.ARMED) chute.open(true);
            return Component.translatable("message.beyondthecosmos.chutes_opened", counts[Stage.ARMED.ordinal()]);
        }
        if (counts[Stage.OPEN.ordinal()] > 0) {
            for (var chute : chutes) if (chute.stage() == Stage.OPEN) chute.cut();
            return Component.translatable("message.beyondthecosmos.chutes_cut", counts[Stage.OPEN.ordinal()]);
        }
        return Component.translatable("message.beyondthecosmos.chutes_spent");
    }

    private static Boolean sable;
    static boolean sable() {
        if (sable == null) sable = ModList.get().isLoaded("sable");
        return sable;
    }
    private Parachutes() {}
}
