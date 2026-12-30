package com.beyondthecosmos.space;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

public record TravelPose(ResourceLocation dimension, Vec3 position, Vec3 velocity, float yaw, float pitch, Vec3 up,
                         @Nullable Vec3 craftPosition, @Nullable Quaternionf craftAttitude, long tick) implements CustomPacketPayload {
    public static final long NO_TICK = Long.MIN_VALUE;
    public TravelPose(ResourceLocation dimension, Vec3 position, Vec3 velocity, float yaw, float pitch, Vec3 up) {
        this(dimension, position, velocity, yaw, pitch, up, null, null, NO_TICK);
    }
    public TravelPose(ResourceLocation dimension, Vec3 position, Vec3 velocity, float yaw, float pitch, Vec3 up, long tick) {
        this(dimension, position, velocity, yaw, pitch, up, null, null, tick);
    }
    public TravelPose(ResourceLocation dimension, Vec3 position, Vec3 velocity, float yaw, float pitch, Vec3 up,
                      @Nullable Vec3 craftPosition, @Nullable Quaternionf craftAttitude) {
        this(dimension, position, velocity, yaw, pitch, up, craftPosition, craftAttitude, NO_TICK);
    }
    public static final Type<TravelPose> TYPE = new Type<>(CelestialBodies.id("travel_pose"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TravelPose> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeResourceLocation(p.dimension); vector(buf,p.position); vector(buf,p.velocity);
        buf.writeFloat(p.yaw); buf.writeFloat(p.pitch); vector(buf,p.up);
        buf.writeLong(p.tick);
        boolean craft = p.craftPosition != null && p.craftAttitude != null;
        buf.writeBoolean(craft);
        if (craft) { vector(buf, p.craftPosition); buf.writeQuaternion(p.craftAttitude); }
    }, buf -> {
        var dimension = buf.readResourceLocation(); Vec3 position = vector(buf), velocity = vector(buf);
        float yaw = buf.readFloat(), pitch = buf.readFloat(); Vec3 up = vector(buf);
        long tick = buf.readLong();
        if (!buf.readBoolean()) return new TravelPose(dimension, position, velocity, yaw, pitch, up, tick);
        return new TravelPose(dimension, position, velocity, yaw, pitch, up, vector(buf), buf.readQuaternion(), tick);
    });
    private static void vector(RegistryFriendlyByteBuf b, Vec3 v) { b.writeDouble(v.x); b.writeDouble(v.y); b.writeDouble(v.z); }
    private static Vec3 vector(RegistryFriendlyByteBuf b) { return new Vec3(b.readDouble(),b.readDouble(),b.readDouble()); }
    @Override public Type<TravelPose> type() { return TYPE; }
}
