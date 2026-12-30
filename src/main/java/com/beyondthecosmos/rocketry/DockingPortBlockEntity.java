package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.fuel.FuelSupply;
import com.beyondthecosmos.rocketry.sable.SableDocking;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/** A docking port's state beyond its block's. */
public class DockingPortBlockEntity extends BlockEntity {
    @Nullable private UUID id, partner, partedFrom;
    private boolean powered;
    public int resting;
    public int lost;

    public DockingPortBlockEntity(BlockPos pos, BlockState state) { super(RocketryContent.DOCKING_PORT_ENTITY.get(), pos, state); }

    public static DockingPortBlockEntity create(BlockPos pos, BlockState state) {
        return ModList.get().isLoaded("sable") ? SableDocking.port(pos, state) : new DockingPortBlockEntity(pos, state);
    }

    public Direction facing() { return getBlockState().hasProperty(DockingPortBlock.FACING) ? getBlockState().getValue(DockingPortBlock.FACING) : Direction.UP; }
    public UUID id() {
        if (id == null) {
            id = UUID.randomUUID();
            setChanged();
        }
        return id;
    }
    @Nullable public UUID partner() { return partner; }
    public boolean docked() { return partner != null; }
    @Nullable public UUID partedFrom() { return partedFrom; }
    public boolean powered() { return powered; }
    void setPowered(boolean powered) {
        if (powered == this.powered) return;
        this.powered = powered;
        setChanged();
    }

    public void setPartner(@Nullable UUID partner) {
        if (partner == null && this.partner != null) partedFrom = this.partner;
        this.partner = partner;
        lost = 0;
        setChanged();
        if (level != null && !level.isClientSide && Coupling.sable()) SableDocking.regroup(level);
        if (level != null && !level.isClientSide) FuelSupply.shake();
        if (level != null && !level.isClientSide && getBlockState().hasProperty(DockingPortBlock.DOCKED) && getBlockState().getValue(DockingPortBlock.DOCKED) != (partner != null))
            level.setBlock(worldPosition, getBlockState().setValue(DockingPortBlock.DOCKED, partner != null), Block.UPDATE_ALL);
    }
    public void apart() {
        if (partedFrom == null) return;
        partedFrom = null;
        setChanged();
    }
    void copied() {
        id = UUID.randomUUID();
        partner = null;
        partedFrom = null;
        setChanged();
        if (level != null && !level.isClientSide && getBlockState().hasProperty(DockingPortBlock.DOCKED) && getBlockState().getValue(DockingPortBlock.DOCKED))
            level.setBlock(worldPosition, getBlockState().setValue(DockingPortBlock.DOCKED, false), Block.UPDATE_ALL);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, DockingPortBlockEntity port) {
        if (port.resting > 0) port.resting--;
        if (Coupling.sable()) SableDocking.tick(port);
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) Coupling.add(this);
    }
    @Override public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level != null && !level.isClientSide) Coupling.remove(this);
    }
    @Override public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide) Coupling.remove(this);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putUUID("id", id());
        if (partner != null) tag.putUUID("partner", partner);
        if (partedFrom != null) tag.putUUID("parted_from", partedFrom);
        tag.putBoolean("powered", powered);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        id = tag.hasUUID("id") ? tag.getUUID("id") : null;
        partner = tag.hasUUID("partner") ? tag.getUUID("partner") : null;
        partedFrom = tag.hasUUID("parted_from") ? tag.getUUID("parted_from") : null;
        powered = tag.getBoolean("powered");
    }
}
