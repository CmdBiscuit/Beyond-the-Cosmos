package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.rocketry.CarbonHeatShieldBlock;
import com.beyondthecosmos.rocketry.HeatShieldBlock;
import com.beyondthecosmos.space.AeroShape;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.BlockHeat;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.ReentryNews;
import dev.ryanhcode.sable.api.physics.force.ForceGroups;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Create Aeronautics crafts in a world's air. */
public final class CraftAero {
    private static final double COOL = 1;
    public static final double RADIATES = 3.0E-11;
    public static final double ABLATES_FROM = 700;
    public static final double ABLATION_RATE = 0.02;
    public static final double ABLATION_HEAT = 6000;
    private static final double SAME_WAY = Math.cos(Math.toRadians(2));
    private static final int SEND_EVERY = 4;
    private static final double SHOWN_FROM = 450;
    private static final double MOST_FLUX = 3000, HOTTEST = 6000;

    private static final class Aero {
        ServerSubLevel craft;
        @Nullable List<AeroShape.Box> boxes;
        long boxesAt = Long.MIN_VALUE;
        String fingerprint = "";
        @Nullable AeroShape.Shape shape;
        long shapeAt = Long.MIN_VALUE;
        final Long2DoubleOpenHashMap heat = new Long2DoubleOpenHashMap(), ablated = new Long2DoubleOpenHashMap();
        @Nullable ChunkPos plot;
        @Nullable ResourceKey<Level> world;
        int boxMinX, boxMinY, boxMinZ;
        @Nullable Atmosphere.Air air;
        double speed;
        double heatSpeed;
        long seen = Long.MIN_VALUE;
        long sent = Long.MIN_VALUE;
        boolean shown;
        int missing;
        double flux, ablatorUsed;
    }
    private static final Map<UUID, Aero> CRAFTS = new HashMap<>();
    public static int burned;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(CraftAero::step);
        NeoForge.EVENT_BUS.addListener(CraftAero::tick);
    }

    private static void step(ForgeSablePrePhysicsTickEvent event) {
        var system = event.getPhysicsSystem();
        ServerLevel level = system.getLevel();
        var world = level.dimension();
        if (!Atmosphere.airy(world)) return;
        var crafts = SubLevelContainer.getContainer(level);
        if (crafts == null) return;
        double seconds = event.getTimeStep(), drag = CosmosConfig.ATMOSPHERE_DRAG.get();
        double time = level.getGameTime() + system.getPartialPhysicsTick();
        for (ServerSubLevel craft : crafts.getAllSubLevels()) {
            if (craft.isRemoved() || CraftGravity.exempt(craft) || CraftRescale.waiting(craft)) continue;
            var handle = system.getPhysicsHandle(craft);
            var mass = craft.getMassTracker();
            if (handle == null || !handle.isValid() || mass == null || mass.isInvalid()) continue;
            var pose = craft.logicalPose();
            Vector3d centreOfMass = new Vector3d(mass.getCenterOfMass());
            Vector3d centre = pose.transformPosition(new Vector3d(centreOfMass));
            Vector3d velocity = handle.getLinearVelocity(new Vector3d());
            var air = Atmosphere.acting(world, new Vec3(centre.x, centre.y, centre.z), new Vec3(velocity.x, velocity.y, velocity.z), time);
            Aero aero = CRAFTS.get(craft.getUniqueId());
            if (air == null || air.density() <= 0) {
                if (aero != null) aero.air = null;
                continue;
            }
            if (aero == null) {
                aero = new Aero();
                CRAFTS.put(craft.getUniqueId(), aero);
            }
            aero.craft = craft;
            Vector3d moving = handle.getLinearVelocity(new Vector3d()).sub(air.wind().x, air.wind().y, air.wind().z);
            double speed = moving.length();
            aero.air = air;
            aero.speed = speed;
            aero.seen = level.getGameTime();
            double mach = Atmosphere.machShare(speed, air.sound());
            if (speed < 1 || mach <= 0 || drag <= 0) continue;
            Quaterniond turn = new Quaterniond(pose.orientation());
            Vector3d flow = turn.transformInverse(new Vector3d(moving).negate().div(speed));
            var shape = shape(aero, craft, flow, level.getGameTime());
            if (shape == null) continue;
            Vector3d spin = turn.transformInverse(handle.getAngularVelocity(new Vector3d()));
            Vector3d going = turn.transformInverse(new Vector3d(moving));
            double pressure = 0.5 * Atmosphere.CP * air.density() * mach * drag;
            Vector3d at = new Vector3d(), face = new Vector3d(), total = new Vector3d();
            List<double[]> pushes = new ArrayList<>(shape.hits.size());
            for (AeroShape.Hit hit : shape.hits) {
                Direction side = hit.direction();
                double nx = side.getStepX(), ny = side.getStepY(), nz = side.getStepZ();
                double square = Math.max(0.02, -(nx * shape.flow.x + ny * shape.flow.y + nz * shape.flow.z));
                at.set(hit.x - centreOfMass.x, hit.y - centreOfMass.y, hit.z - centreOfMass.z);
                spin.cross(at, face).add(going);
                double into = face.x * nx + face.y * ny + face.z * nz;
                if (into <= 0) continue;
                double impulse = pressure * into * into * hit.area / square * seconds;
                pushes.add(new double[] {hit.x, hit.y, hit.z, -nx * impulse, -ny * impulse, -nz * impulse});
                total.add(-nx * impulse, -ny * impulse, -nz * impulse);
            }
            double most = 0.5 * speed * mass.getMass(), taken = total.length();
            double share = taken > most && taken > 0 ? most / taken : 1;
            var group = craft.getOrCreateQueuedForceGroup(ForceGroups.DRAG.get());
            for (double[] push : pushes)
                group.applyAndRecordPointForce(new Vector3d(push[0], push[1], push[2]), new Vector3d(push[3], push[4], push[5]).mul(share));
        }
    }

    @Nullable private static AeroShape.Shape shape(Aero aero, ServerSubLevel craft, Vector3d flow, long now) {
        var bounds = craft.getPlot().getBoundingBox();
        var mass = craft.getMassTracker();
        String fingerprint = bounds.minX() + "," + bounds.minY() + "," + bounds.minZ() + "," + bounds.maxX() + "," + bounds.maxY() + ","
                + bounds.maxZ() + "," + (float) mass.getMass() + "," + (float) mass.getCenterOfMass().x() + "," + (float) mass.getCenterOfMass().y()
                + "," + (float) mass.getCenterOfMass().z();
        if (aero.boxes == null || !fingerprint.equals(aero.fingerprint) || now - aero.boxesAt > 100 || now < aero.boxesAt) {
            aero.boxes = AeroShape.boxes(craft.getLevel(), bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX(), bounds.maxY(), bounds.maxZ());
            aero.boxesAt = now;
            aero.fingerprint = fingerprint;
            aero.shape = null;
        }
        if (aero.shape != null && aero.shape.flow.dot(flow) >= SAME_WAY) return aero.shape;
        if (aero.shape != null && now - aero.shapeAt < 2 && now >= aero.shapeAt) return aero.shape;
        aero.shape = AeroShape.of(aero.boxes, flow, 128, false);
        aero.shapeAt = now;
        return aero.shape;
    }

    private static void tick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (CRAFTS.isEmpty()) return;
        double heating = CosmosConfig.REENTRY_HEATING.get();
        boolean burnUp = CosmosConfig.REENTRY_BURN_UP.get();
        for (var it = CRAFTS.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            Aero aero = entry.getValue();
            ServerSubLevel craft = aero.craft;
            if (craft == null || craft.isRemoved()) {
                ServerSubLevel moved = find(server, entry.getKey());
                if (moved == null) {
                    if (aero.heat.isEmpty() || ++aero.missing > 200) it.remove();
                    continue;
                }
                aero.craft = craft = moved;
            }
            aero.missing = 0;
            ServerLevel level = (ServerLevel) craft.getLevel();
            long now = level.getGameTime();
            follow(aero, craft);
            boolean inAir = aero.air != null && aero.seen == now && heating > 0;
            double speed = aero.heatSpeed <= 0 ? aero.speed : Math.min(aero.speed, 1.5 * aero.heatSpeed + 20);
            aero.heatSpeed = inAir ? speed : 0;
            double flux = inAir ? Math.min(MOST_FLUX, Atmosphere.heat(aero.air, speed) * heating) : 0;
            aero.flux = flux;
            if (flux < 0.01 && aero.heat.isEmpty()) {
                if (aero.shown) send(server, craft, aero, now);
                if (aero.air == null && now - aero.seen > 200) it.remove();
                continue;
            }
            Long2DoubleOpenHashMap incoming = new Long2DoubleOpenHashMap();
            var shape = aero.shape;
            if (flux >= 0.01 && shape != null) {
                for (AeroShape.Hit hit : shape.hits) incoming.addTo(hit.block, flux * hit.area);
            }
            List<Long> places = new ArrayList<>(aero.heat.keySet());
            for (long key : incoming.keySet()) if (!aero.heat.containsKey(key)) places.add(key);
            boolean changed = false;
            var pos = new BlockPos.MutableBlockPos();
            for (long key : places) {
                pos.set(key);
                BlockState state = level.getBlockState(pos);
                if (state.isAir()) {
                    aero.heat.remove(key);
                    aero.ablated.remove(key);
                    continue;
                }
                double t = aero.heat.getOrDefault(key, Atmosphere.AMBIENT);
                double gained = incoming.get(key) - RADIATES * (t * t * t * t - Math.pow(Atmosphere.AMBIENT, 4));
                if (state.getBlock() instanceof HeatShieldBlock && state.getValue(HeatShieldBlock.ABLATOR) > 0 && t > ABLATES_FROM) {
                    double rate = ABLATION_RATE * (t - ABLATES_FROM) / 1000 * CarbonHeatShieldBlock.ablation(state);
                    gained -= ABLATION_HEAT * rate;
                    double burnt = ablatedInTick(rate);
                    double used = aero.ablated.get(key) + burnt;
                    aero.ablatorUsed += burnt;
                    if (used >= 1.0 / HeatShieldBlock.FULL) {
                        used -= 1.0 / HeatShieldBlock.FULL;
                        state = state.setValue(HeatShieldBlock.ABLATOR, state.getValue(HeatShieldBlock.ABLATOR) - 1);
                        level.setBlock(pos.immutable(), state, Block.UPDATE_CLIENTS);
                    }
                    aero.ablated.put(key, used);
                }
                t = Math.clamp(t + gained / 20, Atmosphere.AMBIENT, HOTTEST);
                if (t < Atmosphere.AMBIENT + COOL) {
                    aero.heat.remove(key);
                    continue;
                }
                aero.heat.put(key, t);
                if (burnUp && t > BlockHeat.limit(state)) {
                    burnAway(level, craft, pos.immutable(), state);
                    aero.heat.remove(key);
                    aero.ablated.remove(key);
                    changed = true;
                }
            }
            if (changed) aero.boxes = null;
            if (aero.sent == Long.MIN_VALUE || now - aero.sent >= SEND_EVERY || now < aero.sent) send(server, craft, aero, now);
        }
    }

    private static void follow(Aero aero, ServerSubLevel craft) {
        var plot = craft.getPlot();
        var bounds = plot.getBoundingBox();
        var world = craft.getLevel().dimension();
        if (aero.plot != null && (!aero.plot.equals(plot.plotPos) || !world.equals(aero.world))) {
            int dx = bounds.minX() - aero.boxMinX, dy = bounds.minY() - aero.boxMinY, dz = bounds.minZ() - aero.boxMinZ;
            Long2DoubleOpenHashMap heat = new Long2DoubleOpenHashMap(), ablated = new Long2DoubleOpenHashMap();
            aero.heat.forEach((key, t) -> heat.put(BlockPos.offset(key, dx, dy, dz), (double) t));
            aero.ablated.forEach((key, used) -> ablated.put(BlockPos.offset(key, dx, dy, dz), (double) used));
            aero.heat.clear();
            aero.heat.putAll(heat);
            aero.ablated.clear();
            aero.ablated.putAll(ablated);
            aero.boxes = null;
            aero.shape = null;
        }
        aero.plot = plot.plotPos;
        aero.world = world;
        aero.boxMinX = bounds.minX();
        aero.boxMinY = bounds.minY();
        aero.boxMinZ = bounds.minZ();
    }

    private static void burnAway(ServerLevel level, ServerSubLevel craft, BlockPos pos, BlockState state) {
        Vector3d at = craft.logicalPose().transformPosition(new Vector3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5));
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        burned++;
        var handle = RigidBodyHandle.of(craft);
        Vector3d v = handle != null && handle.isValid() ? handle.getLinearVelocity(new Vector3d()) : new Vector3d();
        var news = new ReentryNews.Burned(at.x, at.y, at.z, Block.getId(state), (float) v.x, (float) v.y, (float) v.z);
        for (ServerPlayer player : level.players())
            if (player.position().distanceToSqr(at.x, at.y, at.z) < 768 * 768 && player.connection.hasChannel(ReentryNews.Burned.TYPE))
                PacketDistributor.sendToPlayer(player, news);
    }

    private static void send(MinecraftServer server, ServerSubLevel craft, Aero aero, long now) {
        aero.sent = now;
        List<long[]> hot = new ArrayList<>();
        aero.heat.forEach((key, t) -> { if (t >= SHOWN_FROM) hot.add(new long[] {key, Math.round(t)}); });
        if (hot.isEmpty() && !aero.shown) return;
        hot.sort((a, b) -> Long.compare(b[1], a[1]));
        int count = Math.min(hot.size(), 1024);
        long[] blocks = new long[count];
        char[] kelvin = new char[count];
        for (int i = 0; i < count; i++) {
            blocks[i] = hot.get(i)[0];
            kelvin[i] = (char) Math.min(65535, hot.get(i)[1]);
        }
        aero.shown = count > 0;
        var news = new ReentryNews.Heat(craft.getUniqueId(), blocks, kelvin);
        Vector3d at = craft.logicalPose().position();
        for (ServerPlayer player : ((ServerLevel) craft.getLevel()).players())
            if (player.position().distanceToSqr(at.x(), at.y(), at.z()) < SEEN_WITHIN * SEEN_WITHIN && player.connection.hasChannel(ReentryNews.Heat.TYPE))
                PacketDistributor.sendToPlayer(player, news);
    }
    private static final double SEEN_WITHIN = 1500;

    @Nullable private static ServerSubLevel find(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            if (!Atmosphere.airy(level.dimension())) continue;
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts == null) continue;
            for (ServerSubLevel craft : crafts.getAllSubLevels()) if (!craft.isRemoved() && craft.getUniqueId().equals(id)) return craft;
        }
        return null;
    }

    public static Map<Long, Double> temperatures(UUID craft) {
        Aero aero = CRAFTS.get(craft);
        Map<Long, Double> copy = new HashMap<>();
        if (aero != null) aero.heat.forEach(copy::put);
        return copy;
    }
    public static double flux(UUID craft) {
        Aero aero = CRAFTS.get(craft);
        return aero == null ? 0 : aero.flux;
    }
    public static double ablatorUsed(UUID craft) {
        Aero aero = CRAFTS.get(craft);
        return aero == null ? 0 : aero.ablatorUsed;
    }
    public static double ablatedInTick(double rate) {
        return rate / 20 / CosmosConfig.get(CosmosConfig.HEAT_SHIELD_LIFE);
    }

    private CraftAero() {}
}
