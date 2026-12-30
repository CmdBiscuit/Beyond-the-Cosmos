package com.beyondthecosmos.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;

/** A block that is part of a grid: cables join it, and it joins whatever it touches. */
public interface PowerBlock {
    static boolean joins(LevelAccessor level, BlockPos at, Direction side) {
        BlockPos next = at.relative(side);
        BlockState state = level.getBlockState(next);
        if (state.getBlock() instanceof PowerBlock) return true;
        if (state.isAir() || !(level instanceof Level world)) return false;
        return world.getCapability(Capabilities.EnergyStorage.BLOCK, next, state, null, side.getOpposite()) != null;
    }

    static VoxelShape turned(Direction facing, double x0, double y0, double z0, double x1, double y1, double z1) {
        int[] turn = TrackingPanelBlockEntity.turn(facing);
        double[][] corners = {{x0, y0, z0}, {x1, y1, z1}};
        double minX = 16, minY = 16, minZ = 16, maxX = 0, maxY = 0, maxZ = 0;
        for (double[] cx : corners) for (double[] cy : corners) for (double[] cz : corners) {
            double[] p = model(turn, cx[0] - 8, cy[1] - 8, cz[2] - 8);
            minX = Math.min(minX, p[0] + 8); minY = Math.min(minY, p[1] + 8); minZ = Math.min(minZ, p[2] + 8);
            maxX = Math.max(maxX, p[0] + 8); maxY = Math.max(maxY, p[1] + 8); maxZ = Math.max(maxZ, p[2] + 8);
        }
        return Shapes.box(minX / 16, minY / 16, minZ / 16, maxX / 16, maxY / 16, maxZ / 16);
    }
    private static double[] model(int[] turn, double x, double y, double z) {
        double a = Math.toRadians(-turn[0]), b = Math.toRadians(-turn[1]);
        double y1 = y * Math.cos(a) - z * Math.sin(a), z1 = y * Math.sin(a) + z * Math.cos(a);
        double x2 = x * Math.cos(b) + z1 * Math.sin(b), z2 = -x * Math.sin(b) + z1 * Math.cos(b);
        return new double[] {Math.rint(x2 * 1000) / 1000, Math.rint(y1 * 1000) / 1000, Math.rint(z2 * 1000) / 1000};
    }
}
