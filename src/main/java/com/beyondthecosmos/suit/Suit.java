package com.beyondthecosmos.suit;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The space suit's numbers and what is asked of it everywhere. */
public final class Suit {
    public static final int OXYGEN_FULL = 36_000;
    public static final int OXYGEN_LOW = 3_600;
    public static final int PROPELLANT_FULL = 2_400;
    public static final double THRUST_G = 0.2;
    public static final double SPACE_THRUST = THRUST_G * 11 / 400;
    public static final double WORLD_THRUST = THRUST_G * 0.08;
    public static final int FILL_TICKS = 1_200;

    public static int oxygenTank() { return (int) Math.round(CosmosConfig.get(CosmosConfig.OXYGEN_TANK_MINUTES) * 1_200); }
    public static int propellantTank() { return (int) Math.round(CosmosConfig.get(CosmosConfig.PROPELLANT_MINUTES) * 1_200); }
    public static double thrustG() { return CosmosConfig.get(CosmosConfig.PACK_PUSH); }
    public static double spaceThrust() { return thrustG() * 11 / 400; }
    public static double worldThrust() { return thrustG() * 0.08; }
    public static int fillTicks() { return Math.max(1, CosmosConfig.get(CosmosConfig.REFILL_SECONDS) * 20); }

    public static ItemStack torso(LivingEntity wearer) {
        ItemStack stack = wearer.getItemBySlot(EquipmentSlot.CHEST);
        return stack.is(SuitContent.TORSO.get()) ? stack : ItemStack.EMPTY;
    }
    public static boolean pack(LivingEntity wearer) { return !torso(wearer).isEmpty(); }
    public static boolean sealed(LivingEntity wearer) {
        ItemStack feet = wearer.getItemBySlot(EquipmentSlot.FEET);
        return wearer.getItemBySlot(EquipmentSlot.HEAD).is(SuitContent.HELMET.get()) && pack(wearer)
                && wearer.getItemBySlot(EquipmentSlot.LEGS).is(SuitContent.LEGS.get())
                && (feet.is(SuitContent.BOOTS.get()) || feet.is(SuitContent.MAGNETIC_BOOTS.get()));
    }
    public static boolean magnetic(LivingEntity wearer) { return wearer.getItemBySlot(EquipmentSlot.FEET).is(SuitContent.MAGNETIC_BOOTS.get()); }
    public static boolean lined(ItemStack torso) { return torso.getOrDefault(SuitContent.HEAT_LINER.get(), false); }
    public static boolean fusion(ItemStack torso) { return torso.getOrDefault(SuitContent.FUSION_PACK.get(), false); }
    public static final int FUSION_TIMES = 3;
    public static final float HEAT_LINER_LETS_THROUGH = 0.25f;

    public static int oxygen(ItemStack stack) { return Math.min(stack.getOrDefault(SuitContent.OXYGEN.get(), 0), oxygenFull(stack)); }
    public static int propellant(ItemStack stack) { return Math.min(stack.getOrDefault(SuitContent.PROPELLANT.get(), 0), propellantFull(stack)); }
    public static void oxygen(ItemStack stack, int ticks) { stack.set(SuitContent.OXYGEN.get(), Math.clamp(ticks, 0, oxygenFull(stack))); }
    public static void propellant(ItemStack stack, int ticks) { stack.set(SuitContent.PROPELLANT.get(), Math.clamp(ticks, 0, propellantFull(stack))); }

    public static final int TITANIUM_OXYGEN = 2 * OXYGEN_FULL, TITANIUM_PROPELLANT = 2 * PROPELLANT_FULL,
            CRYOGENIC_OXYGEN = 4 * OXYGEN_FULL, CRYOGENIC_PROPELLANT = 4 * PROPELLANT_FULL;
    public static int tanks(ItemStack stack) { return stack.getOrDefault(SuitContent.TANKS.get(), 0); }
    public static int oxygenFull(ItemStack stack) {
        int one = oxygenTank();
        if (!stack.is(SuitContent.TORSO.get())) return one;
        return switch (tanks(stack)) { case 1 -> 2 * one; case 2 -> 4 * one; default -> one; };
    }
    public static int propellantFull(ItemStack stack) {
        int one = propellantTank();
        if (!stack.is(SuitContent.TORSO.get())) return one;
        int full = switch (tanks(stack)) { case 1 -> 2 * one; case 2 -> 4 * one; default -> one; };
        return fusion(stack) ? full * FUSION_TIMES : full;
    }

    public static boolean breathable(ResourceKey<Level> dimension) {
        return !dimension.location().getNamespace().equals(BeyondTheCosmos.MOD_ID) || dimension.equals(CelestialBodies.THELEME_DIMENSION);
    }

    public static String clock(int ticks) {
        int seconds = ticks / 20;
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    private Suit() {}
}
