package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.Shelf;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.power.BatteryBlockEntity;
import com.beyondthecosmos.power.ElectrolyserBlockEntity;
import com.beyondthecosmos.power.FusionReactorBlockEntity;
import com.beyondthecosmos.power.PanelBlockEntity;
import com.beyondthecosmos.power.PowerContent;
import com.beyondthecosmos.power.SolarPanelBlockEntity;
import com.beyondthecosmos.power.Sunlight;
import com.beyondthecosmos.rocketry.ParachuteBlock;
import com.beyondthecosmos.rocketry.Parachutes;
import com.beyondthecosmos.rocketry.RcsThrusterBlockEntity;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.rooms.OxygenSupplyBlockEntity;
import com.beyondthecosmos.space.AirBurn;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.TimeWarp;
import com.beyondthecosmos.space.sable.CraftCrash;
import com.beyondthecosmos.suit.Oxygen;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitContent;
import com.beyondthecosmos.workbench.Workbench;
import com.beyondthecosmos.workbench.WorkbenchRecipe;
import com.beyondthecosmos.world.Auroras;
import com.beyondthecosmos.world.MarsDustStorm;
import com.beyondthecosmos.world.PantagruelWaves;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The world's settings take hold. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ConfigGameTests {
    private static final String BATCH = "config";

    static final class Changed implements AutoCloseable {
        private final List<Runnable> back = new ArrayList<>();
        <T> Changed set(ModConfigSpec.ConfigValue<T> value, T to) {
            T was = value.get();
            back.add(() -> value.set(was));
            value.set(to);
            return this;
        }
        @Override public void close() {
            for (int i = back.size() - 1; i >= 0; i--) back.get(i).run();
            back.clear();
        }
    }

    private static ServerLevel world(GameTestHelper helper, ResourceKey<Level> key) {
        ServerLevel level = helper.getLevel().getServer().getLevel(key);
        helper.assertTrue(level != null, "No world " + key.location());
        return level;
    }
    private static boolean near(double a, double b, double share) { return Math.abs(a - b) <= share * Math.max(Math.abs(b), 1.0E-9); }
    private static Player someone(ServerLevel level) {
        return new Player(level, BlockPos.ZERO, 0, new GameProfile(UUID.randomUUID(), "config-test")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
        };
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void suit_settings_size_the_tanks_set_the_push_and_time_the_refill(GameTestHelper helper) {
        Boolean forced = Oxygen.forced;
        Oxygen.forced = true;
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "config-suit"));
        try (var changed = new Changed()) {
            helper.assertTrue(Suit.oxygenTank() == Suit.OXYGEN_FULL && Suit.propellantTank() == Suit.PROPELLANT_FULL && Suit.thrustG() == Suit.THRUST_G
                    && Suit.fillTicks() == Suit.FILL_TICKS && Suit.spaceThrust() == Suit.SPACE_THRUST && Suit.worldThrust() == Suit.WORLD_THRUST,
                    "As tuned the suit's numbers must be its own: " + Suit.oxygenTank() + ", " + Suit.propellantTank() + ", " + Suit.thrustG() + ", " + Suit.fillTicks());
            changed.set(CosmosConfig.OXYGEN_TANK_MINUTES, 60.0).set(CosmosConfig.PROPELLANT_MINUTES, 4.0).set(CosmosConfig.PACK_PUSH, 0.4).set(CosmosConfig.REFILL_SECONDS, 30);
            var torso = new ItemStack(SuitContent.TORSO.get());
            var titanium = new ItemStack(SuitContent.TORSO.get());
            titanium.set(SuitContent.TANKS.get(), 1);
            titanium.set(SuitContent.FUSION_PACK.get(), true);
            ItemStack spare = new ItemStack(SuitContent.OXYGEN_TANK.get()), fuel = new ItemStack(SuitContent.PROPELLANT_TANK.get());
            helper.assertTrue(Suit.oxygenFull(torso) == 72_000 && Suit.oxygenFull(titanium) == 144_000 && Suit.oxygenFull(spare) == 72_000,
                    "An hour's tank must hold 72,000 ticks, titanium tanks twice: " + Suit.oxygenFull(torso) + ", " + Suit.oxygenFull(titanium) + ", " + Suit.oxygenFull(spare));
            helper.assertTrue(Suit.propellantFull(torso) == 4_800 && Suit.propellantFull(titanium) == 4_800 * 2 * Suit.FUSION_TIMES && Suit.propellantFull(fuel) == 4_800,
                    "Four minutes of push must be 4,800 ticks, titanium tanks with a fusion pack six times: " + Suit.propellantFull(torso) + ", " + Suit.propellantFull(titanium));
            helper.assertTrue(Suit.oxygen(torso) == Suit.OXYGEN_FULL && Suit.propellant(torso) == Suit.PROPELLANT_FULL,
                    "A new torso must come as made, half full of an hour's tank: " + Suit.oxygen(torso) + ", " + Suit.propellant(torso));
            helper.assertTrue(Suit.thrustG() == 0.4 && near(Suit.spaceThrust(), 0.4 * 11 / 400, 1.0E-9) && near(Suit.worldThrust(), 0.4 * 0.08, 1.0E-9),
                    "The pack must push 0.4 of Earth's pull: " + Suit.spaceThrust() + ", " + Suit.worldThrust());
            helper.assertTrue(Suit.fillTicks() == 600, "A 30-second refill: " + Suit.fillTicks());
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(SuitContent.HELMET.get()));
            player.setItemSlot(EquipmentSlot.CHEST, torso);
            player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(SuitContent.LEGS.get()));
            player.setItemSlot(EquipmentSlot.FEET, new ItemStack(SuitContent.BOOTS.get()));
            ItemStack worn = Suit.torso(player);
            Suit.oxygen(worn, 0);
            Suit.propellant(worn, 0);
            Suit.oxygen(spare, 0);
            player.getInventory().setItem(3, spare);
            Oxygen.second(player);
            helper.assertTrue(Suit.oxygen(worn) == 2_400 && Suit.propellant(worn) == 160 && Suit.oxygen(spare) == 2_400,
                    "A second of Earth's air must fill a thirtieth of each tank: " + Suit.oxygen(worn) + ", " + Suit.propellant(worn) + ", the spare " + Suit.oxygen(spare));
            for (int second = 0; second < 30; second++) Oxygen.second(player);
            helper.assertTrue(Suit.oxygen(worn) == 72_000 && Suit.propellant(worn) == 4_800, "Thirty seconds must fill them: " + Suit.oxygen(worn) + ", " + Suit.propellant(worn));
            changed.set(CosmosConfig.OXYGEN_TANK_MINUTES, 10.0);
            helper.assertTrue(Suit.oxygen(worn) == 12_000 && Suit.oxygenFull(worn) == 12_000, "Tanks shrunk to ten minutes must hold no more: " + Suit.oxygen(worn));
        } finally {
            Oxygen.forced = forced;
            for (var slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) player.setItemSlot(slot, ItemStack.EMPTY);
            player.getInventory().clearContent();
        }
        helper.assertTrue(Suit.oxygenTank() == Suit.OXYGEN_FULL && Suit.fillTicks() == Suit.FILL_TICKS, "The settings must be put back");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void breathing_settings_time_the_breath_and_the_hurt(GameTestHelper helper) {
        Boolean forced = Oxygen.forced;
        Oxygen.forced = true;
        try (var changed = new Changed()) {
            changed.set(CosmosConfig.BREATH_SECONDS, 5).set(CosmosConfig.NO_AIR_DAMAGE, 3.0);
            Player player = someone(world(helper, CelestialBodies.MOON_DIMENSION));
            float health = player.getHealth();
            for (int tick = 0; tick < 100; tick++) { player.tickCount = tick; CommonHooks.onLivingBreathe(player, 1, 4); }
            helper.assertTrue(player.getAirSupply() == 0 && player.getHealth() == health, "A five-second breath must be gone in 100 ticks, nothing hurt yet: breath "
                    + player.getAirSupply() + ", health " + player.getHealth());
            for (int tick = 100; tick < 120; tick++) { player.tickCount = tick; CommonHooks.onLivingBreathe(player, 1, 4); }
            helper.assertTrue(player.getHealth() == health - 6, "Out of breath, three hearts must go at once: health " + player.getHealth() + " of " + health);
            changed.set(CosmosConfig.NO_AIR_DAMAGE, 0.0);
            for (int tick = 120; tick < 160; tick++) { player.tickCount = tick; CommonHooks.onLivingBreathe(player, 1, 4); }
            helper.assertTrue(player.getHealth() == health - 6, "With no hurt set, out of breath must hurt nothing: health " + player.getHealth());
            changed.set(CosmosConfig.BREATH_SECONDS, 30);
            Player another = someone(world(helper, CelestialBodies.MOON_DIMENSION));
            for (int tick = 0; tick < 300; tick++) { another.tickCount = tick; CommonHooks.onLivingBreathe(another, 1, 4); }
            int half = another.getAirSupply();
            for (int tick = 300; tick < 600; tick++) { another.tickCount = tick; CommonHooks.onLivingBreathe(another, 1, 4); }
            helper.assertTrue(half == 150 && another.getAirSupply() == 0, "A thirty-second breath must be half gone in 300 ticks and gone in 600: " + half + ", " + another.getAirSupply());
        } finally {
            Oxygen.forced = forced;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void engine_crash_and_chute_numbers_follow_the_settings(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos thrusterAt = helper.absolutePos(new BlockPos(1, 2, 1)), rcsAt = helper.absolutePos(new BlockPos(3, 2, 1));
        level.setBlockAndUpdate(thrusterAt, RocketryContent.BASIC_THRUSTER.get().defaultBlockState());
        level.setBlockAndUpdate(rcsAt, RocketryContent.RCS_THRUSTER.get().defaultBlockState());
        var thruster = (ThrusterBlockEntity) level.getBlockEntity(thrusterAt);
        var rcs = (RcsThrusterBlockEntity) level.getBlockEntity(rcsAt);
        double basic = ((ThrusterBlock) RocketryContent.BASIC_THRUSTER.get()).maxThrust();
        var air = Atmosphere.at(Level.OVERWORLD, new Vec3(0, 64, 0), level.getGameTime());
        helper.assertTrue(air != null, "Earth's air by the sea");
        var main = ParachuteBlock.Kind.MAIN;
        double strain = Parachutes.strain(main, air, 30), tear = Parachutes.tearSpeed(main, air);
        helper.assertTrue(thruster.maxThrust() == basic && rcs.nozzleThrust() == RcsThrusterBlockEntity.NOZZLE_THRUST && RcsThrusterBlockEntity.mostTurn() == RcsThrusterBlockEntity.MOST_TURN
                && CraftCrash.crashSpeed() == CraftCrash.SPEED, "As tuned: " + thruster.maxThrust() + ", " + rcs.nozzleThrust() + ", " + RcsThrusterBlockEntity.mostTurn() + ", " + CraftCrash.crashSpeed());
        try (var changed = new Changed()) {
            changed.set(CosmosConfig.THRUSTER_POWER, 3.0).set(CosmosConfig.RCS_POWER, 2.5).set(CosmosConfig.SAS_TURN_SPEED, 2.0).set(CosmosConfig.CRASH_SPEED, 25.0)
                    .set(CosmosConfig.PARACHUTE_STRENGTH, 2.0);
            helper.assertTrue(near(thruster.maxThrust(), 3 * basic, 1.0E-9) && near(thruster.thrust(), 3 * basic * thruster.power(), 1.0E-9),
                    "A thruster three times as strong must push three times as hard: " + thruster.maxThrust() + " against " + basic);
            helper.assertTrue(near(rcs.nozzleThrust(), 2.5 * RcsThrusterBlockEntity.NOZZLE_THRUST, 1.0E-9), "RCS two and a half times as strong: " + rcs.nozzleThrust());
            helper.assertTrue(near(RcsThrusterBlockEntity.mostTurn(), 2 * RcsThrusterBlockEntity.MOST_TURN, 1.0E-9), "SAS twice as fast: " + RcsThrusterBlockEntity.mostTurn());
            helper.assertTrue(CraftCrash.crashSpeed() == 25, "Crashes from 25 blocks a second: " + CraftCrash.crashSpeed());
            double strong = Parachutes.strain(main, air, 30), strongTear = Parachutes.tearSpeed(main, air);
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: config: a main chute at 30 blocks a second by Earth's sea strains %.3f, %.3f twice as strong; tears from %.1f, %.1f",
                    strain, strong, tear, strongTear));
            helper.assertTrue(near(strong, strain / 2, 1.0E-9) && strongTear > 1.4 * tear, "A chute twice as strong must strain half as much and take faster air: " + strong + ", " + strongTear);
            changed.set(CosmosConfig.PARACHUTES_TEAR, false);
            helper.assertTrue(Parachutes.strain(main, air, 500) == 0 && Parachutes.tearSpeed(main, air) == Double.POSITIVE_INFINITY
                    && Parachutes.safety(Parachutes.strain(main, air, 500)) == Parachutes.Safety.SAFE, "Chutes that never tear must never be strained, at any speed");
        }
        helper.assertTrue(thruster.maxThrust() == basic && Parachutes.strain(main, air, 30) == strain, "The settings must be put back");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void time_warp_settings_cap_the_warp(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "config-warp"));
        try (var changed = new Changed()) {
            helper.assertTrue(TimeWarp.mostPhysics() == TimeWarp.MOST && TimeWarp.mostRails() == TimeWarp.MOST_RAILS, "As tuned, every level");
            changed.set(CosmosConfig.MOST_PHYSICS_WARP, 2).set(CosmosConfig.MOST_RAILS_WARP, CosmosConfig.RailsWarp.X1000);
            TimeWarp.ask(player, 4, TimeWarp.MOST_RAILS);
            helper.assertTrue(TimeWarp.asked(player) == 2 && TimeWarp.askedRails(player) == 5 && TimeWarp.rails(TimeWarp.askedRails(player)) == 1_000,
                    "Asking for 4x and 100,000x must give 2x and 1,000x: " + TimeWarp.asked(player) + ", " + TimeWarp.askedRails(player));
            helper.assertTrue(CosmosConfig.RailsWarp.X1000.getTranslatedName().getString().equals("1,000x"), "Named as the levels are: " + CosmosConfig.RailsWarp.X1000.getTranslatedName().getString());
            changed.set(CosmosConfig.MOST_RAILS_WARP, CosmosConfig.RailsWarp.OFF).set(CosmosConfig.MOST_PHYSICS_WARP, 1);
            TimeWarp.ask(player, 4, 3);
            helper.assertTrue(TimeWarp.asked(player) == 1 && TimeWarp.askedRails(player) == 0 && TimeWarp.mostRails() == 0, "With warp off, none: " + TimeWarp.asked(player) + ", " + TimeWarp.askedRails(player));
        } finally {
            TimeWarp.ask(player, 1, 0);
        }
        helper.assertTrue(TimeWarp.mostPhysics() == TimeWarp.MOST && TimeWarp.mostRails() == TimeWarp.MOST_RAILS, "The settings must be put back");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 900)
    public static void power_settings_scale_panels_the_electrolyser_and_the_reactor(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        ServerLevel space = world(helper, CelestialBodies.SPACE), moon = world(helper, CelestialBodies.MOON_DIMENSION), mars = world(helper, CelestialBodies.MARS_DIMENSION);
        Changed changed = new Changed();
        try (var light = new Changed()) {
            var lit = PowerGameTests.highest(mars, CelestialBodies.MARS, 120);
            light.set(CosmosConfig.SUNLIGHT_FALLS_OFF, false);
            var even = PowerGameTests.highest(mars, CelestialBodies.MARS, 120);
            double t = mars.getGameTime(), share = Math.pow(CelestialBodies.marsSunDistance(t) / CelestialBodies.sunDistance(), 2);
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: config: Mars's noon light %.4f, %.4f with the light not falling off (%.3f of it by distance)", lit.strength(), even.strength(), 1 / share));
            helper.assertTrue(near(even.strength(), lit.strength() * share, 0.03), "With the light not falling off, Mars must be lit as at Earth's distance: " + even.strength() + " against " + lit.strength() * share);
            ServerLevel earth = server.overworld();
            float rain = earth.getRainLevel(1), thunder = earth.getThunderLevel(1);
            earth.setRainLevel(1);
            earth.setThunderLevel(1);
            try {
                double stormy = Sunlight.air(earth, CelestialBodies.EARTH, 70, 1).through();
                light.set(CosmosConfig.RAIN_DIMS_PANELS, false);
                double clear = Sunlight.air(earth, CelestialBodies.EARTH, 70, 1).through();
                helper.assertTrue(near(stormy, clear * 0.05, 1.0E-6), "As tuned a thunderstorm lets a twentieth through, and without dimming all: " + stormy + ", " + clear);
            } finally {
                earth.setRainLevel(rain);
                earth.setThunderLevel(thunder);
            }
        }
        double t = space.getGameTime();
        var earthBody = CelestialBodies.EARTH;
        Vec3 centre = earthBody.center(t), toSun = CelestialBodies.sunPosition(t).subtract(centre).normalize();
        Vec3 sideways = toSun.cross(new Vec3(0, 1, 0)).normalize(), beside = centre.subtract(sideways.scale(2.5 * earthBody.halfSize()));
        BlockPos lit = BlockPos.containing(SpaceFrame.forTrue(beside, t).toLocal(beside, t));
        Direction facing = Direction.getNearest(toSun.x, toSun.y, toSun.z);
        BlockPos panelAt = lit.relative(facing);
        space.setChunkForced(lit.getX() >> 4, lit.getZ() >> 4, true);
        space.getChunk(lit.getX() >> 4, lit.getZ() >> 4);
        BlockPos e = PowerGameTests.place(moon, 40, 4), f = PowerGameTests.place(moon, 41, 4);
        double[] rate = new double[1];
        long[] mark = new long[4];
        new TestSteps(helper, 880, () -> {
            changed.close();
            space.setChunkForced(lit.getX() >> 4, lit.getZ() >> 4, false);
            PowerGameTests.letGo(moon, e);
            PowerGameTests.letGo(moon, f);
        })
                .then("built", 1, () -> {
                    PowerGameTests.battery(space, lit, 0);
                    PowerGameTests.panel(space, panelAt, facing);
                    PowerGameTests.battery(moon, e, BatteryBlockEntity.CAPACITY);
                    PowerGameTests.electrolyser(moon, e.east(), 4000);
                    RoomsGameTests.supply(moon, e.east(2), 0);
                    changed.set(CosmosConfig.ELECTROLYSER_FE, 40);
                    moon.setBlockAndUpdate(f, PowerContent.FUSION_REACTOR.get().defaultBlockState());
                    PowerGameTests.battery(moon, f.east(), 0);
                    changed.set(CosmosConfig.FUSION_OUTPUT, 1_280).set(CosmosConfig.FUSION_BURN_MINUTES, 2);
                    var reactor = PowerGameTests.at(moon, f, FusionReactorBlockEntity.class);
                    helper.assertTrue(reactor.feed(new ItemStack(OresContent.HELIUM3.get()), 1) == 1 && reactor.feed(new ItemStack(OresContent.DEUTERIUM.get()), 1) == 1, "The reactor must take its pair");
                })
                .then("the panel lit", 25, () -> PowerGameTests.at(space, panelAt, PanelBlockEntity.class).rate() > 0, () -> {
                    var panel = PowerGameTests.at(space, panelAt, PanelBlockEntity.class);
                    var light = Sunlight.at(space, Vec3.atCenterOf(panelAt));
                    double expected = SolarPanelBlockEntity.RATING * light.strength() * Math.max(0, light.toSun().dot(Vec3.atLowerCornerOf(facing.getNormal())));
                    helper.assertTrue(near(panel.rate(), expected, 0.03), "As tuned a panel must make its rating times the light: " + panel.rate() + " against " + expected);
                    rate[0] = panel.rate();
                    changed.set(CosmosConfig.SOLAR_OUTPUT, 2.5);
                })
                .then("the panel brighter", 1, () -> PowerGameTests.at(space, panelAt, PanelBlockEntity.class).rate() > 1.5 * rate[0], () -> {
                    double now = PowerGameTests.at(space, panelAt, PanelBlockEntity.class).rate();
                    helper.assertTrue(near(now, 2.5 * rate[0], 0.03), "Panels at two and a half times must make that much more: " + now + " against " + rate[0]);
                })
                .then("running", 1, () -> PowerGameTests.at(moon, e.east(), ElectrolyserBlockEntity.class).madeNow() > 0
                        && PowerGameTests.at(moon, e.east(), ElectrolyserBlockEntity.class).energyStored() >= ElectrolyserBlockEntity.ENERGY_MOST - ElectrolyserBlockEntity.ENERGY_IN
                        && PowerGameTests.at(moon, f, FusionReactorBlockEntity.class).burning() > 0, () -> {
                    mark[0] = PowerGameTests.at(moon, e, BatteryBlockEntity.class).energy();
                    mark[1] = PowerGameTests.at(moon, e.east(2), OxygenSupplyBlockEntity.class).oxygen();
                    var reactor = PowerGameTests.at(moon, f, FusionReactorBlockEntity.class);
                    mark[2] = PowerGameTests.at(moon, f.east(), BatteryBlockEntity.class).energy();
                    mark[3] = reactor.burning();
                    helper.assertTrue(reactor.burning() <= FusionReactorBlockEntity.burn() && reactor.burning() > FusionReactorBlockEntity.burn() - 100,
                            "A pair must burn two minutes: " + reactor.burning() + " of " + FusionReactorBlockEntity.burn());
                })
                .then("100 ticks of it", 100, () -> {
                    long used = mark[0] - PowerGameTests.at(moon, e, BatteryBlockEntity.class).energy();
                    long made = PowerGameTests.at(moon, e.east(2), OxygenSupplyBlockEntity.class).oxygen() - mark[1];
                    var reactor = PowerGameTests.at(moon, f, FusionReactorBlockEntity.class);
                    long gained = PowerGameTests.at(moon, f.east(), BatteryBlockEntity.class).energy() - mark[2], burnt = mark[3] - reactor.burning();
                    System.out.println("COSMOS_TEST: config: at 40 FE a breath the electrolyser made " + made + " for " + used + " FE; the reactor at 1,280 burnt " + burnt + " ticks for " + gained + " FE");
                    helper.assertTrue(made > 100 && near(used, made * 40.0, 0.05), "At 40 FE a breath the electrolyser must draw 40 for each: " + used + " for " + made);
                    helper.assertTrue(burnt > 50 && near(gained, burnt * 1_280.0, 0.05), "The reactor at 1,280 must give that a tick: " + gained + " for " + burnt);
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 2400)
    public static void ore_and_mission_settings_thin_or_stop_what_new_ground_gets(GameTestHelper helper) {
        ServerLevel moon = world(helper, CelestialBodies.MOON_DIMENSION);
        Vec3 site = MoonGameTests.surfaceAt(36, -14);
        BlockPos origin = BlockPos.containing(site.x, 0, site.z);
        Block ore = OresContent.ILMENITE_ORE.get();
        moon.getChunk(origin.getX() >> 4, origin.getZ() >> 4);
        int[] laid = new int[3];
        try (var changed = new Changed()) {
            double[][] settings = {{0, 1}, {1, 1}, {4, 2}};
            for (int i = 0; i < settings.length; i++) {
                changed.set(CosmosConfig.ORE_VEINS, settings[i][0]).set(CosmosConfig.ORE_VEIN_SIZE, settings[i][1]);
                int before = oreIn(moon, origin, ore);
                OresContent.ORE_VEINS.get().place(new FeaturePlaceContext<>(Optional.empty(), moon, moon.getChunkSource().getGenerator(), RandomSource.create(20261202L),
                        origin, NoneFeatureConfiguration.INSTANCE));
                laid[i] = oreIn(moon, origin, ore) - before;
            }
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: config: the Moon's ore laid in Mare Imbrium at %s: %d with no veins, %d as tuned, %d with four times the veins twice as big",
                    origin.toShortString(), laid[0], laid[1], laid[2]));
            helper.assertTrue(laid[0] == 0, "With no veins set, none must be laid: " + laid[0]);
            helper.assertTrue(laid[1] > 0, "As tuned some must be laid in the mare's basalt: " + laid[1]);
            helper.assertTrue(laid[2] > 2 * laid[1], "Four times the veins twice as big must lay far more: " + laid[2] + " against " + laid[1]);
            int[] landers = new int[3], clusters = new int[2];
            double[] shares = {1, 0.5, 0};
            for (int i = 0; i < shares.length; i++) {
                changed.set(CosmosConfig.LOST_MISSIONS, shares[i]);
                landers[i] = structuresCome(helper, moon, "old_lander");
            }
            ServerLevel jupiter = world(helper, CelestialBodies.JUPITER_DIMENSION);
            for (int i = 0; i < 2; i++) {
                changed.set(CosmosConfig.GAS_GIANT_CLUSTERS, i == 0 ? 1.0 : 0.0);
                clusters[i] = structuresCome(helper, jupiter, "jupiter_clusters");
            }
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: config: of 36 places the Moon's old landers come at %d as tuned, %d at half, %d at none; Jupiter's clusters %d, %d at none",
                    landers[0], landers[1], landers[2], clusters[0], clusters[1]));
            helper.assertTrue(landers[0] >= 6 && landers[2] == 0 && landers[1] > 0 && landers[1] < landers[0], "Lost missions must come as the setting has them: " + landers[0] + ", " + landers[1] + ", " + landers[2]);
            helper.assertTrue(clusters[0] >= 30 && clusters[1] == 0, "Clusters set to none must not come: " + clusters[0] + ", " + clusters[1]);
        }
        helper.succeed();
    }
    private static int oreIn(ServerLevel level, BlockPos at, Block ore) {
        var chunk = level.getChunk(at.getX() >> 4, at.getZ() >> 4);
        var pos = new BlockPos.MutableBlockPos();
        int found = 0;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            for (int y = top; y > Math.max(level.getMinBuildHeight(), top - 90); y--) if (chunk.getBlockState(pos.set(x, y, z)).is(ore)) found++;
        }
        return found;
    }
    private static int structuresCome(GameTestHelper helper, ServerLevel level, String set) {
        var source = level.getChunkSource();
        var state = source.getGeneratorState();
        var holder = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).getHolderOrThrow(ResourceKey.create(Registries.STRUCTURE_SET, CelestialBodies.id(set)));
        var placement = (RandomSpreadStructurePlacement) holder.value().placement();
        int came = 0;
        for (int i = 0; i < 6; i++) for (int j = 0; j < 6; j++) {
            var chunk = placement.getPotentialStructureChunk(state.getLevelSeed(), 50 + (i - 3) * 23 * placement.spacing(), 50 + (j - 3) * 23 * placement.spacing());
            var structure = holder.value().structures().get(0).structure().value();
            var start = structure.generate(level.registryAccess(), source.getGenerator(), source.getGenerator().getBiomeSource(), source.randomState(),
                    level.getStructureManager(), state.getLevelSeed(), chunk, 0, level, biome -> structure.biomes().contains(biome));
            if (start.isValid()) came++;
        }
        return came;
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1_000)
    public static void hazard_settings_spare_what_they_turn_off(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        Changed changed = new Changed();
        double now = helper.getLevel().getGameTime();
        Vec3 high = new Vec3(0, 120, 0), falling = new Vec3(0, -3_000, 0);
        helper.assertTrue(AirBurn.alight(Level.OVERWORLD, high, falling, now), "As tuned, 3,000 blocks a second through Earth's air must set alight");
        changed.set(CosmosConfig.PLAYERS_BURN_IN_AIR, false);
        helper.assertTrue(!AirBurn.alight(Level.OVERWORLD, high, falling, now), "With burning in air off, nothing must be set alight");
        changed.set(CosmosConfig.GARGANTUA_DISK_BURNS, false).set(CosmosConfig.PANTAGRUEL_WAVES_HURT, false);
        ServerLevel space = world(helper, CelestialBodies.SPACE);
        long time = space.getGameTime();
        Vec3 truly = Gargantua.ORIGIN.add(new Vec3(1, 0, 0).scale(7.5 * Gargantua.HORIZON));
        Vec3 local = SpaceFrame.FAR_WORMHOLE.toLocal(truly, time);
        if (!SpaceFrame.at(local).equals(SpaceFrame.FAR_WORMHOLE)) {
            var slot = DeepSpace.slotFor(server, truly, time);
            if (slot != null) local = slot.toLocal(truly, time);
        }
        int cx = SectionPos.blockToSectionCoord(local.x), cz = SectionPos.blockToSectionCoord(local.z);
        space.setChunkForced(cx, cz, true);
        LivingEntity pig = EntityType.PIG.create(space);
        pig.moveTo(local.x, local.y, local.z, 0, 0);
        pig.setNoGravity(true);
        space.addFreshEntity(pig);
        ServerLevel pantagruel = world(helper, CelestialBodies.PANTAGRUEL_DIMENSION);
        long seaTime = pantagruel.getGameTime();
        Vec3 wet = null;
        for (int x = 8; x < 40_000 && wet == null; x += 16) {
            Vec3 at = new Vec3(x + 0.5, PantagruelWaves.SEA + 1, 3_000.5);
            if (PantagruelWaves.holding(at, seaTime + 60) == null || PantagruelWaves.holding(at, seaTime + 330) == null) continue;
            var chunk = pantagruel.getChunk(x >> 4, 3_000 >> 4);
            if (chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, 3_000 & 15) + 1 <= PantagruelWaves.SEA + 1) wet = at;
        }
        helper.assertTrue(wet != null, "A place on Pantagruel's open sea a wave stands over from 3 to 16.5 seconds from now");
        Vec3 sea = wet;
        int sx = Math.floorDiv((int) Math.floor(sea.x), 16), sz = Math.floorDiv((int) Math.floor(sea.z), 16);
        pantagruel.setChunkForced(sx, sz, true);
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) pantagruel.getChunk(sx + i, sz + j);
        LivingEntity swimmer = EntityType.PIG.create(pantagruel);
        swimmer.moveTo(sea.x, sea.y, sea.z, 0, 0);
        pantagruel.addFreshEntity(swimmer);
        int[] over = waveOver(sea, seaTime, 900);
        int caughtBefore = PantagruelWaves.caught;
        String[] disk = new String[1];
        long[] seen = {-1, -1};
        new TestSteps(helper, 900, () -> {
            changed.close();
            space.setChunkForced(cx, cz, false);
            pantagruel.setChunkForced(sx, sz, false);
            pig.discard();
            swimmer.discard();
        })
                .then("the pig on the sea ticking", 1, () -> swimmer.tickCount > 0,
                        () -> String.format(Locale.ROOT, "its chunk %d, %d %s; the wave over its place %d to %d ticks in", sx, sz,
                                pantagruel.isPositionEntityTicking(swimmer.blockPosition()) ? "ticking what is in it" : "not ticking what is in it yet", over[0], over[1]),
                        () -> seen[0] = pantagruel.getGameTime() - seaTime)
                .then("the pig on the sea caught by the wave", 0, () -> PantagruelWaves.caught > caughtBefore,
                        () -> String.format(Locale.ROOT, "the pig on the sea ticking from %d ticks in, %d times now, at %.1f, %.1f, %.1f (its chunk %d, %d); the wave over where it was put %d to %d ticks in",
                                seen[0], swimmer.tickCount, swimmer.getX(), swimmer.getY(), swimmer.getZ(), swimmer.chunkPosition().x, swimmer.chunkPosition().z, over[0], over[1]),
                        () -> seen[1] = pantagruel.getGameTime() - seaTime)
                .then("the pig in the disk three seconds there", 1, () -> pig.tickCount >= 60, () -> {
                    disk[0] = String.format(Locale.ROOT, "%s, health %.1f, on fire %s", pig.isAlive() ? "alive" : "dead", pig.getHealth(), pig.isOnFire());
                    helper.assertTrue(pig.isAlive() && pig.getHealth() >= pig.getMaxHealth() && !pig.isOnFire(), "With the disk not burning a creature in it must be unharmed: health " + pig.getHealth());
                })
                .then("two seconds in the wave", 40, () -> {
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: config: with the disk not burning, a pig in it after three seconds there: %s; with waves not hurting, "
                            + "a pig on Pantagruel's sea (the wave over its place %d to %d ticks after it was put there) ticking from %d ticks, caught at %d, %d times, "
                            + "health %.1f two seconds on", disk[0], over[0], over[1], seen[0], seen[1], PantagruelWaves.caught - caughtBefore, swimmer.getHealth()));
                    helper.assertTrue(swimmer.getHealth() >= swimmer.getMaxHealth(), "With waves not hurting, one caught must be unhurt: health " + swimmer.getHealth());
                })
                .start();
    }
    private static int[] waveOver(Vec3 at, long from, int most) {
        int first = -1, last = -1;
        for (int t = 0; t <= most; t++) {
            if (PantagruelWaves.holding(at, from + t) != null) {
                if (first < 0) first = t;
                last = t;
            } else if (first >= 0) break;
        }
        return new int[] {first, last};
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1900)
    public static void weather_settings_time_storms_and_auroras_and_the_storms_drag(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var storm = MarsDustStorm.state(server);
        var auroras = Auroras.state(server);
        long nextStorm = storm.next(), nextEarth = auroras.next(Auroras.Sky.EARTH), nextMars = auroras.next(Auroras.Sky.MARS);
        Changed changed = new Changed();
        long[] due = new long[1], endBefore = new long[2];
        ServerLevel mars = world(helper, CelestialBodies.MARS_DIMENSION);
        var walker = EntityType.ARMOR_STAND.create(mars);
        Vec3 site = MarsGameTests.surfaceAt(42, 118);
        walker.moveTo(site.x, 90, site.z, 0, 0);
        walker.setNoGravity(true);
        mars.addFreshEntity(walker);
        new TestSteps(helper, 1880, () -> {
            changed.close();
            long now = server.overworld().getGameTime();
            if (storm.intensity(now) > 0) MarsDustStorm.stop(server);
            for (var sky : Auroras.Sky.values()) if (auroras.intensity(sky, now) > 0) Auroras.stop(server, sky);
            storm.due(nextStorm > now ? nextStorm : now + MarsDustStorm.interval());
            auroras.due(Auroras.Sky.EARTH, nextEarth > now ? nextEarth : now + Auroras.interval());
            auroras.due(Auroras.Sky.MARS, nextMars > now ? nextMars : now + Auroras.interval());
            walker.discard();
        })
                .then("storms and auroras off, due now", 1, () -> {
                    long now = server.overworld().getGameTime();
                    changed.set(CosmosConfig.DUST_STORMS, false).set(CosmosConfig.DUST_STORM_EVERY, 10).set(CosmosConfig.DUST_STORM_MINUTES, 2)
                            .set(CosmosConfig.AURORAS, false).set(CosmosConfig.AURORA_EVERY, 30);
                    due[0] = now + 1;
                    endBefore[0] = storm.end();
                    endBefore[1] = auroras.end(Auroras.Sky.EARTH);
                    storm.due(due[0]);
                    auroras.due(Auroras.Sky.EARTH, due[0]);
                })
                .then("none came", 5, () -> {
                    long now = server.overworld().getGameTime();
                    helper.assertTrue(storm.end() == endBefore[0] && storm.intensity(now) == 0, "With storms off none must come when one is due");
                    helper.assertTrue(auroras.end(Auroras.Sky.EARTH) == endBefore[1] && auroras.intensity(Auroras.Sky.EARTH, now) == 0, "With auroras off none must come when one is due");
                    helper.assertTrue(storm.next() > now && storm.next() <= now + 12_000, "The next storm must be due within ten minutes: " + (storm.next() - now));
                    for (var sky : Auroras.Sky.values())
                        helper.assertTrue(auroras.next(sky) > now && auroras.next(sky) <= now + 36_000, "The next " + sky + " aurora must be due within half an hour: " + (auroras.next(sky) - now));
                    changed.set(CosmosConfig.DUST_STORMS, true).set(CosmosConfig.AURORAS, true);
                    due[0] = now + 1;
                    storm.due(due[0]);
                    auroras.due(Auroras.Sky.EARTH, due[0]);
                })
                .then("one of each came", 5, () -> {
                    long now = server.overworld().getGameTime();
                    System.out.println("COSMOS_TEST: config: a two-minute storm due at " + due[0] + " ends at " + storm.end() + "; the aurora at " + auroras.end(Auroras.Sky.EARTH));
                    helper.assertTrue(storm.intensity(now) > 0 && storm.end() - due[0] >= 2_400 && storm.end() - due[0] <= 2_405, "A two-minute storm must come when due: ends "
                            + (storm.end() - due[0]) + " ticks after");
                    helper.assertTrue(auroras.intensity(Auroras.Sky.EARTH, now) > 0 && auroras.end(Auroras.Sky.EARTH) - due[0] >= Auroras.DURATION
                            && auroras.end(Auroras.Sky.EARTH) - due[0] <= Auroras.DURATION + 5, "An aurora must come when due");
                    MarsDustStorm.stop(server);
                    Auroras.stop(server, Auroras.Sky.EARTH);
                })
                .then("both gone", 2, () -> storm.intensity(server.overworld().getGameTime()) == 0 && auroras.intensity(Auroras.Sky.EARTH, server.overworld().getGameTime()) == 0, () -> {
                    changed.set(CosmosConfig.DUST_STORM_SLOWDOWN, 90);
                    MarsDustStorm.start(server, 2_400);
                })
                .then("a full storm", 20, () -> storm.intensity(server.overworld().getGameTime()) == 1, () -> {
                    SpaceEnvironment.update(walker);
                    double slowed = SpaceEnvironment.stormSpeedShare(walker);
                    changed.set(CosmosConfig.DUST_STORM_SLOWDOWN, 0);
                    SpaceEnvironment.update(walker);
                    double free = SpaceEnvironment.stormSpeedShare(walker);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: config: walking in a full Mars dust storm: %.3f at a 90%% slowdown, %.3f at none", slowed, free));
                    helper.assertTrue(Math.abs(slowed - 0.1) < 0.02, "A full storm at a 90% slowdown must leave a tenth of walking speed: " + slowed);
                    helper.assertTrue(free == 1, "At none it must leave all of it: " + free);
                    MarsDustStorm.stop(server);
                })
                .then("cleared", 20, () -> storm.intensity(server.overworld().getGameTime()) == 0, () -> { })
                .start();
    }

    private static final String[] BLUEPRINT_PARTS = {"medium_thruster", "heavy_thruster", "fusion_torch", "solid_rocket_booster", "pressure_hull",
            "carbon_heat_shield", "landing_airbags", "heat_liner", "electrolysis_kit", "magnetic_boots", "fusion_pack", "tracking_solar_panel", "fusion_reactor"};

    @GameTest(template = "empty", batch = "config_blueprints")
    public static void blueprints_setting_lets_the_parts_be_made_without_them(GameTestHelper helper) {
        helper.assertTrue(Shelf.blueprintsNeeded(), "As tuned the advanced parts must need their blueprints");
        var recipes = helper.getLevel().getServer().getRecipeManager();
        Player maker = helper.makeMockPlayer(GameType.SURVIVAL);
        try (Changed changed = new Changed()) {
            blueprintParts(helper, recipes, maker, true);
            changed.set(Shelf.BLUEPRINTS_NEEDED, false);
            blueprintParts(helper, recipes, maker, false);
        }
        blueprintParts(helper, recipes, maker, true);
        System.out.println("COSMOS_TEST: config: the " + BLUEPRINT_PARTS.length + " advanced parts made at the Workbench with their blueprints as tuned; with recipes.blueprintsNeeded off "
                + "each made without one from the same things (the blueprints' copies still with theirs); as tuned again after");
        helper.succeed();
    }

    private static void blueprintParts(GameTestHelper helper, RecipeManager recipes, Player maker, boolean needed) {
        var inventory = maker.getInventory();
        for (String part : BLUEPRINT_PARTS) {
            var holder = RecipeGameTests.recipe(recipes, part);
            helper.assertTrue(holder.isPresent() && holder.get().value() instanceof WorkbenchRecipe, part + " must be made at the Workbench");
            var recipe = (WorkbenchRecipe) holder.get().value();
            var item = BuiltInRegistries.ITEM.get(CelestialBodies.id(part));
            var blueprint = BuiltInRegistries.ITEM.get(CelestialBodies.id("blueprint_" + part));
            helper.assertTrue(recipe.result().is(item), part + "'s recipe must make it, not " + recipe.result());
            helper.assertTrue(recipe.blueprint().filter(b -> b == blueprint).isPresent(), part + " must be made with its blueprint, not " + recipe.blueprint());
            helper.assertTrue(recipe.needsBlueprint() == needed, part + " must need its blueprint " + (needed ? "as tuned" : "not at all with recipes.blueprintsNeeded off"));
            inventory.clearContent();
            for (var ingredient : recipe.ingredients()) inventory.add(ingredient.ingredient().getItems()[0].copyWithCount(ingredient.count()));
            helper.assertTrue(Workbench.shown(maker, recipe) == !needed && Workbench.times(inventory, recipe, 1) == 1,
                    part + " must " + (needed ? "not show in the parts list without its blueprint" : "show, and be made, without its blueprint"));
            inventory.add(new ItemStack(blueprint));
            helper.assertTrue(Workbench.shown(maker, recipe), part + " must show with its blueprint");
            var copy = recipes.byKey(CelestialBodies.id("blueprint_" + part + "_copy"));
            helper.assertTrue(copy.isPresent() && copy.get().value() instanceof WorkbenchRecipe c && c.needsBlueprint() && c.result().is(blueprint),
                    part + "'s blueprint's copy must make the blueprint and always need the one it copies");
        }
        inventory.clearContent();
    }

    private ConfigGameTests() {}
}
