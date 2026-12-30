package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.client.rocketry.LaunchSmoke;
import com.beyondthecosmos.fuel.EngineFeed;
import com.beyondthecosmos.fuel.Fuel;
import com.beyondthecosmos.fuel.FusionCharge;
import com.beyondthecosmos.rocketry.sable.SableRocketry;
import com.beyondthecosmos.space.CosmosConfig;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/** A thruster's state: which control panel it is paired with. */
public class ThrusterBlockEntity extends BlockEntity implements RocketPart {
    private static final float SPOOL = 0.2f;
    @Nullable private UUID network;
    private float power, sentPower;
    private float shown, shownBefore;
    public float air = -1;
    private final EngineFeed feed = new EngineFeed();
    @Nullable private final FusionCharge fusion;

    public ThrusterBlockEntity(BlockPos pos, BlockState state) {
        super(RocketryContent.THRUSTER_ENTITY.get(), pos, state);
        fusion = state.is(RocketryContent.FUSION_TORCH.get()) ? new FusionCharge(this::setChanged) : null;
    }
    public EngineFeed feed() { return feed; }
    @Nullable public FusionCharge fusion() { return fusion; }

    public static ThrusterBlockEntity create(BlockPos pos, BlockState state) {
        return ModList.get().isLoaded("sable") ? SableRocketry.thruster(pos, state) : new ThrusterBlockEntity(pos, state);
    }

    @Nullable @Override public UUID network() { return network; }
    public float power() { return power; }
    public float shownPower(float partialTick) { return Mth.lerp(partialTick, shownBefore, shown); }
    public double maxThrust() {
        return getBlockState().getBlock() instanceof ThrusterBlock thruster
                ? thruster.maxThrust() * CosmosConfig.get(CosmosConfig.THRUSTER_POWER) : 0;
    }
    public double thrust() { return maxThrust() * power; }
    public Direction exhaust() { return getBlockState().getValue(ThrusterBlock.FACING); }

    @Override public void pair(@Nullable UUID panel) {
        if (level != null && !level.isClientSide) RocketNetworks.remove(this);
        network = panel;
        if (level != null && !level.isClientSide) RocketNetworks.add(this);
        changed();
    }

    public void cut() {
        if (getBlockState().getBlock() instanceof SolidBoosterBlock || power == 0) return;
        power = 0;
        if (level != null && !level.isClientSide && getBlockState().getValue(ThrusterBlock.BURNING))
            level.setBlock(worldPosition, getBlockState().setValue(ThrusterBlock.BURNING, false), Block.UPDATE_CLIENTS);
        changed();
    }

    private boolean lit;
    private int burned;
    public boolean lit() { return lit; }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ThrusterBlockEntity thruster) {
        boolean solid = state.getBlock() instanceof SolidBoosterBlock;
        float target = solid ? thruster.booster(level, pos, state) : RocketNetworks.throttle(thruster, thruster.network);
        if (!solid) target = thruster.feed.asked(thruster, target);
        state = level.getBlockState(pos);
        if (!solid && thruster.power > 0 && RocketNetworks.apart(thruster, thruster.network)) thruster.power = 0;
        else thruster.power = Mth.clamp(thruster.power + Mth.clamp(target - thruster.power, -SPOOL, SPOOL), 0, 1);
        if (!solid) thruster.power = thruster.feed.burn(level, thruster, thruster.power, thruster.power > 0.001f && thruster.endless(level));
        boolean burning = thruster.power > 0.01f;
        if (state.getValue(ThrusterBlock.BURNING) != burning) level.setBlock(pos, state.setValue(ThrusterBlock.BURNING, burning), Block.UPDATE_CLIENTS);
        if (Math.abs(thruster.power - thruster.sentPower) > 0.05f || (thruster.power == 0) != (thruster.sentPower == 0)
                || (thruster.power == 1) != (thruster.sentPower == 1)) thruster.changed();
        if (burning && level.getGameTime() % 10 == Math.floorMod(pos.asLong(), 10))
            level.playSound(null, pos, SoundEvents.BLAZE_BURN, SoundSource.BLOCKS, 0.25f + 0.5f * thruster.power, 0.5f + 0.2f * thruster.power);
    }

    private boolean endless(Level level) {
        if (!Fuel.creativeEndless()) return false;
        var panel = RocketNetworks.panel(level, network);
        return panel != null && Fuel.endless(Coupling.flying(panel));
    }

    private float booster(Level level, BlockPos pos, BlockState state) {
        int fuel = state.getValue(SolidBoosterBlock.FUEL);
        if (!lit && fuel > 0 && RocketNetworks.throttle(this, network) > 0.05f) {
            lit = true;
            burned = 0;
            setChanged();
        }
        if (!lit) return 0;
        if (fuel <= 0) { lit = false; setChanged(); return 0; }
        if (++burned >= SolidBoosterBlock.QUARTER_TICKS) {
            burned = 0;
            fuel--;
            level.setBlock(pos, state.setValue(SolidBoosterBlock.FUEL, fuel), Block.UPDATE_CLIENTS);
            if (fuel == 0) lit = false;
            setChanged();
        }
        return 1;
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, ThrusterBlockEntity thruster) {
        thruster.shownBefore = thruster.shown;
        thruster.shown += (thruster.power - thruster.shown) * (thruster.power > thruster.shown ? 0.45f : 0.3f);
        if (thruster.shown < 0.005f) thruster.shown = 0;
        LaunchSmoke.tick(level, pos, state, thruster);
    }

    private void changed() {
        sentPower = power;
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) RocketNetworks.add(this);
    }
    @Override public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level != null && !level.isClientSide) RocketNetworks.remove(this);
    }
    @Override public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide) RocketNetworks.remove(this);
        if (level != null && level.isClientSide) power = shown = shownBefore = 0;
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (network != null) tag.putUUID("network", network);
        tag.putFloat("power", power);
        if (lit) tag.putBoolean("lit", true);
        if (burned > 0) tag.putInt("burned", burned);
        if (fusion != null) fusion.save(tag);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        network = tag.hasUUID("network") ? tag.getUUID("network") : null;
        power = tag.getFloat("power");
        lit = tag.getBoolean("lit");
        burned = tag.getInt("burned");
        if (fusion != null) fusion.load(tag);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
