package com.beyondthecosmos.suit;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rooms.Rooms;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.SpaceEnvironment;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingDrownEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

/** Air. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class Oxygen {
    private static final ResourceKey<DamageType> NO_AIR = ResourceKey.create(Registries.DAMAGE_TYPE, CelestialBodies.id("no_air"));
    private static final boolean TEST_GAME = Boolean.getBoolean("beyondthecosmos.smoke") || Boolean.getBoolean("beyondthecosmos.serverSmoke")
            || System.getProperty("neoforge.enabledGameTestNamespaces") != null;
    @Nullable public static volatile Boolean forced;

    public static boolean enabled() {
        Boolean test = forced;
        return test != null ? test : !TEST_GAME && CosmosConfig.OXYGEN.get();
    }
    private static boolean needsNone(Player player) { return !enabled() || player.isCreative() || player.isSpectator(); }
    public static boolean supplied(Player player) { return Suit.sealed(player) && Suit.oxygen(Suit.torso(player)) > 0; }
    public static boolean breathableAt(Player player) {
        return Suit.breathable(player.level().dimension()) || Rooms.air(player);
    }
    public static boolean airless(Player player) {
        return !needsNone(player) && !breathableAt(player) && !supplied(player);
    }
    public static boolean onTank(Player player) {
        if (needsNone(player) || !supplied(player)) return false;
        return !breathableAt(player) || !player.getEyeInFluidType().isAir();
    }

    @SubscribeEvent static void breathe(LivingBreatheEvent event) {
        if (!(event.getEntity() instanceof Player player) || needsNone(player)) return;
        if (onTank(player)) {
            event.setCanBreathe(true);
            event.setRefillAirAmount(4);
        } else if (!breathableAt(player)) {
            event.setCanBreathe(false);
            event.setConsumeAirAmount(player.getAirSupply() > 0 ? breathUsed(player.tickCount) : 1);
        }
    }
    static int breathUsed(int tick) {
        double rate = 15.0 / CosmosConfig.get(CosmosConfig.BREATH_SECONDS);
        return (int) (Math.floor((tick + 1) * rate) - Math.floor(tick * rate));
    }
    @SubscribeEvent static void drown(LivingDrownEvent event) {
        if (!(event.getEntity() instanceof Player player) || !airless(player)) return;
        event.setCanceled(true);
        if (player.getAirSupply() > -20) return;
        player.setAirSupply(0);
        float hurt = (float) (2 * CosmosConfig.get(CosmosConfig.NO_AIR_DAMAGE));
        if (!player.level().isClientSide && hurt > 0) {
            var type = player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(NO_AIR);
            player.hurt(new DamageSource(type), hurt);
        }
    }

    @SubscribeEvent static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        softLanding(player);
        if (player.tickCount % 20 == 0) second(player);
    }
    public static void second(ServerPlayer player) {
        ItemStack torso = Suit.torso(player);
        boolean fresh = Suit.breathable(player.level().dimension()) && player.getEyeInFluidType().isAir();
        if (fresh) {
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) fill(player.getInventory().getItem(slot));
            return;
        }
        var room = player.getEyeInFluidType().isAir() ? Rooms.breathed(player) : null;
        if (room != null) {
            if (!needsNone(player)) Rooms.breathe(player.serverLevel(), room, 20);
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                ItemStack stack = player.getInventory().getItem(slot);
                if (!stack.is(SuitContent.TORSO.get()) && !stack.is(SuitContent.OXYGEN_TANK.get())) continue;
                int held = Suit.oxygen(stack), full = Suit.oxygenFull(stack), want = Math.min(full - held, 20 * full / Suit.fillTicks());
                int got = want > 0 ? Rooms.draw(player.serverLevel(), room, want) : 0;
                if (got > 0) Suit.oxygen(stack, held + got);
            }
            if (!torso.isEmpty() && Suit.propellant(torso) <= 0) draw(player, torso, false);
            return;
        }
        if (torso.isEmpty()) return;
        if (onTank(player)) Suit.oxygen(torso, Suit.oxygen(torso) - 20);
        if (Suit.sealed(player) && Suit.oxygen(torso) < 20) draw(player, torso, true);
        if (Suit.propellant(torso) <= 0) draw(player, torso, false);
    }
    private static void fill(ItemStack stack) {
        boolean torso = stack.is(SuitContent.TORSO.get());
        if (torso || stack.is(SuitContent.OXYGEN_TANK.get())) {
            int held = Suit.oxygen(stack);
            if (held < Suit.oxygenFull(stack)) Suit.oxygen(stack, held + Math.max(1, 20 * Suit.oxygenFull(stack) / Suit.fillTicks()));
        }
        if (torso || stack.is(SuitContent.PROPELLANT_TANK.get())) {
            int held = Suit.propellant(stack);
            if (held < Suit.propellantFull(stack)) Suit.propellant(stack, held + Math.max(1, 20 * Suit.propellantFull(stack) / Suit.fillTicks()));
        }
    }
    private static void draw(ServerPlayer player, ItemStack torso, boolean oxygen) {
        var item = oxygen ? SuitContent.OXYGEN_TANK.get() : SuitContent.PROPELLANT_TANK.get();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack tank = player.getInventory().getItem(slot);
            if (!tank.is(item) || item.held(tank) <= 0) continue;
            int room = oxygen ? Suit.oxygenFull(torso) - Suit.oxygen(torso) : Suit.propellantFull(torso) - Suit.propellant(torso), moved = Math.min(room, item.held(tank));
            if (oxygen) { Suit.oxygen(torso, Suit.oxygen(torso) + moved); Suit.oxygen(tank, item.held(tank) - moved); }
            else { Suit.propellant(torso, Suit.propellant(torso) + moved); Suit.propellant(tank, item.held(tank) - moved); }
            return;
        }
    }

    private static final Map<UUID, Boolean> PACK_ON = new HashMap<>();
    private static final Map<UUID, Vec3> LAST_PLACE = new HashMap<>();
    static void packTold(ServerPlayer player, boolean on) { PACK_ON.put(player.getUUID(), on); }
    public static boolean packOn(Player player) { return Suit.pack(player) && PACK_ON.getOrDefault(player.getUUID(), true); }

    public static void used(ServerPlayer player, int ticks) {
        ItemStack torso = Suit.torso(player);
        if (torso.isEmpty() || player.isCreative() || !CosmosConfig.SUIT_PROPELLANT.get()) return;
        Suit.propellant(torso, Suit.propellant(torso) - Math.clamp(ticks, 0, 400));
    }

    public static void softLanding(ServerPlayer player) {
        Vec3 now = player.position(), before = LAST_PLACE.put(player.getUUID(), now);
        if (before == null || player.fallDistance <= 0 || !packOn(player) || player.level().dimension().equals(CelestialBodies.SPACE)) return;
        double down = Math.max(0, before.y - now.y), pull = 0.08 * SpaceEnvironment.gravityFactor(player.level().dimension());
        if (pull <= 0 || down > 10) return;
        player.fallDistance = (float) Math.min(player.fallDistance, down * down / (2 * pull));
    }

    @SubscribeEvent static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        PACK_ON.remove(event.getEntity().getUUID());
        LAST_PLACE.remove(event.getEntity().getUUID());
    }

    private Oxygen() {}
}
