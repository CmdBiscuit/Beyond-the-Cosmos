package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.rocketry.LaunchSmoke.Puff;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** One puff of a rocket's smoke. */
final class LaunchSmokeParticle extends TextureSheetParticle {
    static final ParticleRenderType SMOKE = new ParticleRenderType() {
        @Override public BufferBuilder begin(Tesselator tesselator, TextureManager textures) {
            RenderSystem.depthMask(false);
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            return tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }
        @Override public String toString() { return BeyondTheCosmos.MOD_ID + ":launch_smoke"; }
    };

    static int alive;

    private final Puff kind;
    private final float from, to, growTicks;
    private final float red, green, blue, most, glowTicks;
    private final float lift;
    private final double startX, startZ;
    private final float spin;

    LaunchSmokeParticle(ClientLevel level, Puff kind, double x, double y, double z, double vx, double vy, double vz, float size, float grown,
                        int life, float red, float green, float blue, float most, float glowTicks, float lift) {
        super(level, x, y, z);
        this.kind = kind;
        setSize(0.4f, 0.4f);
        setPos(x, y, z);
        xo = x;
        yo = y;
        zo = z;
        xd = vx;
        yd = vy;
        zd = vz;
        this.from = size;
        this.to = grown;
        quadSize = size;
        growTicks = switch (kind) {
            case SPARK -> 1;
            case DUST -> 30;
            case TRAIL -> 70;
            default -> 55;
        };
        lifetime = life;
        this.red = red;
        this.green = green;
        this.blue = blue;
        this.most = most;
        this.glowTicks = glowTicks;
        this.lift = lift;
        startX = x;
        startZ = z;
        gravity = 0;
        hasPhysics = true;
        roll = oRoll = random.nextFloat() * Mth.TWO_PI;
        spin = kind == Puff.SPARK ? 0 : (random.nextFloat() - 0.5f) * 0.03f;
        alpha = 0;
        setSprite(kind == Puff.SPARK ? sprite(ResourceLocation.withDefaultNamespace("lava"))
                : sprite(ResourceLocation.fromNamespaceAndPath(BeyondTheCosmos.MOD_ID, "launch_smoke_" + random.nextInt(8))));
        litBy = kind == Puff.SPARK ? LightTexture.FULL_BRIGHT : lightAt();
        alive++;
    }
    Puff kind() { return kind; }

    private int litBy;
    private int lightAt() {
        float half = quadSize * 0.5f;
        double middleY = y + raise(quadSize) * 0.5;
        int sky = 0, block = 0;
        for (int i = 0; i < 6 && sky < 15; i++) {
            double atX = x, atY = middleY, atZ = z;
            switch (i) {
                case 1 -> atX += half;
                case 2 -> atX -= half;
                case 3 -> atZ += half;
                case 4 -> atZ -= half;
                case 5 -> atY += half;
                default -> {}
            }
            BlockPos at = BlockPos.containing(atX, atY, atZ);
            int packed = level.hasChunkAt(at) ? LevelRenderer.getLightColor(level, at) : LightTexture.pack(0, 15);
            sky = Math.max(sky, LightTexture.sky(packed));
            block = Math.max(block, LightTexture.block(packed));
        }
        return LightTexture.pack(block, sky);
    }

    private static TextureAtlasSprite sprite(ResourceLocation name) {
        return ((TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES)).getSprite(name);
    }

    @Override public ParticleRenderType getRenderType() { return SMOKE; }

    @Override public void tick() {
        xo = x;
        yo = y;
        zo = z;
        oRoll = roll;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        if (kind != Puff.SPARK && (age & 1) == 0) litBy = lightAt();
        float drag;
        switch (kind) {
            case BILLOW, STEAM -> {
                yd += lift * (0.3f + 0.7f * glow(0)) + 0.0008f + (random.nextFloat() - 0.5f) * 0.004f;
                xd += (random.nextFloat() - 0.5f) * 0.008f;
                zd += (random.nextFloat() - 0.5f) * 0.008f;
                drag = Mth.lerp(Math.min(1, age / 50f), firstDrag(), 0.975f);
            }
            case TRAIL -> {
                yd += lift + (random.nextFloat() - 0.5f) * 0.002f;
                xd += (random.nextFloat() - 0.5f) * 0.003f;
                zd += (random.nextFloat() - 0.5f) * 0.003f;
                drag = 0.94f;
            }
            case DUST -> {
                yd -= 0.012f;
                drag = onGround ? 0.8f : 0.94f;
            }
            default -> {
                yd -= 0.035f;
                drag = 0.97f;
            }
        }
        move(xd, yd, zd);
        xd *= drag;
        yd *= drag;
        zd *= drag;
        roll += spin;
        quadSize = to + (from - to) * (float) Math.exp(-age / growTicks);
    }
    private float firstDrag() { return Mth.clamp(0.9f + 0.01f * from, 0.9f, 0.945f); }

    @Override public void move(double dx, double dy, double dz) {
        double wantX = dx, wantY = dy, wantZ = dz;
        if (hasPhysics && (dx != 0 || dy != 0 || dz != 0) && dx * dx + dy * dy + dz * dz < 10_000) {
            Vec3 free = Entity.collideBoundingBox(null, new Vec3(dx, dy, dz), getBoundingBox(), level, List.of());
            dx = free.x;
            dy = free.y;
            dz = free.z;
        }
        if (dx != 0 || dy != 0 || dz != 0) {
            setBoundingBox(getBoundingBox().move(dx, dy, dz));
            setLocationFromBoundingbox();
        }
        onGround = wantY != dy && wantY < 0;
        if (wantX != dx) xd = 0;
        if (wantZ != dz) zd = 0;
        if (wantY != dy) {
            yd = 0;
            if (wantY > 0 && (kind == Puff.BILLOW || kind == Puff.STEAM)) {
                double ox = x - startX, oz = z - startZ, length = Math.sqrt(ox * ox + oz * oz);
                if (length < 0.5) {
                    double angle = random.nextDouble() * Math.PI * 2;
                    ox = Math.cos(angle);
                    oz = Math.sin(angle);
                    length = 1;
                }
                xd += ox / length * 0.03;
                zd += oz / length * 0.03;
            }
        }
    }

    private float glow(float partialTick) { return glowTicks <= 0 ? 0 : (float) Math.exp(-(age + partialTick) / glowTicks); }
    private float raise(float size) {
        return switch (kind) {
            case BILLOW, STEAM -> 0.45f * size;
            case DUST -> 0.3f * size;
            default -> 0;
        };
    }
    private float fade(float t) {
        float tail = switch (kind) {
            case BILLOW, STEAM -> 0.4f;
            case SPARK -> 0.3f;
            default -> 0.5f;
        };
        float out = Mth.clamp((1 - t) / tail, 0, 1);
        return out * out * (3 - 2 * out);
    }

    @Override public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        float age = this.age + partialTick, size = getQuadSize(partialTick);
        float shown = most * Math.min(1, age / (kind == Puff.SPARK ? 1 : 4)) * fade(age / lifetime);
        Vec3 eye = camera.getPosition();
        float dx = (float) (Mth.lerp(partialTick, xo, x) - eye.x), dy = (float) (Mth.lerp(partialTick, yo, y) + raise(size) - eye.y),
                dz = (float) (Mth.lerp(partialTick, zo, z) - eye.z);
        if (kind != Puff.SPARK) shown *= Mth.clamp((Mth.sqrt(dx * dx + dy * dy + dz * dz) - 0.4f * size) / (1.2f * size), 0, 1);
        if (shown < 0.02f) return;
        float heat = glow(partialTick), hot = heat * heat;
        rCol = Mth.lerp(hot, red, 1.0f);
        gCol = Mth.lerp(hot, green, 0.6f);
        bCol = Mth.lerp(hot, blue, 0.3f);
        alpha = shown;
        Quaternionf turn = new Quaternionf();
        getFacingCameraMode().setRotation(turn, camera, partialTick);
        if (roll != 0) turn.rotateZ(Mth.lerp(partialTick, oRoll, roll));
        renderRotatedQuad(buffer, turn, dx, dy, dz, partialTick);
    }

    @Override protected int getLightColor(float partialTick) {
        if (kind == Puff.SPARK) return LightTexture.FULL_BRIGHT;
        int lamp = Math.round(15 * Math.min(1, glow(partialTick) * 1.4f));
        return LightTexture.pack(Math.max(LightTexture.block(litBy), lamp), LightTexture.sky(litBy));
    }

    @Override public AABB getRenderBoundingBox(float partialTicks) {
        float size = getQuadSize(partialTicks);
        return new AABB(x - size, y - size, z - size, x + size, y + raise(size) + size, z + size);
    }

    @Override public void remove() {
        if (!removed) alive = Math.max(0, alive - 1);
        super.remove();
    }

    static float between(RandomSource random, float least, float most) { return least + (most - least) * random.nextFloat(); }
}
