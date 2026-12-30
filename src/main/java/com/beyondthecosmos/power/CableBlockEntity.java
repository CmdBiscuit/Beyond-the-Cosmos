package com.beyondthecosmos.power;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** A cable's or a sealed cable's place in its grid. */
public class CableBlockEntity extends PowerNode {
    public CableBlockEntity(BlockPos pos, BlockState state) { super(PowerContent.CABLE_ENTITY.get(), pos, state); }
}
