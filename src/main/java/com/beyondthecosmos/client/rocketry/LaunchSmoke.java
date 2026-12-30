package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.rocketry.sable.SableCraftView;
import com.beyondthecosmos.rocketry.SolidBoosterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/** The smoke a rocket's engines raise. */
public final class LaunchSmoke {
    public enum Puff { BILLOW, STEAM, TRAIL, DUST, SPARK }

    public static final int MOST = 7000;
    private static final float[] CAPS = {14, 8, 12, 4};
    private static final int BILLOWS = 0, TRAILS = 1, DUST = 2, SPARKS = 3;
    private static final float[] WANTED = new float[4], SHARE = {1, 1, 1, 1};
    private static long tickSeen = Long.MIN_VALUE;
    @Nullable private static Level levelSeen;

    private static final class Spot {
        @Nullable Vec3 trailFrom;
        long trailTick;
        @Nullable Vec3 probed;
        long probedTick;
        final float[] open = new float[8];
        float openAll;
        Vec3 across1 = new Vec3(1, 0, 0), across2 = new Vec3(0, 0, 1);
    }
    private static final Map<ThrusterBlockEntity, Spot> SPOTS = new WeakHashMap<>();

    public static void tick(Level level, BlockPos pos, BlockState state, ThrusterBlockEntity thruster) {
        Minecraft game = Minecraft.getInstance();
        if (!(level instanceof ClientLevel world) || level != game.level) return;
        if (levelSeen != level) {
            levelSeen = level;
            LaunchSmokeParticle.alive = 0;
            SPOTS.clear();
        }
        long now = level.getGameTime();
        if (now != tickSeen) {
            tickSeen = now;
            float amount = amount(game);
            for (int i = 0; i < 4; i++) {
                SHARE[i] = WANTED[i] <= 0 ? 1 : Math.min(1, CAPS[i] * amount / WANTED[i]);
                WANTED[i] = 0;
            }
        }
        float power = thruster.shownPower(1);
        Spot spot = SPOTS.computeIfAbsent(thruster, t -> new Spot());
        if (power < 0.05f || amount(game) <= 0 || !(state.getBlock() instanceof ThrusterBlock engine)) {
            spot.trailFrom = null;
            return;
        }
        float bell = engine.nozzleScale(), size = size(engine);
        boolean solid = engine instanceof SolidBoosterBlock;
        Vec3 way = Vec3.atLowerCornerOf(thruster.exhaust().getNormal());
        Vec3 mouth = Vec3.atCenterOf(pos).add(way.scale(0.5 + engine.nozzleOut()));
        if (ModList.get().isLoaded("sable")) {
            Vec3[] real = SableCraftView.inWorld(pos, mouth, way);
            if (real != null) {
                mouth = real[0];
                way = real[1].normalize();
            }
        }
        RandomSource random = world.random;
        float air = PlumeAir.pressure(level, mouth.y);
        trail(world, spot, mouth, way, power, bell, solid, air, now, random);

        double reach = (8 + 18 * power) * Math.pow(size, 2.2) * (air > 0.02f ? 1 : 0.7);
        Hit hit = ground(level, mouth.add(way.scale(0.01)), way, reach);
        if (hit == null || LaunchSmokeParticle.alive >= MOST) return;
        float near = (float) (1 - Math.pow(hit.distance / reach, 2)), strength = power * near;
        if (strength < 0.03f) return;
        probe(level, spot, hit, now);
        boolean airy = PlumeAir.pressure(level, hit.at.y) > 0.02f;
        if (airy) billows(world, spot, hit, strength, size, random);
        else dust(world, spot, hit, strength, size, random);
        sparks(world, spot, hit, strength, size, random);
    }

    public static float size(ThrusterBlock engine) {
        return (float) Math.pow(Math.max(0.05, engine.maxThrust() / ThrusterBlock.BASIC_THRUST), 0.215);
    }
    private static float puffSize(float size) { return Math.min(size, 1.7f) + 0.5f * Math.max(0, size - 1.7f); }

    public static float amount() { return amount(Minecraft.getInstance()); }
    private static float amount(Minecraft game) {
        float setting = (float) (double) CosmosClientConfig.get(CosmosClientConfig.LAUNCH_SMOKE);
        return setting * switch (game.options.particles().get()) {
            case ALL -> 1f;
            case DECREASED -> 0.45f;
            case MINIMAL -> 0.15f;
        };
    }
    private static int count(int kind, float wanted, RandomSource random) {
        WANTED[kind] += wanted;
        float made = wanted * SHARE[kind];
        int whole = (int) made;
        return whole + (random.nextFloat() < made - whole ? 1 : 0);
    }

    private static void billows(ClientLevel level, Spot spot, Hit hit, float strength, float size, RandomSource random) {
        int make = count(BILLOWS, 1.2f * strength * size * size, random);
        float speedScale = (float) Math.sqrt(size), puff = (float) Math.pow(puffSize(size), 1.3);
        for (int i = 0; i < make && LaunchSmokeParticle.alive < MOST; i++) {
            Vec3 out = outward(spot, hit, random, 0.08f, 0.28f);
            float speed = (0.25f + 0.75f * strength) * LaunchSmokeParticle.between(random, 0.5f, 1.4f) * speedScale;
            Vec3 at = start(hit, random, 0.6 * size);
            float from = LaunchSmokeParticle.between(random, 0.9f, 1.7f) * puff;
            float grown = from * LaunchSmokeParticle.between(random, 2.5f, 4.5f);
            if (hit.water) {
                float tone = LaunchSmokeParticle.between(random, 0.93f, 1f);
                add(new LaunchSmokeParticle(level, Puff.STEAM, at.x, at.y, at.z, out.x * speed, out.y * speed, out.z * speed, from, grown,
                        200 + random.nextInt(160), tone, tone, tone, LaunchSmokeParticle.between(random, 0.55f, 0.8f), 6, 0.006f));
            } else {
                float tone = LaunchSmokeParticle.between(random, 0.72f, 0.97f);
                add(new LaunchSmokeParticle(level, Puff.BILLOW, at.x, at.y, at.z, out.x * speed, out.y * speed, out.z * speed, from, grown,
                        300 + random.nextInt(260), tone, tone * 0.97f, tone * 0.93f, LaunchSmokeParticle.between(random, 0.55f, 0.8f), 25, 0.005f));
            }
        }
    }

    private static void dust(ClientLevel level, Spot spot, Hit hit, float strength, float size, RandomSource random) {
        int make = count(DUST, 1.5f * strength * size * size, random);
        MapColor color = hit.state.getMapColor(level, hit.block);
        int rgb = color == MapColor.NONE ? 0x9A9A9A : color.col;
        float red = Math.min(1, (rgb >> 16 & 0xFF) / 255f * 1.35f), green = Math.min(1, (rgb >> 8 & 0xFF) / 255f * 1.35f), blue = Math.min(1, (rgb & 0xFF) / 255f * 1.35f);
        float grain = puffSize(size), speedScale = (float) Math.sqrt(size);
        for (int i = 0; i < make && LaunchSmokeParticle.alive < MOST; i++) {
            Vec3 out = outward(spot, hit, random, 0.12f, 0.35f);
            float speed = (0.35f + 0.7f * strength) * LaunchSmokeParticle.between(random, 0.6f, 1.4f) * speedScale;
            Vec3 at = start(hit, random, 0.4 * size);
            float from = LaunchSmokeParticle.between(random, 0.45f, 0.85f) * grain;
            float shade = LaunchSmokeParticle.between(random, 0.85f, 1.05f);
            add(new LaunchSmokeParticle(level, Puff.DUST, at.x, at.y, at.z, out.x * speed, out.y * speed, out.z * speed, from,
                    from * LaunchSmokeParticle.between(random, 1.8f, 2.8f), 35 + random.nextInt(45), Math.min(1, red * shade), Math.min(1, green * shade),
                    Math.min(1, blue * shade), LaunchSmokeParticle.between(random, 0.55f, 0.8f), 0, 0));
        }
    }

    private static void sparks(ClientLevel level, Spot spot, Hit hit, float strength, float size, RandomSource random) {
        int make = count(SPARKS, 0.6f * strength * size, random);
        for (int i = 0; i < make && LaunchSmokeParticle.alive < MOST; i++) {
            Vec3 out = outward(spot, hit, random, 0.3f, 0.8f);
            float speed = LaunchSmokeParticle.between(random, 0.5f, 1.4f) * (0.5f + 0.5f * strength);
            Vec3 at = start(hit, random, 0.3 * size);
            float from = LaunchSmokeParticle.between(random, 0.08f, 0.16f);
            add(new LaunchSmokeParticle(level, Puff.SPARK, at.x, at.y, at.z, out.x * speed, out.y * speed, out.z * speed, from, from,
                    8 + random.nextInt(12), 1, 1, 1, 1, 0, 0));
        }
    }

    private static void trail(ClientLevel level, Spot spot, Vec3 mouth, Vec3 way, float power, float bell, boolean solid, float air, long now,
                              RandomSource random) {
        Vec3 end = mouth.add(way.scale((2.2 + 3.6 * power) * bell * 0.8));
        Vec3 from = spot.trailFrom != null && now - spot.trailTick <= 2 && spot.trailFrom.distanceToSqr(end) < 80 * 80 ? spot.trailFrom : end;
        spot.trailFrom = end;
        spot.trailTick = now;
        float thick = (float) Math.pow(Mth.clamp(air, 0, 1), 0.6);
        if (power < 0.25f || thick < 0.1f || LaunchSmokeParticle.alive >= MOST) return;
        double gap = from.distanceTo(end), spacing = 1.1 * bell;
        float wanted = (float) Math.min(10, Math.max(1, gap / spacing)) * (solid ? 2.5f : 1) * (0.4f + 0.6f * power);
        int make = count(TRAILS, wanted, random);
        for (int i = 0; i < make && LaunchSmokeParticle.alive < MOST; i++) {
            Vec3 at = from.lerp(end, random.nextDouble()).add(random.nextGaussian() * 0.3 * bell, random.nextGaussian() * 0.3 * bell, random.nextGaussian() * 0.3 * bell);
            float speed = (0.08f + 0.12f * power) * LaunchSmokeParticle.between(random, 0.5f, 1.2f);
            float width = LaunchSmokeParticle.between(random, 0.7f, 1.2f) * (float) Math.pow(bell, 1.2) * (solid ? 1.4f : 1);
            float tone = LaunchSmokeParticle.between(random, 0.8f, 0.94f);
            add(new LaunchSmokeParticle(level, Puff.TRAIL, at.x, at.y, at.z, way.x * speed, way.y * speed, way.z * speed, width,
                    width * LaunchSmokeParticle.between(random, 2.2f, 3.7f), 240 + random.nextInt(180), tone, tone, tone * 0.97f,
                    LaunchSmokeParticle.between(random, 0.45f, 0.65f) * thick, 10, 0.0006f));
        }
    }

    private static void add(LaunchSmokeParticle puff) {
        MADE[puff.kind().ordinal()]++;
        Minecraft.getInstance().particleEngine.add(puff);
    }
    private static final long[] MADE = new long[Puff.values().length];
    public static long made() {
        long all = 0;
        for (long each : MADE) all += each;
        return all;
    }
    public static long made(Puff kind) { return MADE[kind.ordinal()]; }
    public static int alive() { return LaunchSmokeParticle.alive; }

    private static Vec3 start(Hit hit, RandomSource random, double spread) {
        return hit.at.add(hit.normal.scale(0.5)).add(hit.across1(random.nextGaussian() * spread)).add(hit.across2(random.nextGaussian() * spread));
    }

    private static Vec3 outward(Spot spot, Hit hit, RandomSource random, float up, float most) {
        float lift = LaunchSmokeParticle.between(random, up, most);
        if (spot.openAll < 6) {
            Vec3 off = hit.normal.add(spot.across1.scale(random.nextGaussian() * 0.4)).add(spot.across2.scale(random.nextGaussian() * 0.4));
            return off.normalize();
        }
        float pick = random.nextFloat() * spot.openAll;
        int k = 0;
        while (k < 7 && pick > weight(spot.open[k])) pick -= weight(spot.open[k++]);
        double angle = (k + random.nextFloat() - 0.5) * Math.PI / 4;
        return spot.across1.scale(Math.cos(angle)).add(spot.across2.scale(Math.sin(angle))).add(hit.normal.scale(lift));
    }
    private static float weight(float open) { return (float) Math.pow(open + 1, 1.5); }

    private static void probe(Level level, Spot spot, Hit hit, long now) {
        if (spot.probed != null && now - spot.probedTick < 10 && spot.probed.distanceToSqr(hit.at) < 1.5 * 1.5) return;
        spot.probed = hit.at;
        spot.probedTick = now;
        spot.across1 = hit.across1(1);
        spot.across2 = hit.across2(1);
        Vec3 from = hit.at.add(hit.normal.scale(1.2));
        spot.openAll = 0;
        var at = new BlockPos.MutableBlockPos();
        for (int k = 0; k < 8; k++) {
            double angle = k * Math.PI / 4;
            Vec3 along = spot.across1.scale(Math.cos(angle)).add(spot.across2.scale(Math.sin(angle)));
            int free = 0;
            while (free < 24) {
                Vec3 p = from.add(along.scale(free + 1));
                at.set(Mth.floor(p.x), Mth.floor(p.y), Mth.floor(p.z));
                if (!level.hasChunkAt(at) || blocks(level, at, level.getBlockState(at))) break;
                free++;
            }
            spot.open[k] = free;
            spot.openAll += weight(free);
        }
        float longest = 0;
        for (float free : spot.open) longest = Math.max(longest, free);
        if (longest < 3) spot.openAll = 0;
    }

    private record Hit(Vec3 at, Vec3 normal, double distance, BlockPos block, BlockState state, boolean water) {
        Vec3 across1(double length) { return (Math.abs(normal.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).cross(normal).normalize().scale(length); }
        Vec3 across2(double length) { return normal.cross(across1(1)).normalize().scale(length); }
    }

    @Nullable private static Hit ground(Level level, Vec3 from, Vec3 way, double reach) {
        int x = Mth.floor(from.x), y = Mth.floor(from.y), z = Mth.floor(from.z);
        int stepX = way.x > 1e-9 ? 1 : way.x < -1e-9 ? -1 : 0, stepY = way.y > 1e-9 ? 1 : way.y < -1e-9 ? -1 : 0, stepZ = way.z > 1e-9 ? 1 : way.z < -1e-9 ? -1 : 0;
        double nextX = stepX == 0 ? Double.MAX_VALUE : (stepX > 0 ? x + 1 - from.x : from.x - x) / Math.abs(way.x);
        double nextY = stepY == 0 ? Double.MAX_VALUE : (stepY > 0 ? y + 1 - from.y : from.y - y) / Math.abs(way.y);
        double nextZ = stepZ == 0 ? Double.MAX_VALUE : (stepZ > 0 ? z + 1 - from.z : from.z - z) / Math.abs(way.z);
        double eachX = stepX == 0 ? Double.MAX_VALUE : 1 / Math.abs(way.x), eachY = stepY == 0 ? Double.MAX_VALUE : 1 / Math.abs(way.y),
                eachZ = stepZ == 0 ? Double.MAX_VALUE : 1 / Math.abs(way.z);
        double t = 0;
        Vec3 normal = way.scale(-1);
        var at = new BlockPos.MutableBlockPos();
        for (int steps = 0; t <= reach && steps < 600; steps++) {
            at.set(x, y, z);
            if (!level.hasChunkAt(at)) return null;
            BlockState state = level.getBlockState(at);
            boolean water = state.getFluidState().is(FluidTags.WATER);
            if (water || blocks(level, at, state)) return new Hit(from.add(way.scale(t)), normal, t, at.immutable(), state, water);
            if (nextX < nextY && nextX < nextZ) {
                x += stepX;
                t = nextX;
                nextX += eachX;
                normal = new Vec3(-stepX, 0, 0);
            } else if (nextY < nextZ) {
                y += stepY;
                t = nextY;
                nextY += eachY;
                normal = new Vec3(0, -stepY, 0);
            } else {
                z += stepZ;
                t = nextZ;
                nextZ += eachZ;
                normal = new Vec3(0, 0, -stepZ);
            }
        }
        return null;
    }
    private static boolean blocks(Level level, BlockPos at, BlockState state) {
        return !state.getCollisionShape(level, at).isEmpty() || state.getFluidState().is(FluidTags.LAVA);
    }

    private LaunchSmoke() {}
}
