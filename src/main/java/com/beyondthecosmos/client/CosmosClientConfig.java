package com.beyondthecosmos.client;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

public final class CosmosClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue SHADER_PACKS_ON_MARS;
    public static final ModConfigSpec.BooleanValue SHADER_PACKS_IN_SPACE;
    public static final ModConfigSpec.BooleanValue SHADER_PACKS_ON_VENUS;
    public static final ModConfigSpec.BooleanValue VENUS_VOLUMETRIC_CLOUDS;
    public static final ModConfigSpec.BooleanValue SPACE_SUNLIGHT;
    public static final ModConfigSpec.BooleanValue BLOCK_PLANETS;
    public static final ModConfigSpec.DoubleValue SUIT_FLIGHT_FEEL;
    public static final ModConfigSpec.BooleanValue GIANT_STORM_CLOUDS, REENTRY_GLOW, SATURN_RING_CHUNKS, FAR_GROUND, SPACE_SUN_SHADOWS;
    public static final ModConfigSpec.DoubleValue ROCKET_HUD_SCALE, SUIT_HUD_SCALE;
    public static final ModConfigSpec.BooleanValue WORLD_INFO_PANEL, KEY_HINTS;
    public static final ModConfigSpec.IntValue LOW_OXYGEN_MINUTES;
    public static final ModConfigSpec.DoubleValue CAMERA_SHAKE, LIGHTNING_FLASHES, STAR_BRIGHTNESS, THROTTLE_SECONDS;
    public static final ModConfigSpec.IntValue SHADOW_REACH, RING_CHUNK_REACH;
    public static final ModConfigSpec.EnumValue<ShadowSharpness> SHADOW_SHARPNESS;
    public static final ModConfigSpec.DoubleValue REENTRY_GLOW_RESOLUTION, CLOUD_QUALITY;
    public static final ModConfigSpec.EnumValue<FarGroundDetail> FAR_GROUND_DETAIL;
    public static final ModConfigSpec.BooleanValue SHOW_AURORAS;
    public static final ModConfigSpec.EnumValue<EvenFrames> EVEN_FRAME_CAP;
    public static final ModConfigSpec.BooleanValue FINE_MOTION_CLOCK;
    public static final ModConfigSpec.DoubleValue LAUNCH_SMOKE;

    public enum ShadowSharpness implements TranslatableEnum {
        LOW(1024), MEDIUM(2048), HIGH(4096);
        public final int size;
        ShadowSharpness(int size) { this.size = size; }
        @Override public Component getTranslatedName() { return Component.translatable("beyondthecosmos.configuration.shadowSharpness." + name().toLowerCase(Locale.ROOT)); }
    }

    public enum FarGroundDetail implements TranslatableEnum {
        FULL(1), HALF(2), QUARTER(4);
        public final int coarser;
        FarGroundDetail(int coarser) { this.coarser = coarser; }
        @Override public Component getTranslatedName() { return Component.translatable("beyondthecosmos.configuration.farGroundDetail." + name().toLowerCase(Locale.ROOT)); }
    }

    public enum EvenFrames implements TranslatableEnum {
        OFF, EVEN, SMOOTHEST;
        @Override public Component getTranslatedName() { return Component.translatable("beyondthecosmos.configuration.evenFrameCap." + name().toLowerCase(Locale.ROOT)); }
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
        builder.push("shaders");
        SHADER_PACKS_ON_MARS = builder.comment(
                        "Keep an Iris shader pack on on Mars. The pack's sun then follows Mars's own day and night, its",
                        "clouds are moved out of sight, and its sky takes Mars's butterscotch colour where the pack uses",
                        "the game's sky colour (Complementary does; BSL does with its Vanilla Sky option). Set false to",
                        "switch the pack off on Mars and see this mod's own Mars sky, Earth in it and the Martian aurora.")
                .define("shaderPacksOnMars", true);
        SHADER_PACKS_IN_SPACE = builder.comment(
                        "Keep an Iris shader pack on in space, on the Moon and on Mercury. Shader packs are written for",
                        "worlds with air: there they draw a daytime sky, clouds and fog, and hide the planets and the Sun.",
                        "So by default the pack is switched off when you go there and back on when you return. (The Beyond",
                        "the Cosmos editions of Complementary Reimagined and BSL draw these worlds and always stay on.)")
                .define("shaderPacksInSpaceAndOnTheMoon", false);
        SHADER_PACKS_ON_VENUS = builder.comment(
                        "Keep an Iris shader pack on on Venus. Packs light a world by a sun they can see and cast its",
                        "shadows; under Venus's clouds there is no sun to see, only a dim, even, orange light. So by",
                        "default the pack is switched off on Venus and back on when you return to Earth or Mars. Kept on,",
                        "its sun follows Venus's own day and night and its sky takes Venus's orange haze, but it still",
                        "casts sharp sunlit shadows. (The Beyond the Cosmos editions of Complementary Reimagined and BSL",
                        "draw Venus's clouded light themselves and always stay on.)")
                .define("shaderPacksOnVenus", false);
        builder.pop();
        builder.push("space");
        SPACE_SUNLIGHT = builder.comment(
                        "Light space as it really is when no shader pack is on: players, blocks and crafts are lit by the Sun",
                        "alone, from where it stands in the sky, with real shadows; the side turned away is black, but for",
                        "lamps and the faint light of a sunlit planet close by. Set false for Minecraft's even light in space.")
                .define("spaceSunlight", true);
        builder.pop();
        builder.push("venus");
        VENUS_VOLUMETRIC_CLOUDS = builder.comment(
                        "Draw Venus's cloud deck (Y 330 to 458) as real 3D clouds: faint undersides overhead from the ground,",
                        "lumps and wisps under its base, thick and thin patches when flying through it, and a sea of sunlit",
                        "cloud tops above it. They take some of the graphics card's time each frame; set false for the plain",
                        "haze and cloud fog instead.")
                .define("venusVolumetricClouds", true);
        builder.pop();
        builder.push("planets");
        BLOCK_PLANETS = builder.comment(
                        "With realistic (round) planets, draw them built of blocks: square columns standing up in terraces,",
                        "their heights the planet's own ground (higher than true seen from far off, true close by), lit and",
                        "shadowed by the Sun. Mars so far. Set false for the smooth photographs instead.")
                .define("blockPlanets", true);
        builder.pop();
        builder.push("suit");
        SUIT_FLIGHT_FEEL = builder.comment(
                        "How much weight the view has while you fly the space suit's pack in space: the mouse's turns ease in and",
                        "glide to a soft stop (settled in about a quarter of a second), and the view banks a few degrees into turns",
                        "and sideways pushes. 1 is normal; 0 turns with the mouse at once and",
                        "never banks; up to 2 for twice as much.")
                .defineInRange("flightFeel", 1.0, 0.0, 2.0);
        builder.pop();
        builder.push("looks");
        GIANT_STORM_CLOUDS = builder.comment("Draw Jupiter's and Saturn's storm decks as real 3D clouds, with their lightning (2.4 to 3 ms a frame inside a deck). Off, the plain haze.")
                .define("giantStormClouds", true);
        REENTRY_GLOW = builder.comment("Draw the glow of plasma round a craft coming in fast through a world's air (about 1.2 ms a frame while it shows).")
                .define("reentryGlow", true);
        SATURN_RING_CHUNKS = builder.comment("Draw Saturn's rings as chunks of ice up close, from pebbles to boulders (0.4 to 0.75 ms a frame). Off, the smooth sheet all the way in.")
                .define("saturnRingChunks", true);
        FAR_GROUND = builder.comment("Draw the ground past your render distance on the airless worlds (the Moon, Mercury, the icy moons...), out to the horizon.")
                .define("farGround", true);
        SPACE_SUN_SHADOWS = builder.comment("The Sun casts shadows in space without a shader pack (about 0.9 ms a frame). Off, everything the Sun faces is lit.")
                .define("spaceSunShadows", true);
        LAUNCH_SMOKE = builder.comment("How much smoke rocket engines make: the clouds, steam and sparks they throw up off the ground, dust on airless worlds, their trail in air (1 is normal, 0 none, 2 twice; the game's Particles setting scales it too).")
                .defineInRange("launchSmoke", 1.0, 0.0, 2.0);
        builder.pop();
        builder.push("hud");
        ROCKET_HUD_SCALE = builder.comment("How big the rocket's brass panel (throttle, speed, height, navball) is drawn (1 is normal).")
                .defineInRange("rocketHudScale", 1.0, 0.5, 1.5);
        SUIT_HUD_SCALE = builder.comment("How big the space suit's gauges (oxygen, propellant) are drawn (1 is normal).")
                .defineInRange("suitHudScale", 1.0, 0.5, 1.5);
        WORLD_INFO_PANEL = builder.comment("Show the panel naming the world you are on or near (the Moon, Mars...), with its gravity and air.")
                .define("worldInfoPanel", true);
        KEY_HINTS = builder.comment("Show the lines on screen telling which keys do what (rocket, suit, map).")
                .define("keyHints", true);
        LOW_OXYGEN_MINUTES = builder.comment("Warn when the suit has this many minutes of oxygen left: the gauge blinks and a message comes (0: never).")
                .defineInRange("lowOxygenWarningMinutes", 3, 0, 30);
        builder.pop();
        builder.push("comfort");
        CAMERA_SHAKE = builder.comment("How much the view shakes coming in through air and in dust devils (1 is normal, 0 none, 2 twice).")
                .defineInRange("cameraShake", 1.0, 0.0, 2.0);
        LIGHTNING_FLASHES = builder.comment("How bright lightning flashes light the sky and clouds on the gas giants, seen from inside or from space (1 is normal, 0 none).")
                .defineInRange("lightningFlashes", 1.0, 0.0, 1.0);
        STAR_BRIGHTNESS = builder.comment("How bright the stars are, in space and in night skies (1 is normal).")
                .defineInRange("starBrightness", 1.0, 0.25, 2.0);
        THROTTLE_SECONDS = builder.comment("Seconds Shift (or Ctrl) takes to move a rocket's throttle from cut to full.")
                .defineInRange("throttleSeconds", 2.0, 0.5, 10.0);
        builder.pop();
        builder.push("quality");
        SHADOW_REACH = builder.comment("How far round you the Sun's shadows in space reach, in blocks. Further spreads the same map wider, so shadows are softer.")
                .defineInRange("spaceShadowReach", 80, 40, 160);
        SHADOW_SHARPNESS = builder.comment("How sharp the Sun's shadows in space are: the size of their map (MEDIUM 2,048 is normal; HIGH 4,096 costs the most).")
                .defineEnum("spaceShadowSharpness", ShadowSharpness.MEDIUM);
        REENTRY_GLOW_RESOLUTION = builder.comment("The re-entry glow's resolution, a share of the screen's (0.5 is normal: half each way). Higher is crisper and costs more.")
                .defineInRange("reentryGlowResolution", 0.5, 0.25, 1.0);
        CLOUD_QUALITY = builder.comment("The 3D clouds' detail on Venus and the gas giants (1 is normal; less takes longer steps through them, for more frames).")
                .defineInRange("cloudQuality", 1.0, 0.5, 1.0);
        RING_CHUNK_REACH = builder.comment("How far out Saturn's ring chunks are drawn, in blocks (past them the smooth sheet).")
                .defineInRange("saturnRingChunkReach", 1800, 600, 1800);
        FAR_GROUND_DETAIL = builder.comment("How fine the far ground is: FULL is normal; HALF and QUARTER draw it in cells twice and four times as big, in fewer rings, still out to the horizon.")
                .defineEnum("farGroundDetail", FarGroundDetail.FULL);
        SHOW_AURORAS = builder.comment("Draw auroras in Earth's and Mars's night skies when they come.")
                .define("showAuroras", true);
        builder.pop();
        builder.push("frames");
        EVEN_FRAME_CAP = builder.comment(
                        "Hold Max Framerate to its exact time every frame (Windows). Minecraft's own cap wakes late on Windows: at",
                        "240 a third of its frames come a millisecond or more late. EVEN starts every frame on time, with no more",
                        "delay than Minecraft's own. SMOOTHEST also hands every frame to the card on time, so motion and what is",
                        "shown keep in step, for up to a frame more delay between the mouse and the screen (about 2.5 ms at 240,",
                        "5 at 144). Either sleeps on Windows' high-resolution timer and spins the last half millisecond, about a",
                        "tenth of one processor core at 240. Minecraft's own cap is kept with VSync on, in menus, and while the",
                        "window is not focused or is minimized (at Unlimited there is none). OFF: Minecraft's own always.")
                .defineEnum("evenFrameCap", EvenFrames.SMOOTHEST);
        FINE_MOTION_CLOCK = builder.comment(
                        "Move the game on by each frame's own time, to the nanosecond. Minecraft counts a frame's time in whole",
                        "milliseconds, so at 240 frames a second five frames move the world 4 ms and the sixth 5 (a quarter more),",
                        "however evenly the frames come: everything moving (walking, mobs, crafts) judders by a millisecond's",
                        "worth, most of all fast crafts (5 blocks a frame at 5,000 blocks a second). With the even frame cap at",
                        "SMOOTHEST each frame is drawn as the game stands when it is shown. It costs nothing. Set false for",
                        "Minecraft's whole milliseconds.")
                .define("fineMotionClock", true);
        builder.pop();
        SPEC = builder.build();
    }

    private CosmosClientConfig() {}
}
