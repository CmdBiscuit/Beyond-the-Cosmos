package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.suit.Oxygen;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitContent;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The space suit's rules on the server. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SuitGameTests {
    private static final String BATCH = "suit";

    private static Player someone(ServerLevel level, boolean creative) {
        return new Player(level, BlockPos.ZERO, 0, new GameProfile(UUID.randomUUID(), "suit-test")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return creative; }
        };
    }
    private static ServerLevel world(GameTestHelper helper, ResourceKey<Level> dimension) {
        return helper.getLevel().getServer().getLevel(dimension);
    }
    private static void suitUp(Player player) {
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(SuitContent.HELMET.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(SuitContent.TORSO.get()));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(SuitContent.LEGS.get()));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(SuitContent.BOOTS.get()));
    }
    private static void strip(ServerPlayer player) {
        for (var slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) player.setItemSlot(slot, ItemStack.EMPTY);
        player.getInventory().clearContent();
    }
    private static void needingAir(GameTestHelper helper, Runnable test) {
        Boolean before = Oxygen.forced;
        Oxygen.forced = true;
        try { test.run(); } finally { Oxygen.forced = before; }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void only_earths_air_can_be_breathed(GameTestHelper helper) {
        helper.assertTrue(Suit.breathable(Level.OVERWORLD) && Suit.breathable(Level.NETHER) && Suit.breathable(Level.END),
                "Earth's air, and Minecraft's own other worlds as they were, must be breathable");
        for (var dimension : List.of(CelestialBodies.SPACE, CelestialBodies.MOON_DIMENSION, CelestialBodies.MARS_DIMENSION, CelestialBodies.VENUS_DIMENSION,
                CelestialBodies.MERCURY_DIMENSION, CelestialBodies.JUPITER_DIMENSION, CelestialBodies.SATURN_DIMENSION))
            helper.assertTrue(!Suit.breathable(dimension), "Nobody can breathe in " + dimension.location());
        for (var body : CelestialBodies.ALL) if (body != CelestialBodies.EARTH && body != CelestialBodies.THELEME)
            helper.assertTrue(!Suit.breathable(body.surfaceDimension()), "Nobody can breathe on " + body.id());
        helper.assertTrue(Suit.breathable(CelestialBodies.THELEME_DIMENSION), "Thélème's air must be breathable");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void the_suit_is_air_tight_only_with_all_four_pieces_and_gives_air_while_its_tank_lasts(GameTestHelper helper) {
        needingAir(helper, () -> {
            Player player = someone(world(helper, CelestialBodies.MOON_DIMENSION), false);
            helper.assertTrue(Oxygen.airless(player), "On the Moon without a suit there must be nothing to breathe");
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(SuitContent.TORSO.get()));
            player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(SuitContent.LEGS.get()));
            player.setItemSlot(EquipmentSlot.FEET, new ItemStack(SuitContent.BOOTS.get()));
            helper.assertTrue(Suit.pack(player) && !Suit.sealed(player) && Oxygen.airless(player), "Without its helmet the suit must not be air-tight");
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(SuitContent.HELMET.get()));
            helper.assertTrue(Suit.sealed(player) && Oxygen.supplied(player) && !Oxygen.airless(player) && Oxygen.onTank(player), "With all four pieces on the suit must give air");
            helper.assertTrue(Suit.oxygen(Suit.torso(player)) == Suit.OXYGEN_FULL && Suit.propellant(Suit.torso(player)) == Suit.PROPELLANT_FULL,
                    "A new torso must come with its tanks full: " + Suit.oxygen(Suit.torso(player)) + ", " + Suit.propellant(Suit.torso(player)));
            Suit.oxygen(Suit.torso(player), 0);
            helper.assertTrue(Oxygen.airless(player), "With its tank empty the suit must give no air");
            Player onEarth = someone(helper.getLevel(), false);
            helper.assertTrue(!Oxygen.airless(onEarth) && !Oxygen.onTank(onEarth), "On Earth nobody needs a suit");
            helper.assertTrue(!Oxygen.airless(someone(world(helper, CelestialBodies.MOON_DIMENSION), true)), "A creative player must never need air");
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void without_air_the_breath_runs_down_and_then_hurts_and_in_the_suit_it_comes_back(GameTestHelper helper) {
        needingAir(helper, () -> {
            Player player = someone(world(helper, CelestialBodies.MOON_DIMENSION), false);
            float health = player.getHealth();
            for (int tick = 0; tick < 100; tick++) CommonHooks.onLivingBreathe(player, 1, 4);
            helper.assertTrue(player.getAirSupply() == 200, "Without air the breath must run down a tick a tick: " + player.getAirSupply() + " after 100");
            for (int tick = 0; tick < 219; tick++) CommonHooks.onLivingBreathe(player, 0, 4);
            helper.assertTrue(player.getAirSupply() == -19 && player.getHealth() == health, "Nothing must hurt before the breath is 20 ticks gone, and nothing must stretch it: breath "
                    + player.getAirSupply() + ", health " + player.getHealth());
            CommonHooks.onLivingBreathe(player, 1, 4);
            helper.assertTrue(player.getAirSupply() == 0 && player.getHealth() == health - 2, "Out of breath, a heart must go, and the count start again: breath "
                    + player.getAirSupply() + ", health " + player.getHealth() + " of " + health);
            var hurtBy = player.getLastDamageSource();
            helper.assertTrue(hurtBy != null && hurtBy.getMsgId().equals("beyondthecosmos.no_air"),
                    "It must be the want of air that hurt, not drowning: " + (hurtBy == null ? "nothing" : hurtBy.getMsgId()));
            suitUp(player);
            for (int tick = 0; tick < 80; tick++) CommonHooks.onLivingBreathe(player, 1, 4);
            helper.assertTrue(player.getAirSupply() == player.getMaxAirSupply(), "In the suit the breath must come back: " + player.getAirSupply());
            Player onEarth = someone(helper.getLevel(), false);
            for (int tick = 0; tick < 10; tick++) CommonHooks.onLivingBreathe(onEarth, 1, 4);
            helper.assertTrue(onEarth.getAirSupply() == onEarth.getMaxAirSupply(), "On Earth the breath must stay full: " + onEarth.getAirSupply());
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void the_tank_is_used_a_second_a_second_and_a_spare_is_drawn_on(GameTestHelper helper) {
        needingAir(helper, () -> {
            ServerPlayer player = FakePlayerFactory.get(world(helper, CelestialBodies.MOON_DIMENSION), new GameProfile(UUID.randomUUID(), "suit-tank"));
            suitUp(player);
            ItemStack torso = Suit.torso(player);
            Oxygen.second(player);
            helper.assertTrue(Suit.oxygen(torso) == Suit.OXYGEN_FULL - 20, "A second on the Moon must use a second of the tank: " + (Suit.OXYGEN_FULL - Suit.oxygen(torso)));
            helper.assertTrue(Suit.propellant(torso) == Suit.PROPELLANT_FULL, "Breathing must use no propellant");
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            Oxygen.second(player);
            helper.assertTrue(Suit.oxygen(torso) == Suit.OXYGEN_FULL - 20, "With the helmet off the tank must not be used");
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(SuitContent.HELMET.get()));
            Suit.oxygen(torso, 25);
            var spare = new ItemStack(SuitContent.OXYGEN_TANK.get());
            player.getInventory().setItem(5, spare);
            Oxygen.second(player);
            helper.assertTrue(Suit.oxygen(torso) == Suit.OXYGEN_FULL && Suit.oxygen(spare) == 5, "Run dry, the suit must take what it holds from a spare tank: the suit "
                    + Suit.oxygen(torso) + ", the spare " + Suit.oxygen(spare));
            Suit.propellant(torso, 0);
            var fuel = new ItemStack(SuitContent.PROPELLANT_TANK.get());
            player.getInventory().setItem(6, fuel);
            Oxygen.second(player);
            helper.assertTrue(Suit.propellant(torso) == Suit.PROPELLANT_FULL && Suit.propellant(fuel) == 0, "Out of propellant, the pack must take a spare tank's: the pack "
                    + Suit.propellant(torso) + ", the spare " + Suit.propellant(fuel));
            Oxygen.used(player, 40);
            helper.assertTrue(Suit.propellant(torso) == Suit.PROPELLANT_FULL - 40, "Propellant used must be taken from the tank: " + Suit.propellant(torso));
            Oxygen.used(player, 1_000_000);
            helper.assertTrue(Suit.propellant(torso) == Suit.PROPELLANT_FULL - 440, "No more than 400 must be taken at a time, whatever a game says: " + Suit.propellant(torso));
            strip(player);
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void in_earths_air_the_suit_and_spare_tanks_fill(GameTestHelper helper) {
        needingAir(helper, () -> {
            ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "suit-fill"));
            suitUp(player);
            ItemStack torso = Suit.torso(player);
            Suit.oxygen(torso, 0);
            Suit.propellant(torso, 0);
            var spare = new ItemStack(SuitContent.OXYGEN_TANK.get());
            Suit.oxygen(spare, 100);
            var fuel = new ItemStack(SuitContent.PROPELLANT_TANK.get());
            Suit.propellant(fuel, 2_390);
            player.getInventory().setItem(3, spare);
            player.getInventory().setItem(4, fuel);
            Oxygen.second(player);
            helper.assertTrue(Suit.oxygen(torso) == 600 && Suit.propellant(torso) == 40, "A second of Earth's air must fill a sixtieth of the suit's tanks: " + Suit.oxygen(torso) + ", " + Suit.propellant(torso));
            helper.assertTrue(Suit.oxygen(spare) == 700 && Suit.propellant(fuel) == Suit.PROPELLANT_FULL, "Spare tanks carried must fill too, and no further than full: " + Suit.oxygen(spare) + ", " + Suit.propellant(fuel));
            for (int second = 0; second < 60; second++) Oxygen.second(player);
            helper.assertTrue(Suit.oxygen(torso) == Suit.OXYGEN_FULL && Suit.propellant(torso) == Suit.PROPELLANT_FULL, "A minute of Earth's air must fill the suit: " + Suit.oxygen(torso) + ", " + Suit.propellant(torso));
            strip(player);
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void a_landing_on_the_pack_counts_as_softly_as_it_is(GameTestHelper helper) {
        needingAir(helper, () -> {
            ServerPlayer player = FakePlayerFactory.get(world(helper, CelestialBodies.MOON_DIMENSION), new GameProfile(UUID.randomUUID(), "suit-land"));
            suitUp(player);
            player.setPos(0.5, 300, 0.5);
            Oxygen.softLanding(player);
            player.fallDistance = 40;
            player.setPos(0.5, 299.8, 0.5);
            Oxygen.softLanding(player);
            helper.assertTrue(Math.abs(player.fallDistance - 1.5) < 0.01, "Coming down slowly on the pack, the fall counted must be the fall that gives that speed: " + player.fallDistance);
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            player.fallDistance = 40;
            player.setPos(0.5, 299.6, 0.5);
            Oxygen.softLanding(player);
            helper.assertTrue(player.fallDistance == 40, "Without the pack a fall must count as Minecraft counts it: " + player.fallDistance);
            strip(player);
        });
    }

    private SuitGameTests() {}
}
