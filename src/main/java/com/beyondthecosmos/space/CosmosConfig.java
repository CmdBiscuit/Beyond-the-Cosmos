package com.beyondthecosmos.space;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

public final class CosmosConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue AUTOMATIC_TRAVEL;
    public static final ModConfigSpec.IntValue EARTH_EXIT_Y;
    public static final ModConfigSpec.IntValue MOON_EXIT_Y;
    public static final ModConfigSpec.IntValue MARS_EXIT_Y;
    public static final ModConfigSpec.IntValue VENUS_EXIT_Y;
    public static final ModConfigSpec.IntValue MERCURY_EXIT_Y;
    public static final ModConfigSpec.IntValue JUPITER_EXIT_Y;
    public static final ModConfigSpec.IntValue SATURN_EXIT_Y;
    public static final ModConfigSpec.IntValue TRANSITION_COOLDOWN;
    public static final ModConfigSpec.BooleanValue LOAD_AHEAD;
    public static final ModConfigSpec.BooleanValue SEAMLESS_WORLDS;
    public static final ModConfigSpec.IntValue HOLD_WORLDS_WITHIN;
    public static final ModConfigSpec.BooleanValue HOLD_EVERY_WORLD;
    public static final ModConfigSpec.BooleanValue CRAFTS_CROSS;
    public static final ModConfigSpec.DoubleValue CRAFT_TOP_SPEED, CRAFT_ENTRY_SPEED;
    public static final ModConfigSpec.DoubleValue SPACE_FLIGHT_SPEED;
    public static final ModConfigSpec.DoubleValue ATMOSPHERE_DRAG, REENTRY_HEATING;
    public static final ModConfigSpec.BooleanValue REENTRY_BURN_UP;
    public static final ModConfigSpec.BooleanValue GIANTS_CRUSH;
    public static final ModConfigSpec.BooleanValue CRAFTS_CRASH;
    public static final ModConfigSpec.BooleanValue OXYGEN, SUIT_PROPELLANT;
    public static final ModConfigSpec.DoubleValue OXYGEN_TANK_MINUTES, PROPELLANT_MINUTES, PACK_PUSH;
    public static final ModConfigSpec.IntValue REFILL_SECONDS;
    public static final ModConfigSpec.DoubleValue NO_AIR_DAMAGE;
    public static final ModConfigSpec.IntValue BREATH_SECONDS;
    public static final ModConfigSpec.DoubleValue CRASH_SPEED, CRASH_SEVERITY;
    public static final ModConfigSpec.BooleanValue CRASHES_HURT_CREW;
    public static final ModConfigSpec.BooleanValue PARACHUTES_TEAR;
    public static final ModConfigSpec.DoubleValue PARACHUTE_STRENGTH, PARACHUTE_DRAG;
    public static final ModConfigSpec.DoubleValue THRUSTER_POWER, RCS_POWER, SAS_TURN_SPEED;
    public static final ModConfigSpec.BooleanValue FUEL_NEEDED, CREATIVE_INFINITE_FUEL;
    public static final ModConfigSpec.DoubleValue FUEL_USE;
    public static final ModConfigSpec.IntValue MOST_PHYSICS_WARP;
    public static final ModConfigSpec.EnumValue<RailsWarp> MOST_RAILS_WARP;
    public static final ModConfigSpec.DoubleValue SOLAR_OUTPUT;
    public static final ModConfigSpec.BooleanValue SUNLIGHT_FALLS_OFF, RAIN_DIMS_PANELS;
    public static final ModConfigSpec.IntValue ELECTROLYSER_FE, FUSION_OUTPUT, FUSION_BURN_MINUTES;
    public static final ModConfigSpec.DoubleValue ORE_VEINS, ORE_VEIN_SIZE, LOST_MISSIONS, GAS_GIANT_CLUSTERS;
    public static final ModConfigSpec.BooleanValue PLAYERS_BURN_IN_AIR, GARGANTUA_DISK_BURNS, PANTAGRUEL_WAVES_HURT;
    public static final ModConfigSpec.DoubleValue HEAT_SHIELD_LIFE;
    public static final ModConfigSpec.BooleanValue DUST_STORMS, DUST_DEVILS, AURORAS;
    public static final ModConfigSpec.IntValue DUST_STORM_EVERY, DUST_STORM_MINUTES, DUST_STORM_SLOWDOWN, AURORA_EVERY;
    public static final ModConfigSpec.IntValue GRAVITY_POWER, GRAVITY_REACH;
    public static final ModConfigSpec.BooleanValue GRAVITY_FALLS_HURT;

    public enum RailsWarp implements TranslatableEnum {
        OFF, X5, X10, X50, X100, X1000, X10000, X100000;
        public int level() { return ordinal(); }
        @Override public Component getTranslatedName() {
            return this == OFF ? Component.translatable("beyondthecosmos.configuration.off")
                    : Component.literal(String.format(Locale.ROOT, "%,dx", TimeWarp.rails(ordinal())));
        }
    }

    public static <T> T get(ModConfigSpec.ConfigValue<T> value) {
        try {
            return value.get();
        } catch (IllegalStateException notLoaded) {
            return value.getDefault();
        }
    }

    static {
        var builder = new ModConfigSpec.Builder();
        builder.push("travel");
        AUTOMATIC_TRAVEL = builder.comment("Automatically travel between surfaces and space.")
                .define("automaticTravel", true);
        EARTH_EXIT_Y = builder.comment("Fly above this altitude in the Overworld to enter space.")
                .defineInRange("earthSpaceEdge", 5800, 352, 8000);
        MOON_EXIT_Y = builder.comment("Fly above this altitude on the Moon to enter space.")
                .defineInRange("moonSpaceHeight", 1024, 192, 1024);
        MERCURY_EXIT_Y = builder.comment("Fly above this altitude on Mercury to enter space.")
                .defineInRange("mercurySpaceHeight", 1024, 288, 1024);
        MARS_EXIT_Y = builder.comment("Fly above this altitude on Mars to enter space.")
                .defineInRange("marsSpaceEdge", 3100, 336, 6000);
        VENUS_EXIT_Y = builder.comment("Fly above this altitude on Venus to enter space.")
                .defineInRange("venusSpaceEdge", 5500, 800, 8000);
        JUPITER_EXIT_Y = builder.comment("Fly above this altitude in Jupiter's clouds to enter space.")
                .defineInRange("jupiterSpaceHeight", 1024, 800, 1024);
        SATURN_EXIT_Y = builder.comment("Fly above this altitude in Saturn's clouds to enter space.")
                .defineInRange("saturnSpaceHeight", 1024, 800, 1024);
        TRANSITION_COOLDOWN = builder.comment("Minimum ticks between automatic dimension changes.")
                .defineInRange("transitionCooldownTicks", 40, 20, 200);
        LOAD_AHEAD = builder.comment("Load the world on the far side of a crossing while you approach it, and send it to your game ahead of time, so it is there the moment you cross.")
                .define("loadAhead", true);
        SEAMLESS_WORLDS = builder.comment("Keep the world on the far side of the nearest crossing ready in your game, so you cross into it with no change of world and no wait.")
                .define("seamlessWorlds", true);
        HOLD_WORLDS_WITHIN = builder.comment("How near a crossing (in blocks) the world beyond it is kept ready: in space, from a world's ground; on a world, under its edge of space.")
                .defineInRange("holdWorldsWithin", 1000, 200, 4000);
        HOLD_EVERY_WORLD = builder.comment("In a world with realistic planets, keep every world (space and each planet) ready in your game all the time, not only the one across the nearest crossing.")
                .define("holdEveryWorld", true);
        CRAFTS_CROSS = builder.comment("Crafts cross between a world and space with everyone aboard (needs Sable and Dimensional Sable).")
                .define("craftsCross", true);
        CRAFT_TOP_SPEED = builder.comment("Top speed of a craft in space, in blocks a second. Past about 8,000 Minecraft can't load space as fast as a craft crosses it, and flight glitches.")
                .defineInRange("craftTopSpeedInSpace", 5000.0, 100.0, 50000.0);
        CRAFT_ENTRY_SPEED = builder.comment("Top speed of a craft coming into a world from space, in blocks a second: it keeps its speed in space, up to this.",
                        "Faster than about 1,000 the world's ground can't be made as fast as a craft comes down through it, and the game lags.")
                .defineInRange("craftEntrySpeed", 1000.0, 20.0, 5000.0);
        SPACE_FLIGHT_SPEED = builder.comment("Creative flight speed in space; normal Minecraft is 0.05.")
                .defineInRange("creativeSpaceFlightSpeed", 0.25, 0.05, 1.0);
        builder.pop();
        builder.push("atmosphere");
        ATMOSPHERE_DRAG = builder.comment("How hard the air of Earth, Mars and Venus pushes back on crafts going faster than about two thirds of sound there (1 is normal, 0 none).",
                        "Slower than that the air leaves crafts as Sable has them.")
                .defineInRange("atmosphereDrag", 1.0, 0.0, 4.0);
        REENTRY_HEATING = builder.comment("How hot crafts get coming in fast through a world's air (1 is normal, 0 none). Heat shields take the heat for the blocks behind them.")
                .defineInRange("reentryHeating", 1.0, 0.0, 4.0);
        REENTRY_BURN_UP = builder.comment("Blocks of a craft that get hotter than they can take burn away, as parts do in KSP. Off, they only glow.")
                .define("reentryBurnUp", true);
        GIANTS_CRUSH = builder.comment("Whatever sinks deep below a gas giant's cloud tops is crushed: crafts lose their blocks, players and creatures are hurt.",
                        "Off, things fall on through it unharmed.")
                .define("giantsCrush", true);
        CRAFTS_CRASH = builder.comment("Crafts that hit anything (ground, water, a rock of the asteroid belt, another craft) faster than the crash speed (10 blocks a second by default:",
                        "crashes section) lose the blocks where they hit, more and deeper the faster, the weakest first; their crew is hurt as by a fall that fast.",
                        "Off, crafts stop whole.")
                .define("craftsCrash", true);
        builder.pop();
        builder.push("suit");
        OXYGEN = builder.comment("Air must be carried everywhere but on Earth: without a space suit (all four pieces, oxygen in its tank) players hold their breath, then are hurt.",
                        "Off, everyone breathes everywhere. Creative and spectator players never need air.")
                .define("oxygen", true);
        SUIT_PROPELLANT = builder.comment("The space suit's thruster pack uses up its propellant (about two minutes of full push; it refills in Earth's air).",
                        "Off, the pack never runs out. In creative it never does.")
                .define("suitPropellant", true);
        OXYGEN_TANK_MINUTES = builder.comment("Minutes of breathing the suit's own oxygen tank holds, and a spare oxygen tank. Titanium tanks hold twice as much, cryogenic four times.",
                        "Tanks filled before a change keep what they hold, up to the new size.")
                .defineInRange("oxygenTankMinutes", 30.0, 5.0, 180.0);
        PROPELLANT_MINUTES = builder.comment("Minutes of full push the suit's thruster pack holds, and a spare propellant tank. Titanium tanks hold twice as much, cryogenic four times, a fusion pack three times that.")
                .defineInRange("propellantMinutes", 2.0, 0.5, 20.0);
        PACK_PUSH = builder.comment("How hard the suit's thruster pack pushes, as a share of Earth's pull (0.2: a fifth, enough to lift off the Moon and Saturn's icy moons).")
                .defineInRange("packPush", 0.2, 0.05, 1.0);
        REFILL_SECONDS = builder.comment("Seconds an empty tank takes to fill in air that can be breathed (Earth's, Thélème's, a sealed room's), whatever its size.")
                .defineInRange("refillSeconds", 60, 5, 1800);
        builder.pop();
        builder.push("breathing");
        NO_AIR_DAMAGE = builder.comment("Hearts lost each second by a player out of breath where there is no air (0: none).")
                .defineInRange("noAirDamage", 1.0, 0.0, 10.0);
        BREATH_SECONDS = builder.comment("Seconds a player can hold their breath where there is no air, before they start to be hurt (Minecraft's own under water is 15).")
                .defineInRange("breathHoldSeconds", 15, 3, 60);
        builder.pop();
        builder.push("crashes");
        CRASH_SPEED = builder.comment("The speed a craft must hit something faster than to break, in blocks a second.")
                .defineInRange("crashSpeed", 10.0, 5.0, 50.0);
        CRASH_SEVERITY = builder.comment("How much of a craft breaks in a crash (1 is normal, 2 twice as deep, 0 nothing breaks but the crew is still hurt).")
                .defineInRange("crashSeverity", 1.0, 0.0, 4.0);
        CRASHES_HURT_CREW = builder.comment("Players aboard a crashing craft are hurt as by a fall that fast. Off, only the craft is.")
                .define("crashesHurtCrew", true);
        builder.pop();
        builder.push("parachutes");
        PARACHUTES_TEAR = builder.comment("Parachutes opened too fast tear away, as in KSP (the drogue past about Mach 2.5, the main past about Mach 0.6). Off, they never tear.")
                .define("parachutesTear", true);
        PARACHUTE_STRENGTH = builder.comment("How much parachutes take before they tear (1 is normal, 2 twice the strain). The RISKY and UNSAFE marks follow.")
                .defineInRange("parachuteStrength", 1.0, 0.5, 5.0);
        PARACHUTE_DRAG = builder.comment("How hard open parachutes slow a craft (1 is normal, 2 twice).")
                .defineInRange("parachuteDrag", 1.0, 0.25, 4.0);
        builder.pop();
        builder.push("engines");
        THRUSTER_POWER = builder.comment("How hard every thruster and solid booster pushes (1 is normal: basic 160, medium 640, heavy 1,920, fusion 4,800).")
                .defineInRange("thrusterPower", 1.0, 0.25, 10.0);
        RCS_POWER = builder.comment("How hard RCS nozzles push (1 is normal). SAS turns the craft with them too.")
                .defineInRange("rcsPower", 1.0, 0.25, 5.0);
        SAS_TURN_SPEED = builder.comment("The fastest SAS turns a craft toward where it holds (1: about 34 degrees a second).")
                .defineInRange("sasTurnSpeed", 1.0, 0.2, 3.0);
        FUEL_NEEDED = builder.comment("Rockets need fuel: thrusters burn liquid hydrogen and liquid oxygen from the tanks on their own stage, RCS nozzles monopropellant, the fusion torch the helium-3 and deuterium loaded into it.",
                        "Off, engines never run out. Solid boosters burn their perchlorate either way.")
                .define("fuelNeeded", true);
        CREATIVE_INFINITE_FUEL = builder.comment("Engines flown by a player in creative never run out. Off, creative pilots burn fuel as everyone does.")
                .define("creativeInfiniteFuel", false);
        FUEL_USE = builder.comment("How fast engines burn their fuel (1 is normal: a basic thruster at full throttle empties a block of fuel tank in about 15 seconds and a block of oxidizer tank in about 27; 0.5 half as fast).")
                .defineInRange("fuelUse", 1.0, 0.1, 10.0);
        builder.pop();
        builder.push("timeWarp");
        MOST_PHYSICS_WARP = builder.comment("The most physics warp anyone can ask for (the whole game run that many times as fast; 1: none).")
                .defineInRange("mostPhysicsWarp", 4, 1, 4);
        MOST_RAILS_WARP = builder.comment("The most on-rails warp anyone can ask for (the worlds' clock run that many times as fast while coasting; OFF: none).")
                .defineEnum("mostRailsWarp", RailsWarp.X100000);
        builder.pop();
        builder.push("power");
        SOLAR_OUTPUT = builder.comment("How much power solar panels make (1 is normal: a panel 20 FE a tick and a tracker 30 facing the noon Sun on Earth).")
                .defineInRange("solarPanelOutput", 1.0, 0.0, 10.0);
        SUNLIGHT_FALLS_OFF = builder.comment("Sunlight is weaker far from the Sun, as it truly is (Mars 43% of Earth's, Jupiter 4%, Saturn 1%; Mercury 4 to 10 times). Off, as strong as at Earth's distance everywhere.")
                .define("sunlightFallsOff", true);
        RAIN_DIMS_PANELS = builder.comment("Rain and thunderstorms dim solar panels. Off, panels work as well in rain.")
                .define("rainDimsPanels", true);
        ELECTROLYSER_FE = builder.comment("Forge Energy the electrolyser uses for each tick of one person's breathing it makes.")
                .defineInRange("electrolyserPower", 20, 1, 200);
        FUSION_OUTPUT = builder.comment("Forge Energy a tick a fusion reactor makes while it burns.")
                .defineInRange("fusionOutput", 640, 10, 10000);
        FUSION_BURN_MINUTES = builder.comment("Minutes a fusion reactor burns on one helium-3 and one deuterium. A change holds from the next pair.")
                .defineInRange("fusionBurnMinutes", 60, 1, 600);
        builder.pop();
        builder.push("oresAndMissions");
        ORE_VEINS = builder.comment("How many veins of each world's own ore there are (1 is normal, 2 twice as many, 0 none). New ground only.")
                .defineInRange("oreVeins", 1.0, 0.0, 4.0);
        ORE_VEIN_SIZE = builder.comment("How big those veins are (1 is normal). New ground only.")
                .defineInRange("oreVeinSize", 1.0, 0.5, 2.0);
        LOST_MISSIONS = builder.comment("How many of the lost missions come (1 all of them, 0.5 half, 0 none). New ground only. Without missions the advanced parts' blueprints can't be found: turn off \"Blueprints needed\" too.")
                .defineInRange("lostMissions", 1.0, 0.0, 1.0);
        GAS_GIANT_CLUSTERS = builder.comment("How many of the floating ore clusters in Jupiter's and Saturn's clouds come (1 all, 0 none). New ground only.")
                .defineInRange("gasGiantClusters", 1.0, 0.0, 1.0);
        builder.pop();
        builder.push("hazards");
        PLAYERS_BURN_IN_AIR = builder.comment("Players and creatures falling fast into a world's air from space catch fire, as crafts heat up.")
                .define("playersBurnInAir", true);
        HEAT_SHIELD_LIFE = builder.comment("How long heat shields last before they burn through (1 is normal, 2 twice as long). They cool as well either way.")
                .defineInRange("heatShieldLife", 1.0, 0.25, 4.0);
        GARGANTUA_DISK_BURNS = builder.comment("Gargantua's disk burns whatever flies into it: crafts lose their blocks, players and creatures are hurt. Past its horizon is lost either way.")
                .define("gargantuaDiskBurns", true);
        PANTAGRUEL_WAVES_HURT = builder.comment("Pantagruel's great waves hurt whoever they catch and tear blocks off crafts. Off, they only carry things along.")
                .define("pantagruelWavesHurt", true);
        builder.pop();
        builder.push("weather");
        DUST_STORMS = builder.comment("Dust storms sweep across Mars. Off, none come by themselves (/duststorm still raises one).")
                .define("marsDustStorms", true);
        DUST_STORM_EVERY = builder.comment("Minutes of play from one Mars dust storm to the next.")
                .defineInRange("dustStormEveryMinutes", 60, 10, 600);
        DUST_STORM_MINUTES = builder.comment("Minutes a Mars dust storm blows.")
                .defineInRange("dustStormMinutes", 5, 1, 30);
        DUST_STORM_SLOWDOWN = builder.comment("How much a Mars dust storm at full strength slows walking, in percent (0: not at all).")
                .defineInRange("dustStormSlowdown", 45, 0, 90);
        DUST_DEVILS = builder.comment("Dust devils whirl across Mars's plains, and shove whoever walks into one.")
                .define("marsDustDevils", true);
        AURORAS = builder.comment("Auroras light Earth's and Mars's night skies now and then. Off, none come by themselves (/aurora still raises one).")
                .define("auroras", true);
        AURORA_EVERY = builder.comment("Minutes of play from one aurora to the next on each world (Mars's halfway between Earth's).")
                .defineInRange("auroraEveryMinutes", 240, 30, 1440);
        builder.pop();
        builder.push("shipGravity");
        GRAVITY_POWER = builder.comment("Forge Energy a Gravity Generator uses each tick it pulls (20: one solar panel facing the noon Sun at Earth). 0: it needs no power.")
                .defineInRange("gravityGeneratorPower", 20, 0, 200);
        GRAVITY_REACH = builder.comment("Blocks a Gravity Generator pulls within where its room is open to space or larger than a room may be (4,096 blocks of space): an open deck, a hangar.")
                .defineInRange("gravityReach", 8, 4, 16);
        GRAVITY_FALLS_HURT = builder.comment("Falls in a Gravity Generator's pull hurt as falls on Earth do (more than three blocks). Off, they never hurt.")
                .define("gravityFallsHurt", true);
        builder.pop();
        SPEC = builder.build();
    }

    private CosmosConfig() {}
}
