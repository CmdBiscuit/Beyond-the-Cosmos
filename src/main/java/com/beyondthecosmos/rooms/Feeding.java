package com.beyondthecosmos.rooms;

import com.beyondthecosmos.BeyondTheCosmos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Oxygen Candles and Frozen Oxygen put into an Oxygen Supply by hand. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class Feeding {
    @SubscribeEvent static void rightClick(PlayerInteractEvent.RightClickBlock event) {
        var stack = event.getItemStack();
        int worth = Rooms.worth(stack);
        if (worth <= 0 || !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof OxygenSupplyBlock)) return;
        var level = event.getLevel();
        var player = event.getEntity();
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (level.isClientSide || !(level.getBlockEntity(event.getPos()) instanceof OxygenSupplyBlockEntity supply)) return;
        boolean candle = worth == Rooms.CANDLE;
        int count = supply.put(stack, player.isShiftKeyDown() ? stack.getCount() : 1);
        if (count == 0) {
            player.displayClientMessage(Component.translatable(supply.oxygen() >= Rooms.STORE_FULL
                    ? "message.beyondthecosmos.oxygen_supply.full" : "message.beyondthecosmos.oxygen_supply.no_room"), true);
            return;
        }
        if (!player.getAbilities().instabuild) stack.shrink(count);
        var pos = event.getPos();
        if (candle) level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.6f, 1.4f);
        else level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.35f, 1.7f);
        if (level instanceof ServerLevel server)
            server.sendParticles(candle ? ParticleTypes.SMOKE : ParticleTypes.SNOWFLAKE, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 6, 0.2, 0.05, 0.2, 0.01);
        player.displayClientMessage(Component.translatable("message.beyondthecosmos.oxygen_supply.added", Rooms.clock(count * worth), Rooms.clock(supply.oxygen())), true);
    }

    private Feeding() {}
}
