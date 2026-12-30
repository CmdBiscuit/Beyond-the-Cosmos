package com.beyondthecosmos.power;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class SolarPanelBlockEntity extends PanelBlockEntity {
    public static final double RATING = 20;

    public SolarPanelBlockEntity(BlockPos pos, BlockState state) { super(PowerContent.SOLAR_PANEL_ENTITY.get(), pos, state); }

    @Override public double rating() { return RATING; }
    @Override protected double angleShare(Vec3 toSun, Vec3 facing) { return Math.max(0, toSun.dot(facing)); }
    @Override protected Vec3 cells() { return Vec3.atCenterOf(worldPosition).add(facing().scale(3.0 / 16 - 0.5 + 0.01)); }
}
