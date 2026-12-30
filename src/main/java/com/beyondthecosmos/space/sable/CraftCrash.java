package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.LandingAirbagsBlock;
import com.beyondthecosmos.rocketry.LandingStrutBlock;
import com.beyondthecosmos.rocketry.LandingStrutBlockEntity;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.Crush;
import com.beyondthecosmos.space.SpaceShift;
import dev.egg.dimensionalsable.SubLevelWarper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePostPhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4d;
import org.joml.Vector3d;

public final class CraftCrash {
    public static final double SPEED = 10;
    public static double crashSpeed() { return CosmosConfig.get(CosmosConfig.CRASH_SPEED); }
    public static final double DEPTH = 12;
    public static final int STEPS = 10;
    public static volatile boolean inTests;
    private static final boolean SMOKE = Boolean.getBoolean("beyondthecosmos.smoke");
    public static int crashes, broken;
    public static volatile double lastSpeed;
    public static volatile int lastBroken;
    public static volatile boolean lastStruts;
    public static volatile double lastSoftened;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(CraftCrash::step);
        NeoForge.EVENT_BUS.addListener(CraftCrash::tick);
    }

    private record Track(ArrayDeque<Vector3d> speeds, ServerLevel level, long time, long since) {}
    private static final long SETTLE = 20;
    public static final Set<UUID> TRACED = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Track> TRACKS = new HashMap<>();
    private record Hit(ServerLevel level, UUID craft, Vector3d thrown, double speed) {}
    private static final List<Hit> HITS = new ArrayList<>();

    private static boolean on(ServerLevel level) {
        boolean testing = SMOKE || level.getServer() instanceof GameTestServer;
        return CosmosConfig.CRAFTS_CRASH.get() && (inTests || !testing);
    }
    public static boolean crashesIn(ServerLevel level) { return on(level); }

    private static void step(ForgeSablePostPhysicsTickEvent event) {
        var system = event.getPhysicsSystem();
        ServerLevel level = system.getLevel();
        if (!on(level)) return;
        var crafts = SubLevelContainer.getContainer(level);
        if (crafts == null) return;
        long time = level.getGameTime();
        for (ServerSubLevel craft : crafts.getAllSubLevels()) {
            if (craft.isRemoved()) continue;
            UUID id = craft.getUniqueId();
            var handle = system.getPhysicsHandle(craft);
            if (handle == null || !handle.isValid() || CraftGravity.exempt(craft)) { TRACKS.remove(id); continue; }
            Vector3d now = handle.getLinearVelocity(new Vector3d());
            Track track = TRACKS.get(id);
            if (track == null || track.level() != level || time - track.time() > 2 || SpaceShift.justMoved(id, time))
                track = new Track(new ArrayDeque<>(), level, time, time);
            else track = new Track(track.speeds(), level, time, track.since());
            TRACKS.put(id, track);
            if (!TRACED.isEmpty() && TRACED.contains(id))
                BeyondTheCosmos.LOGGER.info("Crash trace: {} at {} ({} ticks followed): at Y {}, going {}, {}, {}; touching {}", id, time, time - track.since(),
                        String.format(Locale.ROOT, "%.2f", craft.logicalPose().position().y()),
                        String.format(Locale.ROOT, "%.2f", now.x), String.format(Locale.ROOT, "%.2f", now.y), String.format(Locale.ROOT, "%.2f", now.z),
                        touching(level, craft, crafts.getAllSubLevels()));
            Vector3d thrown = null;
            double least = crashSpeed(), most = least;
            for (Vector3d before : track.speeds()) {
                double going = before.length();
                if (going <= least) continue;
                Vector3d change = new Vector3d(now).sub(before);
                double lost = -change.dot(before) / going;
                if (lost > most) { most = lost; thrown = change; }
            }
            track.speeds().addLast(now);
            while (track.speeds().size() > STEPS) track.speeds().removeFirst();
            if (thrown == null || time - track.since() < SETTLE || !touching(level, craft, crafts.getAllSubLevels())) continue;
            HITS.add(new Hit(level, id, thrown, most));
            track.speeds().clear();
            track.speeds().addLast(now);
        }
    }

    private static boolean touching(ServerLevel level, ServerSubLevel craft, Iterable<ServerSubLevel> crafts) {
        AABB bounds = bounds(craft);
        if (bounds == null) return false;
        AABB round = bounds.inflate(0.35);
        if (!CraftContact.clearOfBlocks(level, round.minY, round.maxY)
                && (level.getBlockCollisions(null, round).iterator().hasNext() || level.containsAnyLiquid(round))) return true;
        List<ServerSubLevel> own = null;
        for (ServerSubLevel other : crafts) {
            if (other == craft || other.isRemoved()) continue;
            AABB them = bounds(other);
            if (them == null || !them.intersects(round)) continue;
            if (own == null) own = SubLevelWarper.getSubLevelGroup(craft);
            if (!own.contains(other)) return true;
        }
        return false;
    }
    @Nullable
    private static AABB bounds(ServerSubLevel craft) {
        var blocks = craft.getPlot().getBoundingBox();
        if (blocks == null) return null;
        var bounds = new BoundingBox3d();
        bounds.set(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX() + 1.0, blocks.maxY() + 1.0, blocks.maxZ() + 1.0);
        bounds.transform(craft.logicalPose(), new Matrix4d(), bounds);
        return bounds.toMojang();
    }

    public static void impact(ServerLevel level, ServerSubLevel craft, Vector3d thrown, double speed) {
        if (!on(level) || speed <= crashSpeed()) return;
        Track track = TRACKS.get(craft.getUniqueId());
        if (track != null && level.getGameTime() - track.since() < SETTLE) return;
        HITS.add(new Hit(level, craft.getUniqueId(), thrown, speed));
        if (track != null) track.speeds().clear();
    }

    private static void tick(ServerTickEvent.Post event) {
        if (HITS.isEmpty()) return;
        var hits = List.copyOf(HITS);
        HITS.clear();
        for (Hit hit : hits) {
            var crafts = SubLevelContainer.getContainer(hit.level());
            if (crafts == null) continue;
            for (ServerSubLevel craft : crafts.getAllSubLevels())
                if (!craft.isRemoved() && craft.getUniqueId().equals(hit.craft())) crash(hit.level(), craft, hit.thrown(), hit.speed());
        }
        if (TRACKS.size() > 512) TRACKS.clear();
    }

    private static void crash(ServerLevel level, ServerSubLevel craft, Vector3d thrown, double speed) {
        crashes++;
        lastSpeed = speed;
        lastStruts = false;
        lastSoftened = 0;
        List<LivingEntity> aboard = aboard(level, craft);
        var pose = craft.logicalPose();
        var plot = craft.getPlot().getBoundingBox();
        var blocks = craft.getLevel();
        if (plot == null) {
            lastBroken = 0;
            hurt(level, aboard, speed);
            return;
        }
        Vector3d back = new Vector3d(thrown).normalize();
        List<long[]> found = new ArrayList<>();
        List<Double> along = new ArrayList<>();
        double front = Double.MAX_VALUE;
        var pos = new BlockPos.MutableBlockPos();
        for (int x = plot.minX(); x <= plot.maxX(); x++) for (int y = plot.minY(); y <= plot.maxY(); y++) for (int z = plot.minZ(); z <= plot.maxZ(); z++) {
            pos.set(x, y, z);
            if (blocks.getBlockState(pos).isAir()) continue;
            Vector3d at = pose.transformPosition(new Vector3d(x + 0.5, y + 0.5, z + 0.5));
            double a = at.dot(back);
            found.add(new long[] {pos.asLong()});
            along.add(a);
            front = Math.min(front, a);
        }
        double takes = 0;
        boolean legs = false;
        for (int i = 0; i < found.size(); i++) {
            if (along.get(i) - front > 1.5) continue;
            BlockPos at = BlockPos.of(found.get(i)[0]);
            var block = blocks.getBlockState(at).getBlock();
            if (block instanceof LandingAirbagsBlock) takes = LandingAirbagsBlock.TAKES;
            else if (block instanceof LandingStrutBlock strut && speed <= strut.size().breaksAt
                    && blocks.getBlockEntity(at) instanceof LandingStrutBlockEntity leg && !leg.broken
                    && leg.extension() >= LandingStrutBlockEntity.LEAST) legs = true;
        }
        if (takes > 0 && speed - takes <= crashSpeed() || legs) {
            boolean airbags = takes > 0 && speed - takes <= crashSpeed();
            lastStruts = true;
            lastSoftened = airbags ? takes : speed;
            lastBroken = 0;
            BeyondTheCosmos.LOGGER.info("Crash: {} came down on its landing {} at {} blocks a second: nothing broken", craft.getUniqueId(),
                    airbags ? "airbags" : "legs", String.format(Locale.ROOT, "%.1f", speed));
            hurt(level, aboard, airbags ? speed - takes : speed);
            return;
        }
        if (takes > 0) {
            speed -= takes;
            lastStruts = true;
            lastSoftened = takes;
        }
        double deep = (speed - crashSpeed()) / DEPTH * CosmosConfig.get(CosmosConfig.CRASH_SEVERITY);
        var random = level.getRandom();
        int count = 0;
        for (int i = 0; i < found.size(); i++) {
            BlockPos at = BlockPos.of(found.get(i)[0]);
            BlockState state = blocks.getBlockState(at);
            if (state.isAir()) continue;
            double weakness = 675 / Math.max(1, Crush.limit(state));
            double depth = along.get(i) - front;
            if (depth + random.nextDouble() >= deep * weakness) continue;
            Vector3d world = pose.transformPosition(new Vector3d(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5));
            blocks.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            count++;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), world.x, world.y, world.z, 12, 0.35, 0.35, 0.35, 0.15);
            if (count <= 8) level.playSound(null, world.x, world.y, world.z, state.getSoundType().getBreakSound(), SoundSource.BLOCKS, 1.4f, 0.7f);
        }
        if (count > 6) level.sendParticles(ParticleTypes.EXPLOSION, pose.position().x(), pose.position().y(), pose.position().z(), 2 + count / 12, 1.5, 1.0, 1.5, 0);
        broken += count;
        lastBroken = count;
        hurt(level, aboard, speed);
        BeyondTheCosmos.LOGGER.info("Crash: {} hit at {} blocks a second, {} block(s) broken, {} aboard{}", craft.getUniqueId(),
                String.format(Locale.ROOT, "%.1f", speed), count, aboard.size(), aboard.isEmpty() ? "" : " (" + aboard.get(0).getType().getDescriptionId() + " at "
                        + aboard.get(0).blockPosition().toShortString() + ", hurt " + String.format(Locale.ROOT, "%.1f", Math.max(0, speed * speed / 64 - 3)) + ")");
    }

    private static void hurt(ServerLevel level, List<LivingEntity> aboard, double speed) {
        float damage = (float) (speed * speed / 64 - 3);
        if (damage <= 0 || !CosmosConfig.get(CosmosConfig.CRASHES_HURT_CREW)) return;
        for (LivingEntity living : aboard) {
            if (living instanceof Player player && (player.isCreative() || player.isSpectator())) continue;
            living.hurt(level.damageSources().fall(), damage);
        }
    }

    private static List<LivingEntity> aboard(ServerLevel level, ServerSubLevel craft) {
        List<LivingEntity> aboard = new ArrayList<>();
        for (var member : CraftCrossing.crew(level, List.of(craft))) aboard.add(member.player());
        AABB bounds = bounds(craft);
        if (bounds != null)
            for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, bounds.inflate(4))) {
                if (aboard.contains(living)) continue;
                boolean on = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(living) == craft;
                if (on || bounds.inflate(1.5).intersects(living.getBoundingBox())) aboard.add(living);
            }
        return aboard;
    }

    private CraftCrash() {}
}
