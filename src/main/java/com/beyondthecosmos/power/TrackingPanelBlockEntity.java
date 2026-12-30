package com.beyondthecosmos.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

public class TrackingPanelBlockEntity extends PanelBlockEntity {
    public static final double RATING = 30;
    private float yaw, pitch;

    public TrackingPanelBlockEntity(BlockPos pos, BlockState state) { super(PowerContent.TRACKING_PANEL_ENTITY.get(), pos, state); }

    @Override public double rating() { return RATING; }
    @Override protected double angleShare(Vec3 toSun, Vec3 facing) {
        double up = toSun.dot(facing);
        return up >= 0 ? 1 : Math.sqrt(Math.max(0, 1 - up * up));
    }
    @Override protected Vec3 cells() { return Vec3.atCenterOf(worldPosition).add(facing().scale(12.5 / 16 - 0.5)); }

    @Override protected void seen(Vec3 toSun, boolean lit) {
        float newYaw = 0, newPitch = 0;
        if (lit) {
            Vec3 own = toModel(mount(), toSun);
            newYaw = (float) Math.atan2(-own.x, own.z);
            newPitch = (float) Math.min(Math.acos(Math.clamp(own.y, -1, 1)), Math.PI / 2);
        }
        if (Math.abs(wrap(newYaw - yaw)) * Math.sin(Math.max(pitch, newPitch)) > 0.026 || Math.abs(newPitch - pitch) > 0.026) {
            yaw = newYaw;
            pitch = newPitch;
            setChanged();
            if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }
    private Direction mount() {
        return getBlockState().hasProperty(BlockStateProperties.FACING) ? getBlockState().getValue(BlockStateProperties.FACING) : Direction.UP;
    }
    private static double wrap(double angle) { return Math.IEEEremainder(angle, 2 * Math.PI); }

    public static Vec3 toModel(Direction facing, Vec3 v) {
        int[] turn = turn(facing);
        double b = Math.toRadians(turn[1]), a = Math.toRadians(turn[0]);
        double x = v.x * Math.cos(b) + v.z * Math.sin(b), z = -v.x * Math.sin(b) + v.z * Math.cos(b), y = v.y;
        return new Vec3(x, y * Math.cos(a) - z * Math.sin(a), y * Math.sin(a) + z * Math.cos(a));
    }
    public static int[] turn(Direction facing) {
        return switch (facing) {
            case DOWN -> new int[] {180, 0};
            case NORTH -> new int[] {90, 0};
            case SOUTH -> new int[] {90, 180};
            case WEST -> new int[] {90, 270};
            case EAST -> new int[] {90, 90};
            default -> new int[] {0, 0};
        };
    }

    public float yaw() { return yaw; }
    public float pitch() { return pitch; }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putFloat("Yaw", yaw);
        tag.putFloat("Pitch", pitch);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        yaw = tag.getFloat("Yaw");
        pitch = tag.getFloat("Pitch");
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
