package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.sable.SableCoupling;
import com.beyondthecosmos.rocketry.sable.SableDocking;
import com.beyondthecosmos.rocketry.sable.SableRocketry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class Coupling {
    private static final Map<ResourceKey<Level>, Set<DecouplerBlockEntity>> DECOUPLERS = new HashMap<>();
    static void add(DecouplerBlockEntity decoupler) {
        if (decoupler.getLevel() != null)
            DECOUPLERS.computeIfAbsent(decoupler.getLevel().dimension(), d -> Collections.newSetFromMap(new IdentityHashMap<>())).add(decoupler);
    }
    static void remove(DecouplerBlockEntity decoupler) {
        var loaded = decoupler.getLevel() == null ? null : DECOUPLERS.get(decoupler.getLevel().dimension());
        if (loaded != null) loaded.remove(decoupler);
    }
    public static List<DecouplerBlockEntity> decouplers(Level level) {
        var loaded = DECOUPLERS.get(level.dimension());
        if (loaded == null || loaded.isEmpty()) return List.of();
        loaded.removeIf(decoupler -> decoupler.isRemoved() || decoupler.getLevel() != level
                || sable() && SableRocketry.leftBehind(decoupler));
        return new ArrayList<>(loaded);
    }

    private static final Map<ResourceKey<Level>, Map<UUID, DockingPortBlockEntity>> PORTS = new HashMap<>();
    static void add(DockingPortBlockEntity port) {
        if (port.getLevel() == null) return;
        var ports = PORTS.computeIfAbsent(port.getLevel().dimension(), d -> new HashMap<>());
        var other = ports.get(port.id());
        if (other != null && other != port && !gone(other) && !other.getBlockPos().equals(port.getBlockPos())) port.copied();
        ports.put(port.id(), port);
    }
    static void remove(DockingPortBlockEntity port) {
        var ports = port.getLevel() == null ? null : PORTS.get(port.getLevel().dimension());
        if (ports != null) ports.remove(port.id(), port);
    }
    @Nullable public static DockingPortBlockEntity port(Level level, @Nullable UUID id) {
        var ports = id == null ? null : PORTS.get(level.dimension());
        var port = ports == null ? null : ports.get(id);
        if (port != null && (gone(port) || port.getLevel() != level)) {
            ports.remove(id, port);
            return null;
        }
        return port;
    }
    public static List<DockingPortBlockEntity> ports(Level level) {
        var ports = PORTS.get(level.dimension());
        if (ports == null || ports.isEmpty()) return List.of();
        ports.values().removeIf(port -> gone(port) || port.getLevel() != level);
        return new ArrayList<>(ports.values());
    }
    private static boolean gone(BlockEntity entity) {
        return entity.isRemoved() || sable() && SableRocketry.leftBehind(entity);
    }

    public static void undock(DockingPortBlockEntity port) {
        if (sable()) SableDocking.undock(port);
        else port.setPartner(null);
    }
    public static Component describe(DockingPortBlockEntity port) {
        if (!sable()) return Component.translatable("message.beyondthecosmos.port_no_crafts");
        if (port.resting > 0) return Component.translatable("message.beyondthecosmos.port_resting");
        return Component.translatable(port.partedFrom() != null ? "message.beyondthecosmos.port_parted" : "message.beyondthecosmos.port_free");
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        DECOUPLERS.clear();
        PORTS.clear();
        if (sable()) SableDocking.stopped();
    }

    public static Component stage(ControlPanelBlockEntity panel) {
        if (!sable()) return Component.translatable("message.beyondthecosmos.stage_none");
        return SableCoupling.stage(panel);
    }
    public static int[] plan(ControlPanelBlockEntity panel) {
        return sable() ? SableCoupling.plan(panel) : new int[0];
    }
    static void fire(DecouplerBlockEntity decoupler) {
        if (sable() && SableCoupling.fire(decoupler)) return;
        if (!(decoupler.getLevel() instanceof ServerLevel level)) return;
        level.setBlock(decoupler.getBlockPos(), decoupler.getBlockState().setValue(DecouplerBlock.FIRED, true), Block.UPDATE_ALL);
        effects(level, Vec3.atCenterOf(decoupler.getBlockPos()), decoupler.facing(), decoupler.kind());
    }
    public static Component describe(DecouplerBlockEntity decoupler) {
        if (decoupler.fired()) return Component.translatable("message.beyondthecosmos.decoupler_fired");
        return sable() ? SableCoupling.describe(decoupler)
                : Component.translatable("message.beyondthecosmos.decoupler_no_craft");
    }

    public static void effects(ServerLevel level, Vec3 at, Direction out, DecouplerBlock.Kind kind) {
        effects(level, at, new Vec3(out.getStepX(), out.getStepY(), out.getStepZ()), kind);
    }
    public static void effects(ServerLevel level, Vec3 at, Vec3 out, DecouplerBlock.Kind kind) {
        Vec3 face = at.add(out.scale(0.5));
        level.sendParticles(ParticleTypes.POOF, face.x, face.y, face.z, kind == DecouplerBlock.Kind.STACK ? 14 : 8, 0.35, 0.35, 0.35, 0.04);
        level.sendParticles(ParticleTypes.SMOKE, face.x, face.y, face.z, 10, 0.25, 0.25, 0.25, 0.02);
        level.playSound(null, face.x, face.y, face.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.BLOCKS, 1.4f, kind == DecouplerBlock.Kind.STACK ? 0.7f : 0.9f);
        level.playSound(null, face.x, face.y, face.z, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.0f, 0.6f);
    }

    public static boolean together(BlockEntity part, ControlPanelBlockEntity panel) {
        return !sable() || SableCoupling.together(part, panel);
    }
    public static ControlPanelBlockEntity flying(ControlPanelBlockEntity panel) {
        return sable() ? SableCoupling.flying(panel) : panel;
    }
    public static List<ControlPanelBlockEntity> flownBy(ControlPanelBlockEntity panel) {
        return sable() ? SableCoupling.flownBy(panel) : List.of(panel);
    }

    public record Reach(Set<BlockPos> own, Set<BlockPos> all) {}
    @Nullable public static Reach reach(BlockEntity part, boolean whole) {
        return sable() ? SableCoupling.reach(part, whole) : null;
    }
    public static boolean waits(ThrusterBlockEntity engine, @Nullable Set<BlockPos> own) {
        return own != null && sable() && SableCoupling.waits(engine, own);
    }
    public static int[][] instruments(ControlPanelBlockEntity panel) {
        return sable() ? SableCoupling.instruments(panel) : new int[][] {new int[0], new int[0]};
    }

    private static Boolean sable;
    public static boolean sable() {
        if (sable == null) sable = ModList.get().isLoaded("sable");
        return sable;
    }
    private Coupling() {}
}
