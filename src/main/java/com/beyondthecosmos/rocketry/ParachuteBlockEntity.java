package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.rocketry.ParachuteBlock.Kind;
import com.beyondthecosmos.rocketry.ParachuteBlock.Stage;
import com.beyondthecosmos.rocketry.sable.SableRocketry;
import com.beyondthecosmos.space.Atmosphere;
import java.util.Locale;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/** A parachute's state beyond its stage. */
public class ParachuteBlockEntity extends BlockEntity {
    private long openedAt = -1;
    private int deployHeight = Parachutes.DEPLOY_HEIGHT;
    private boolean powered;
    private double peakStrain, peakSpeed;

    public final Vector3f shownAxis = new Vector3f(0, 1, 0);
    public boolean axisShown;
    public float limp = 1;
    public long drawnAt;
    @Nullable public Vec3 drawnMouth;
    public float drawnRadius, drawnLines;
    public long seenOpenAt = -1;
    public static BiConsumer<ParachuteBlockEntity, Boolean> detached = (chute, torn) -> {};

    public ParachuteBlockEntity(BlockPos pos, BlockState state) { super(RocketryContent.PARACHUTE_ENTITY.get(), pos, state); }

    public Kind kind() { return getBlockState().getBlock() instanceof ParachuteBlock chute ? chute.kind() : Kind.MAIN; }
    public Stage stage() { return getBlockState().hasProperty(ParachuteBlock.STAGE) ? getBlockState().getValue(ParachuteBlock.STAGE) : Stage.PACKED; }
    public Direction facing() { return getBlockState().hasProperty(ParachuteBlock.FACING) ? getBlockState().getValue(ParachuteBlock.FACING) : Direction.UP; }
    public Vec3 mouth() {
        Direction out = facing();
        double d = kind().mouth;
        return Vec3.atCenterOf(worldPosition).add(out.getStepX() * d, out.getStepY() * d, out.getStepZ() * d);
    }
    public double opening(double time) {
        if (openedAt < 0) return 1;
        return Math.clamp((time - openedAt) / kind().openTicks, 0, 1);
    }
    public long openedAt() { return openedAt; }
    public int deployHeight() { return deployHeight; }
    public int nextDeployHeight() {
        int next = Parachutes.DEPLOY_HEIGHTS[0];
        for (int k = 0; k < Parachutes.DEPLOY_HEIGHTS.length; k++)
            if (Parachutes.DEPLOY_HEIGHTS[k] == deployHeight) next = Parachutes.DEPLOY_HEIGHTS[(k + 1) % Parachutes.DEPLOY_HEIGHTS.length];
        deployHeight = next;
        changed();
        return next;
    }
    public boolean powered() { return powered; }
    void setPowered(boolean powered) {
        if (powered == this.powered) return;
        this.powered = powered;
        setChanged();
    }

    public void press() {
        switch (stage()) {
            case PACKED -> arm();
            case ARMED -> open(true);
            case OPEN -> cut();
            default -> {}
        }
    }
    public void arm() {
        if (stage() != Stage.PACKED || level == null) return;
        setStage(Stage.ARMED);
        level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.5f, 1.3f);
    }
    public void open(boolean forced) {
        if (level == null || stage() != Stage.ARMED && stage() != Stage.PACKED) return;
        openedAt = level.getGameTime();
        peakStrain = peakSpeed = 0;
        setStage(Stage.OPEN);
        changed();
        float big = kind() == Kind.LARGE_MAIN ? 1.3f : kind().main() ? 1 : 0.6f;
        level.playSound(null, worldPosition, SoundEvents.ENDER_DRAGON_FLAP, SoundSource.BLOCKS, 0.9f * big + 0.3f, kind().main() ? 0.75f : 1.15f);
        level.playSound(null, worldPosition, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1, 0.6f);
    }
    public void cut() {
        if (level == null || stage() != Stage.OPEN) return;
        setStage(Stage.CUT);
        level.playSound(null, worldPosition, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1, 0.8f);
    }
    void tear(double speed, Atmosphere.Air air) {
        if (level == null || stage() != Stage.OPEN) return;
        setStage(Stage.TORN);
        level.playSound(null, worldPosition, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1.4f, 0.55f);
        level.playSound(null, worldPosition, SoundEvents.WOOL_BREAK, SoundSource.BLOCKS, 1.4f, 0.5f);
        if (!(level instanceof ServerLevel server)) return;
        var message = Component.translatable("message.beyondthecosmos.chute_torn", Component.translatable("block.beyondthecosmos." + kind().id + "_chute"),
                String.format(Locale.ROOT, "%.0f", speed), String.format(Locale.ROOT, "%.0f", Parachutes.tearSpeed(kind(), air)));
        Vec3 at = mouth();
        for (ServerPlayer player : server.players()) {
            double apart = Parachutes.sable() ? SableRocketry.distanceSquared(server, player.getEyePosition(), at)
                    : player.getEyePosition().distanceToSqr(at);
            if (apart < 96 * 96) player.displayClientMessage(message, true);
        }
    }
    public boolean repackable() {
        Stage stage = stage();
        return stage.spent() || stage == Stage.OPEN && Parachutes.motion(this).velocity().lengthSqr() < 4;
    }
    public void repack() {
        openedAt = -1;
        setStage(Stage.PACKED);
        changed();
    }
    private void setStage(Stage stage) {
        if (level == null) return;
        level.setBlock(worldPosition, getBlockState().setValue(ParachuteBlock.STAGE, stage), Block.UPDATE_ALL);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ParachuteBlockEntity chute) {
        Stage stage = state.getValue(ParachuteBlock.STAGE);
        if (stage != Stage.ARMED && stage != Stage.OPEN) return;
        if (Parachutes.sable() && SableRocketry.leftBehind(chute)) return;
        Kind kind = chute.kind();
        double time = level.getGameTime();
        Parachutes.Motion motion = Parachutes.motion(chute);
        var air = Atmosphere.at(level.dimension(), motion.at(), time);
        if (air == null || air.density() <= 0) return;
        double speed = motion.velocity().subtract(air.wind()).length();
        double strain = Parachutes.strain(kind, air, speed);
        if (stage == Stage.ARMED) {
            boolean low = !kind.main() || Parachutes.heightAboveGround(level, motion.at(), air, time) <= chute.deployHeight;
            if (air.density() >= Parachutes.MIN_DENSITY && strain <= Parachutes.SAFE && low) chute.open(false);
            return;
        }
        if (strain > chute.peakStrain) {
            chute.peakStrain = strain;
            chute.peakSpeed = speed;
        }
        if (chute.peakStrain > 1 && Parachutes.dragShare(chute.opening(time)) >= Parachutes.TEARS_FROM) chute.tear(chute.peakSpeed, air);
    }

    @Override public void setBlockState(BlockState state) {
        Stage before = stage();
        super.setBlockState(state);
        if (level == null || !level.isClientSide || before != Stage.OPEN || !state.hasProperty(ParachuteBlock.STAGE)) return;
        Stage after = state.getValue(ParachuteBlock.STAGE);
        if (after.spent()) detached.accept(this, after == Stage.TORN);
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) Parachutes.add(this);
    }
    @Override public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level != null && !level.isClientSide) Parachutes.remove(this);
    }
    @Override public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide) Parachutes.remove(this);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("openedAt", openedAt);
        tag.putInt("deployHeight", deployHeight);
        tag.putBoolean("powered", powered);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        openedAt = tag.contains("openedAt") ? tag.getLong("openedAt") : -1;
        deployHeight = tag.contains("deployHeight") ? tag.getInt("deployHeight") : Parachutes.DEPLOY_HEIGHT;
        powered = tag.getBoolean("powered");
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
