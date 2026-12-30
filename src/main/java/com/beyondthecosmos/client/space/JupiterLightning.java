package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.GiantWorld;
import com.beyondthecosmos.space.JupiterWorld;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.lwjgl.opengl.GL11;

/** Lightning in the storms of Jupiter's own world. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class JupiterLightning {
    static final float[] TOWERS = {640, 330, 300};
    private static final double TOP_FLOOR = 430, BASE_CEIL = 350, MEAN_HEAPS = 46, MEAN_LUMPS = 22, DROOP = 70, SHADER_BASE = 330;
    private static final double SLOT = 0.5;
    private static final double CHANCE = 0.03;
    private static final double REACH = 3600, HEARD = 4200;
    private static final double ALWAYS_HEARD = 700;
    private static final double RISE = 0.006;
    private static final int IN_CLOUD = 0, TO_CLOUD = 1, TO_AIR = 2, DOWN = 3;

    private static double clock;
    private static long lastNanos;
    private static final Map<Long, Flash> FLASHES = new LinkedHashMap<>(64, 0.75f, true);
    private static final Set<Long> HEARD_IDS = new HashSet<>();
    private static final List<double[]> THUNDER = new ArrayList<>();
    private static List<Flash> active = List.of();
    private static double activeAt = -1;
    private static Flash forced;
    private static int begun, boltsDrawn, thunders;

    static double clock() { return clock; }
    static float shaderClock() { return (float) (clock % 15_360); }
    public static int begun() { return begun; }
    public static int boltsDrawn() { return boltsDrawn; }
    public static int thunders() { return thunders; }

    private static boolean quiet, held;
    public static void quiet(boolean on) { quiet = on; activeAt = -1; glowAt = -1; }
    public static boolean quiet() { return quiet; }
    public static void hold(boolean on) { held = on; activeAt = -1; glowAt = -1; }
    private static double timeOf(Flash flash) { return held && flash == forced ? flash.start + RISE : clock; }

    public static double cloudTop(int deck, double x, double z, double gameTime) {
        return TOP_FLOOR + MEAN_HEAPS + towerAt(deck, x + drift(gameTime) + deck * 2731.0, z + deck * 5461.0) - lower(deck);
    }
    public static double cloudBase(int deck, double x, double z, double gameTime) {
        return BASE_CEIL - MEAN_LUMPS - DROOP * StormNoise.storm(x + drift(gameTime) + deck * 2731.0, z + deck * 5461.0) - lower(deck);
    }
    static float inThunderhead(Vec3 at, double gameTime) {
        if (at.y < JupiterWorld.DECK_TOPS[0] - 20 || at.y > JupiterWorld.DECK_TOPS[0] + TOWERS[0] + 160 || !JupiterClouds.active()) return 0;
        return (float) Math.clamp((cloudTop(0, at.x, at.z, gameTime) - at.y) / 50, 0, 1);
    }
    public static Vec3 clearSpot(int deck, Vec3 near, double gameTime) {
        for (int ring = 0; ring <= 40; ring++) for (int k = 0; k < Math.max(1, ring * 6); k++) {
            double angle = k * 2 * Math.PI / Math.max(1, ring * 6), x = near.x + ring * 120 * Math.cos(angle), z = near.z + ring * 120 * Math.sin(angle);
            double most = 0;
            for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++)
                most = Math.max(most, StormNoise.tower(x + i * 120 - 120 + drift(gameTime) + deck * 2731.0, z + j * 120 + deck * 5461.0));
            if (most < 0.12) return new Vec3(x, near.y, z);
        }
        return near;
    }
    public static Vec3 carried(Vec3 place, double ticks) {
        return place.add(-JupiterClouds.wind() * ticks / 20, 0, 0);
    }
    public static Vec3 towerNear(int deck, Vec3 eye, double gameTime) {
        for (double far = 400; far <= 2400; far += 60) for (int k = 0; k < 36; k++) {
            double angle = k * Math.PI / 18, x = eye.x + far * Math.cos(angle), z = eye.z + far * Math.sin(angle);
            double mapX = x + drift(gameTime) + deck * 2731.0, mapZ = z + deck * 5461.0;
            if (StormNoise.tower(mapX, mapZ) > 0.7) return new Vec3(x, TOP_FLOOR + 0.6 * towerAt(deck, mapX, mapZ) - lower(deck), z);
        }
        return null;
    }

    @SubscribeEvent
    public static void frame(RenderFrameEvent.Pre event) {
        long now = System.nanoTime();
        if (lastNanos != 0 && !Minecraft.getInstance().isPaused()) clock += Math.clamp((now - lastNanos) / 1.0e9, 0, 0.25);
        lastNanos = now;
    }

    static final class Flash {
        final long id;
        final int deck, kind;
        final double mapX, y, mapZ, start, leader;
        final float strength, reach;
        final double[] strokeAt;
        final float[] strokePeak, strokeDecay;
        final Vec3 toEnd;
        final long seed;
        private float[] bolt;

        Flash(long id, int deck, int kind, double mapX, double y, double mapZ, double start, double leader, float strength, float reach,
              double[] strokeAt, float[] strokePeak, float[] strokeDecay, Vec3 toEnd, long seed) {
            this.id = id; this.deck = deck; this.kind = kind; this.mapX = mapX; this.y = y; this.mapZ = mapZ; this.start = start; this.leader = leader;
            this.strength = strength; this.reach = reach; this.strokeAt = strokeAt; this.strokePeak = strokePeak; this.strokeDecay = strokeDecay;
            this.toEnd = toEnd; this.seed = seed;
        }
        double from() { return start - leader; }
        double until() { return start + strokeAt[strokeAt.length - 1] + 7 * strokeDecay[strokeDecay.length - 1]; }
        float light(double time) {
            double since = time - start;
            if (since < 0) {
                double way = 1 + since / leader;
                return way <= 0 ? 0 : (float) (0.03 + 0.06 * way) * strength;
            }
            return strokes(since) * strength;
        }
        float strokes(double since) {
            float sum = 0;
            for (int i = 0; i < strokeAt.length; i++) {
                double after = since - strokeAt[i];
                if (after < 0) break;
                sum += strokePeak[i] * (float) (after < RISE ? after / RISE : Math.exp(-(after - RISE) / strokeDecay[i]));
            }
            return sum;
        }
        float first(double since) {
            return since < 0 ? 0 : strokePeak[0] * (float) (since < RISE ? since / RISE : Math.exp(-(since - RISE) / strokeDecay[0]));
        }
        Vec3 world(double drift) {
            return new Vec3(mapX - drift - deck * 2731.0, y - lower(deck), mapZ - deck * 5461.0);
        }
    }

    static double lower(int deck) { return SHADER_BASE - JupiterWorld.DECK_BASES[deck]; }
    static double drift(double gameTime) { return gameTime / 20.0 * JupiterClouds.wind() % 16_384; }

    static double towerAt(int deck, double mapX, double mapZ) {
        double breath = 0.87 + 0.13 * Math.sin(shaderClock() * (2 * Math.PI / 240) + StormNoise.phase(mapX, mapZ) * 2 * Math.PI);
        return TOWERS[deck] * StormNoise.tower(mapX, mapZ) * breath;
    }

    static List<Flash> active(Vec3 eye, double gameTime) {
        if (activeAt == clock) return active;
        activeAt = clock;
        if (!JupiterClouds.active()) { active = List.of(); return active; }
        double drift = drift(gameTime);
        List<Flash> found = new ArrayList<>();
        long slot = (long) Math.floor(clock / SLOT);
        double cell = StormNoise.CELL;
        for (int deck = 0; deck < 3; deck++) {
            double middle = 0.5 * (JupiterWorld.DECK_TOPS[deck] + JupiterWorld.DECK_BASES[deck]);
            if (quiet || Math.abs(eye.y - middle) > 1500) continue;
            double mapX = eye.x + drift + deck * 2731.0, mapZ = eye.z + deck * 5461.0;
            int x0 = (int) Math.floor((mapX - REACH) / cell), x1 = (int) Math.floor((mapX + REACH) / cell);
            int z0 = (int) Math.floor((mapZ - REACH) / cell), z1 = (int) Math.floor((mapZ + REACH) / cell);
            for (int cz = z0; cz <= z1; cz++) for (int cx = x0; cx <= x1; cx++) {
                for (long n = slot - 5; n <= slot; n++) {
                    Flash flash = flash(deck, cx, cz, n);
                    if (flash != null && clock >= flash.from() && clock <= flash.until()) found.add(flash);
                }
            }
        }
        if (forced != null) {
            if (held || clock <= forced.until()) found.add(forced);
            else forced = null;
        }
        for (Flash flash : found) {
            if (clock >= flash.start && HEARD_IDS.add(flash.id)) {
                begun++;
                thunder(flash, eye, drift);
            }
        }
        if (HEARD_IDS.size() > 2048) HEARD_IDS.clear();
        active = found;
        return found;
    }

    private static Flash flash(int deck, int cx, int cz, long slot) {
        int h = hash(Math.floorMod(cx, 12), Math.floorMod(cz, 12), (int) (slot & 0xffffff) * 3 + deck, 811);
        if ((h & 0xffff) / 65536.0 >= CHANCE) return null;
        long id = ((long) deck << 60) ^ ((long) Math.floorMod(cx, 12) << 52) ^ ((long) Math.floorMod(cz, 12) << 44) ^ (slot & 0xfffffffffffL);
        Flash known = FLASHES.get(id);
        if (known != null) return known;
        Random random = new Random(h * 0x9E3779B97F4A7C15L + slot);
        double cell = StormNoise.CELL;
        double mapX = 0, mapZ = 0, tower = 0;
        for (int tries = 0; tries < 10 && tower < 0.3; tries++) {
            mapX = (cx + random.nextDouble()) * cell;
            mapZ = (cz + random.nextDouble()) * cell;
            tower = StormNoise.tower(mapX, mapZ);
        }
        if (tower < 0.3) return null;
        Flash flash = make(id, deck, mapX, mapZ, (slot + random.nextDouble()) * SLOT, random, -1);
        remember(flash);
        return flash;
    }

    private static void remember(Flash flash) {
        FLASHES.put(flash.id, flash);
        if (FLASHES.size() > 96) {
            var oldest = FLASHES.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
    }

    private static Flash make(long id, int deck, double mapX, double mapZ, double from, Random random, int kind) {
        double high = towerAt(deck, mapX, mapZ), storm = StormNoise.storm(mapX, mapZ);
        double draw = random.nextDouble();
        if (kind < 0) kind = draw < 0.5 ? IN_CLOUD : draw < 0.72 ? TO_CLOUD : draw < 0.86 ? TO_AIR : DOWN;
        double base = BASE_CEIL - MEAN_LUMPS - DROOP * storm;
        double y = kind == DOWN ? base + 4 : TOP_FLOOR - 30 + (high + MEAN_HEAPS - 30) * Math.pow(random.nextDouble(), 0.7);
        Vec3 toEnd = null;
        if (kind == TO_CLOUD) {
            for (int tries = 0; tries < 12 && toEnd == null; tries++) {
                double angle = random.nextDouble() * 2 * Math.PI, far = 320 + 700 * random.nextDouble();
                double x2 = mapX + far * Math.cos(angle), z2 = mapZ + far * Math.sin(angle);
                if (StormNoise.tower(x2, z2) < 0.3) continue;
                double y2 = TOP_FLOOR + MEAN_HEAPS + towerAt(deck, x2, z2) * (0.35 + 0.5 * random.nextDouble());
                toEnd = new Vec3(x2 - mapX, y2 - y, z2 - mapZ);
            }
            if (toEnd == null) kind = TO_AIR;
        }
        if (kind == TO_AIR) {
            double angle = random.nextDouble() * 2 * Math.PI, rise = Math.toRadians(-20 + 50 * random.nextDouble()), far = 280 + 320 * random.nextDouble();
            toEnd = new Vec3(far * Math.cos(rise) * Math.cos(angle), far * Math.sin(rise), far * Math.cos(rise) * Math.sin(angle));
        } else if (kind == DOWN) {
            double angle = random.nextDouble() * 2 * Math.PI, aside = 150 * random.nextDouble(), down = 230 + 300 * random.nextDouble();
            toEnd = new Vec3(aside * Math.cos(angle), -down, aside * Math.sin(angle));
        }
        float strength = (float) (0.7 + 0.9 * random.nextDouble() * random.nextDouble()) * (kind == IN_CLOUD ? 1 : 1.25f);
        float reach = (float) (90 + 110 * random.nextDouble());
        double strokes = random.nextDouble();
        int count = strokes < 0.25 ? 1 : strokes < 0.5 ? 2 : strokes < 0.72 ? 3 : strokes < 0.88 ? 4 : 5;
        double[] at = new double[count];
        float[] peak = new float[count], decay = new float[count];
        for (int i = 0; i < count; i++) {
            at[i] = i == 0 ? 0 : at[i - 1] + 0.04 + 0.09 * random.nextDouble();
            peak[i] = i == 0 ? 1 : (float) (0.35 + 0.6 * random.nextDouble());
            decay[i] = (float) (0.03 + 0.04 * random.nextDouble());
        }
        if (random.nextDouble() < 0.3) decay[count - 1] = (float) (0.12 + 0.1 * random.nextDouble());
        double leader = 0.05 + 0.09 * random.nextDouble();
        return new Flash(id, deck, kind, mapX, y, mapZ, from + leader, leader, strength, reach, at, peak, decay, toEnd, random.nextLong());
    }

    public static void strike(int deck, Vec3 place, int kind, double gameTime) {
        double drift = drift(gameTime);
        double mapX = place.x + drift + deck * 2731.0, mapZ = place.z + deck * 5461.0;
        Flash made = make(Long.MIN_VALUE + begun, deck, mapX, mapZ, clock, new Random(begun * 7919L + 13), kind);
        forced = new Flash(made.id, deck, made.kind, mapX, place.y + lower(deck), mapZ, made.start, made.leader, Math.max(made.strength, 1.3f), made.reach,
                made.strokeAt, made.strokePeak, made.strokeDecay, made.toEnd, made.seed);
        activeAt = -1;
        glowAt = -1;
    }
    private static float[] glowNow = new float[3];
    private static double glowAt = -1;

    static void fill(int deck, Vec3 eye, double gameTime, float bright, float[] places, float[] lights) {
        Arrays.fill(places, 0);
        Arrays.fill(lights, 0);
        List<Flash> flashes = active(eye, gameTime);
        if (flashes.isEmpty()) return;
        double drift = drift(gameTime);
        boolean shy = Minecraft.getInstance().options.hideLightningFlash().get();
        float[] best = new float[4];
        float setting = flashes();
        for (Flash flash : flashes) {
            float light = flash.light(timeOf(flash)) * (shy ? 0.45f : 1) * bright * setting;
            if (light <= 0.002f) continue;
            Vec3 at = flash.world(drift);
            float reach = flash.reach;
            if (flash.toEnd != null) {
                at = at.add(flash.toEnd.scale(0.35));
                reach += 0.3f * (float) flash.toEnd.length();
            }
            double far = at.distanceTo(eye);
            float weight = (float) (light * reach * reach / (far * far + 1.0e4));
            int slot = -1;
            for (int i = 0; i < 4; i++) if (weight > best[i] && (slot < 0 || best[i] < best[slot])) slot = i;
            if (slot < 0) continue;
            best[slot] = weight;
            places[slot * 4] = (float) (at.x - eye.x);
            places[slot * 4 + 1] = (float) (at.y + lower(deck));
            places[slot * 4 + 2] = (float) (at.z - eye.z);
            places[slot * 4 + 3] = reach;
            lights[slot * 4] = 1.5f * light;
            lights[slot * 4 + 1] = 1.65f * light;
            lights[slot * 4 + 2] = 2.0f * light;
        }
    }

    static float[] glow(Vec3 eye, double gameTime) {
        if (glowAt == clock) return glowNow;
        glowAt = clock;
        float[] glow = new float[3];
        glowNow = glow;
        if (Minecraft.getInstance().options.hideLightningFlash().get()) return glow;
        double drift = drift(gameTime);
        float sum = 0;
        for (Flash flash : active(eye, gameTime)) {
            float light = flash.light(timeOf(flash));
            if (light <= 0.002f) continue;
            double far = flash.world(drift).distanceTo(eye), wide = flash.reach * 3.5;
            sum += (float) (light * wide * wide / (far * far + wide * wide));
        }
        sum = Math.min(sum * 0.42f, 0.7f) * flashes();
        glow[0] = 0.72f * sum; glow[1] = 0.8f * sum; glow[2] = sum;
        return glow;
    }

    public static float flashes() {
        return CosmosClientConfig.get(CosmosClientConfig.LIGHTNING_FLASHES).floatValue();
    }

    private static void thunder(Flash flash, Vec3 eye, double drift) {
        Vec3 at = flash.world(drift);
        double far = at.distanceTo(eye);
        if (far > HEARD || THUNDER.size() > 24) return;
        double chance = (ALWAYS_HEARD / far) * (ALWAYS_HEARD / far);
        if (flash != forced && far > ALWAYS_HEARD && (flash.seed >>> 11 & 0xFFFF) / 65536.0 > chance) return;
        Vec3 way = far < 1 ? new Vec3(0, 1, 0) : at.subtract(eye).scale(1 / far);
        THUNDER.add(new double[] {clock + far / (GiantLook.saturn() ? Atmosphere.SATURN : Atmosphere.JUPITER).sound(), far, flash.strength, way.x, way.y, way.z, flash.seed});
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (THUNDER.isEmpty()) return;
        if (game.level == null || game.player == null || !GiantWorld.is(game.level.dimension())) { THUNDER.clear(); return; }
        for (var each = THUNDER.iterator(); each.hasNext();) {
            double[] clap = each.next();
            if (clap[0] > clock) continue;
            each.remove();
            double far = clap[1], strength = clap[2];
            float volume = (float) Math.min(1, strength * 420 / (far + 260)), pitch = (float) (0.42 + 0.5 * Math.exp(-far / 900));
            if (far > 1500) volume *= (float) Math.max(0, 1 - (far - 1500) / (HEARD - 1500));
            if (volume < 0.03f) continue;
            RandomSource random = RandomSource.create((long) clap[6]);
            Vec3 from = game.player.getEyePosition().add(clap[3] * 4, clap[4] * 4, clap[5] * 4);
            game.getSoundManager().play(new SimpleSoundInstance(SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, volume, pitch, random, from.x, from.y, from.z));
            if (far < 350) game.getSoundManager().play(new SimpleSoundInstance(SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.WEATHER,
                    (float) (0.9 * (1 - far / 350)), 0.55f + 0.2f * random.nextFloat(), random, from.x, from.y, from.z));
            thunders++;
        }
    }

    private static float[] bolt(Flash flash) {
        if (flash.bolt == null) flash.bolt = BoltShape.pieces(flash.toEnd.x, flash.toEnd.y, flash.toEnd.z, flash.seed);
        return flash.bolt;
    }

    static void drawBolts(Vec3 eye, double gameTime, float pixelAngle, float fade) {
        List<Flash> flashes = active(eye, gameTime);
        if (flashes.isEmpty()) return;
        double drift = drift(gameTime);
        double shell = Minecraft.getInstance().gameRenderer.getDepthFar() * 0.6;
        BufferBuilder[] buffer = new BufferBuilder[1];
        BoltShape.Sink sink = (x, y, z, red, green, blue, alpha) -> {
            if (buffer[0] == null) buffer[0] = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            buffer[0].addVertex(x, y, z).setColor(red, green, blue, alpha);
        };
        BoltShape.Seen seen = (x, y, z) -> through(eye, eye.add(x, y, z), drift);
        for (Flash flash : flashes) {
            if (flash.toEnd == null) continue;
            double since = timeOf(flash) - flash.start;
            double reached = since >= 0 ? 2 : 1 + since / flash.leader;
            float channel = (since >= 0 ? flash.strokes(since) : 0.1f) * flash.strength * fade, forks = (since >= 0 ? flash.first(since) : 0.1f) * flash.strength * fade;
            if (reached <= 0 || Math.max(channel, forks) < 0.004f) continue;
            Vec3 start = flash.world(drift).subtract(eye);
            BoltShape.draw(bolt(flash), start.x, start.y, start.z, reached, channel, forks, pixelAngle, shell, seen, sink);
        }
        if (buffer[0] == null) return;
        var mesh = buffer[0].build();
        if (mesh == null) return;
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(mesh);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        boltsDrawn++;
    }

    private static float through(Vec3 eye, Vec3 place, double drift) {
        Vec3 way = place.subtract(eye);
        double far = way.length();
        int steps = (int) Math.clamp(far / 45, 6, 30);
        double cloud = 0;
        for (int deck = 0; deck < 3; deck++) {
            double low = JupiterWorld.DECK_BASES[deck] - DROOP - MEAN_LUMPS - 20, high = JupiterWorld.DECK_BASES[deck] + (TOP_FLOOR - SHADER_BASE) + MEAN_HEAPS + TOWERS[deck] + 60;
            if (Math.max(eye.y, place.y) < low || Math.min(eye.y, place.y) > high) continue;
            double down = lower(deck);
            for (int i = 0; i < steps; i++) {
                double share = (i + 0.5) / steps;
                double x = eye.x + way.x * share + drift + deck * 2731.0, z = eye.z + way.z * share + deck * 5461.0, y = eye.y + way.y * share + down;
                double top = TOP_FLOOR + MEAN_HEAPS + towerAt(deck, x, z), base = BASE_CEIL - MEAN_LUMPS - DROOP * StormNoise.storm(x, z);
                double inside = Math.min(top - y, y - base);
                if (inside > 0) cloud += Math.min(inside / 30, 1) * far / steps;
            }
        }
        return (float) Math.exp(-cloud * 0.03);
    }

    private static int hash(int x, int y, int z, int seed) {
        int h = x * 0x27d4eb2d ^ y * 0x165667b1 ^ z * 0x9e3779b1 ^ seed * 0x85ebca6b;
        h ^= h >>> 15; h *= 0x2c1b3c6d; h ^= h >>> 12; h *= 0x297a2d39; h ^= h >>> 15;
        return h;
    }

    private JupiterLightning() {}
}
