package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.EvenFrameCap;
import com.beyondthecosmos.client.FineMotionClock;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.client.rocketry.LaunchSmoke;
import com.beyondthecosmos.client.rocketry.ReentryEffects;
import com.beyondthecosmos.client.rocketry.ReentryFeel;
import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.rocketry.RocketHud;
import com.beyondthecosmos.client.space.AuroraRenderer;
import com.beyondthecosmos.client.space.FarGround;
import com.beyondthecosmos.client.space.JupiterClouds;
import com.beyondthecosmos.client.space.JupiterLightning;
import com.beyondthecosmos.client.space.MarsDustDevils;
import com.beyondthecosmos.client.space.SaturnRings;
import com.beyondthecosmos.client.space.SpaceNavigationHud;
import com.beyondthecosmos.client.space.SpaceSkyRenderer;
import com.beyondthecosmos.client.space.SpaceSunShadows;
import com.beyondthecosmos.client.space.SpaceSunlight;
import com.beyondthecosmos.client.space.VenusVolumetricClouds;
import com.beyondthecosmos.client.suit.SuitHud;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.suit.SuitContent;
import com.beyondthecosmos.world.Auroras;
import com.beyondthecosmos.world.MarsGeography;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.ModConfigSpec;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
final class ConfigSmoke {
    private record Page(String path, Runnable open) {}
    private static final List<Page> PAGES = new ArrayList<>();
    private static final List<String> SEEN = new ArrayList<>();
    private static int step = -1, ticks, pictures, scrolled;
    private static Page page;
    private static long shownAt;
    private static boolean tooltipDone;
    private static volatile StringWidget tooltipOf;

    @SubscribeEvent
    static void drawTooltip(ScreenEvent.Render.Post event) {
        var label = tooltipOf;
        var tip = label == null ? null : label.getTooltip();
        if (tip != null) event.getGuiGraphics().renderTooltip(Minecraft.getInstance().font, tip.toCharSequence(Minecraft.getInstance()), label.getX() + 12, label.getY() + 12);
    }

    static boolean tick(Minecraft game) {
        ticks++;
        switch (step) {
            case -1 -> {
                var container = ModList.get().getModContainerById(BeyondTheCosmos.MOD_ID).orElseThrow();
                var factory = container.getCustomExtension(IConfigScreenFactory.class);
                CosmosClientSmoke.require(factory.isPresent(), "Beyond the Cosmos must have a config screen");
                PAGES.clear();
                SEEN.clear();
                PAGES.add(new Page("settings", () -> game.setScreen(factory.get().createScreen(container, null))));
                step = 0;
                ticks = 0;
            }
            case 0 -> {
                if (PAGES.isEmpty()) {
                    game.setScreen(null);
                    System.out.println("COSMOS_SMOKE: config pages seen (" + SEEN.size() + "): " + String.join(", ", SEEN));
                    CosmosClientSmoke.require(SEEN.size() >= 6, "Every page of the settings must have been seen: " + SEEN);
                    step = 1;
                    ticks = 0;
                    break;
                }
                page = PAGES.remove(0);
                page.open().run();
                CosmosClientSmoke.require(game.screen != null, "The settings page " + page.path() + " must open");
                SEEN.add(page.path());
                shownAt = CosmosClientSmoke.framesDrawn();
                scrolled = 0;
                tooltipDone = false;
                tooltipOf = null;
                step = 10;
                ticks = 0;
            }
            case 10 -> {
                if (ticks < 3 || CosmosClientSmoke.framesDrawn() < shownAt + 4) break;
                Screen screen = game.screen;
                CosmosClientSmoke.require(screen != null, "The settings page " + page.path() + " must still be open");
                picture(game, page.path() + (tooltipOf != null ? "-tooltip" : scrolled > 0 ? "-" + (scrolled + 1) : ""));
                var list = list(screen);
                if (tooltipOf != null) {
                    tooltipOf = null;
                    tooltipDone = true;
                } else if (list != null && list.getScrollAmount() < list.getMaxScroll()) {
                    list.setScrollAmount(Math.min(list.getMaxScroll(), list.getScrollAmount() + Math.max(25, list.getHeight() - 25)));
                    scrolled++;
                    shownAt = CosmosClientSmoke.framesDrawn();
                    ticks = 0;
                    break;
                }
                if (!tooltipDone && list != null && firstTooltip(list)) {
                    list.setScrollAmount(0);
                    shownAt = CosmosClientSmoke.framesDrawn();
                    ticks = 0;
                    break;
                }
                if (list != null) {
                    list.setScrollAmount(0);
                    PAGES.addAll(0, sections(list, page.path()));
                }
                step = 0;
                ticks = 0;
            }
            case 1 -> {
                System.out.println("COSMOS_SMOKE: config pictures taken: " + pictures);
                step = 2;
                effect = 0;
                et = 0;
                phase = 0;
            }
            case 2 -> {
                if (effects(game)) {
                    step = -1;
                    return true;
                }
            }
            default -> throw new IllegalStateException("config step " + step);
        }
        return false;
    }

    private static AbstractSelectionList<?> list(Screen screen) {
        for (GuiEventListener child : screen.children()) if (child instanceof AbstractSelectionList<?> list) return list;
        return null;
    }
    private static List<List<? extends GuiEventListener>> rows(AbstractSelectionList<?> list) {
        List<List<? extends GuiEventListener>> rows = new ArrayList<>();
        for (Object row : list.children()) if (row instanceof ContainerEventHandler entry) rows.add(entry.children());
        return rows;
    }
    private static List<Page> sections(AbstractSelectionList<?> list, String path) {
        List<Page> found = new ArrayList<>();
        for (var row : rows(list)) {
            String name = null;
            Button button = null;
            for (GuiEventListener widget : row) {
                if (widget instanceof StringWidget label && name == null) name = label.getMessage().getString();
                if (widget instanceof Button b && button == null) button = b;
            }
            if (button == null) continue;
            Button press = button;
            if (!press.active) {
                System.out.println("COSMOS_SMOKE: config: '" + press.getMessage().getString() + "' on " + path + " cannot be opened here");
                continue;
            }
            found.add(new Page(path + "-" + slug(name != null ? name : press.getMessage().getString()), press::onPress));
        }
        return found;
    }
    private static boolean firstTooltip(AbstractSelectionList<?> list) {
        for (var row : rows(list)) {
            if (row.size() < 2 || !(row.get(0) instanceof StringWidget label) || !(row.get(1) instanceof AbstractWidget value) || value instanceof Button) continue;
            if (label.getTooltip() == null) continue;
            tooltipOf = label;
            return true;
        }
        return false;
    }
    private static void picture(Minecraft game, String path) {
        String file = String.format(Locale.ROOT, "config-%02d-%s.png", ++pictures, path);
        Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {
            CosmosClientSmoke.CAPTURES.incrementAndGet();
            System.out.println("COSMOS_SMOKE: captured " + file);
        });
    }
    private static String slug(String name) {
        String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return s.length() > 40 ? s.substring(0, 40) : s;
    }

    private static final String[] EFFECTS = {"numbers", "suit gauges", "map keys", "the Moon", "space", "Saturn's rings", "Jupiter", "Venus", "auroras", "home"};
    private static int effect, et, phase, since;
    private static long mark;
    private static int count;
    private static final double[] seen = new double[12];
    private static volatile long dayBefore = -1;
    private static final Map<ModConfigSpec.ConfigValue<?>, Object> WAS = new LinkedHashMap<>();
    private static String shotFile;
    private static volatile boolean shotWritten;
    private static boolean shotAsked;
    private static long shotFrom;

    private static boolean effects(Minecraft game) {
        CosmosClientSmoke.done();
        et++;
        if (et == 1 && effect == 1 && ShaderPacks.inUse()) {
            say("a shader pack is on: the checks in the game are left to runs without one");
            effect = EFFECTS.length - 1;
        }
        boolean done = switch (effect) {
            case 0 -> numbers(game);
            case 1 -> suitGauges(game);
            case 2 -> mapKeys(game);
            case 3 -> moon(game);
            case 4 -> space(game);
            case 5 -> rings(game);
            case 6 -> jupiter(game);
            case 7 -> venus(game);
            case 8 -> auroras(game);
            default -> home();
        };
        if (!done) return false;
        putBack();
        say(EFFECTS[effect] + ": done in " + et + " ticks");
        effect++;
        et = 0;
        phase = 0;
        since = 0;
        mark = CosmosClientSmoke.framesDrawn();
        if (effect < EFFECTS.length) return false;
        say("every setting of this game checked took effect");
        return true;
    }

    private static boolean numbers(Minecraft game) {
        close(SuitHud.scale(), 1, "The suit's gauges must be drawn as made");
        set(CosmosClientConfig.SUIT_HUD_SCALE, 1.5);
        close(SuitHud.scale(), 1.5, "At hud.suitHudScale 1.5 the gauges must be drawn half as big again");
        CosmosClientSmoke.require(SuitHud.lowOxygen() == 3 * 1_200, "As made the low-oxygen warning must come at 3 minutes left: " + SuitHud.lowOxygen());
        set(CosmosClientConfig.LOW_OXYGEN_MINUTES, 10);
        CosmosClientSmoke.require(SuitHud.lowOxygen() == 12_000, "At 10 minutes it must come at 12,000 ticks of oxygen left: " + SuitHud.lowOxygen());
        set(CosmosClientConfig.LOW_OXYGEN_MINUTES, 0);
        CosmosClientSmoke.require(SuitHud.lowOxygen() == 0, "At 0 it must never come: " + SuitHud.lowOxygen());
        close(RocketHud.scaleFor(10_000), 1, "The rocket's panel must be drawn as made");
        close(RocketHud.scaleFor(426), Math.min(1, 420.0 / RocketHud.width()), "... and drawn smaller, frame and all, on a screen too narrow for it");
        set(CosmosClientConfig.ROCKET_HUD_SCALE, 1.5);
        close(RocketHud.scaleFor(10_000), 1.5, "At hud.rocketHudScale 1.5 the panel must be drawn half as big again on a wide screen");
        close(RocketHud.scaleFor(500), 496.0 / RocketHud.width(), "... and no wider than a narrow screen");
        close(RocketHud.scaleFor(426), Math.min(1, 420.0 / RocketHud.width()), "... nor on a screen too narrow for it as made");
        set(CosmosClientConfig.ROCKET_HUD_SCALE, 0.5);
        close(RocketHud.scaleFor(10_000), 0.5, "At 0.5 it must be drawn half as big");
        CosmosClientSmoke.require(RocketHud.keyHints(), "The keys must be shown as made");
        set(CosmosClientConfig.KEY_HINTS, false);
        CosmosClientSmoke.require(!RocketHud.keyHints(), "With hud.keyHints off the rocket's keys must not be shown");
        CosmosClientSmoke.require(RocketControlClient.throttleRate() == 0.025f, "As made the throttle must go from cut to full in 2 seconds: " + RocketControlClient.throttleRate());
        set(CosmosClientConfig.THROTTLE_SECONDS, 5.0);
        close(RocketControlClient.throttleRate(), 0.01, "At comfort.throttleSeconds 5 it must move a hundredth a tick");
        close(JupiterLightning.flashes(), 1, "Lightning must light the clouds as made");
        set(CosmosClientConfig.LIGHTNING_FLASHES, 0.0);
        close(JupiterLightning.flashes(), 0, "With comfort.lightningFlashes 0 its flashes must light nothing");
        close(SpaceSkyRenderer.starGain(), 1, "The stars must be as bright as made");
        set(CosmosClientConfig.STAR_BRIGHTNESS, 2.0);
        close(SpaceSkyRenderer.starGain(), 2, "At comfort.starBrightness 2 they must be twice as bright");
        close(SaturnRings.chunksReach(), SaturnRings.CHUNKS_REACH, "Saturn's ring chunks must reach as far as made");
        set(CosmosClientConfig.RING_CHUNK_REACH, 600);
        close(SaturnRings.chunksReach(), 600, "At quality.saturnRingChunkReach 600 they must reach 600 blocks");
        set(CosmosClientConfig.SATURN_RING_CHUNKS, false);
        close(SaturnRings.chunksReach(), 0, "With looks.saturnRingChunks off there must be none");
        CosmosClientSmoke.require(FarGround.on(), "The far ground must be on as made");
        set(CosmosClientConfig.FAR_GROUND, false);
        CosmosClientSmoke.require(!FarGround.on(), "With looks.farGround off it must be off");
        CosmosClientSmoke.require(AuroraRenderer.shown(), "Auroras must be shown as made");
        set(CosmosClientConfig.SHOW_AURORAS, false);
        CosmosClientSmoke.require(!AuroraRenderer.shown(), "With quality.showAuroras off none must be shown");
        var evenAsMade = CosmosClientConfig.EVEN_FRAME_CAP.getDefault();
        CosmosClientSmoke.require(EvenFrameCap.switchedOn() == (evenAsMade != CosmosClientConfig.EvenFrames.OFF)
                && EvenFrameCap.holdsSwap() == (evenAsMade == CosmosClientConfig.EvenFrames.SMOOTHEST),
                "The even frame cap must be as made (" + evenAsMade + "): on " + EvenFrameCap.switchedOn() + ", holding the swap " + EvenFrameCap.holdsSwap());
        for (var way : CosmosClientConfig.EvenFrames.values()) {
            set(CosmosClientConfig.EVEN_FRAME_CAP, way);
            CosmosClientSmoke.require(EvenFrameCap.switchedOn() == (way != CosmosClientConfig.EvenFrames.OFF), "With frames.evenFrameCap " + way + " it must be " + (way == CosmosClientConfig.EvenFrames.OFF ? "off" : "on"));
            CosmosClientSmoke.require(EvenFrameCap.holdsSwap() == (way == CosmosClientConfig.EvenFrames.SMOOTHEST), "With frames.evenFrameCap " + way + " it must " + (way == CosmosClientConfig.EvenFrames.SMOOTHEST ? "" : "not ") + "hold the swap");
        }
        boolean fineAsMade = CosmosClientConfig.FINE_MOTION_CLOCK.getDefault();
        CosmosClientSmoke.require(FineMotionClock.on() == fineAsMade && FineMotionClock.way() == (fineAsMade ? FineMotionClock.Way.SHOWN : FineMotionClock.Way.WHOLE_MS),
                "The fine motion clock must be as made (" + fineAsMade + "): going by " + FineMotionClock.way());
        set(CosmosClientConfig.FINE_MOTION_CLOCK, false);
        CosmosClientSmoke.require(!FineMotionClock.on() && FineMotionClock.way() == FineMotionClock.Way.WHOLE_MS, "With frames.fineMotionClock off frames must go by whole milliseconds: " + FineMotionClock.way());
        set(CosmosClientConfig.FINE_MOTION_CLOCK, true);
        CosmosClientSmoke.require(FineMotionClock.on() && FineMotionClock.way() == FineMotionClock.Way.SHOWN, "With frames.fineMotionClock on frames must go by the clock to the nanosecond: " + FineMotionClock.way());
        CosmosClientSmoke.require(ReentryEffects.glowShown(), "The re-entry glow must be drawn as made");
        size(ReentryEffects.glowSize(1920, 1080), 960, 540, "As made the glow must be drawn at half the picture's size each way");
        set(CosmosClientConfig.REENTRY_GLOW_RESOLUTION, 1.0);
        size(ReentryEffects.glowSize(1920, 1080), 1920, 1080, "At quality.reentryGlowResolution 1 at the picture's own size");
        set(CosmosClientConfig.REENTRY_GLOW_RESOLUTION, 0.25);
        size(ReentryEffects.glowSize(1920, 1080), 480, 270, "At 0.25 at a quarter of it each way");
        set(CosmosClientConfig.REENTRY_GLOW, false);
        CosmosClientSmoke.require(!ReentryEffects.glowShown(), "With looks.reentryGlow off it must not be drawn");
        float smoke = LaunchSmoke.amount();
        CosmosClientSmoke.require(smoke > 0, "Engines must make launch smoke as made: " + smoke);
        set(CosmosClientConfig.LAUNCH_SMOKE, 2.0);
        close(LaunchSmoke.amount(), 2 * smoke, "At looks.launchSmoke 2 they must make twice as much");
        set(CosmosClientConfig.LAUNCH_SMOKE, 0.0);
        close(LaunchSmoke.amount(), 0, "At 0 they must make none");
        close(ReentryFeel.degrees(1), 0.9, "Coming in at full shake the view must swing 0.9 degrees as made");
        close(MarsDustDevils.buffet(1), 1.6, "Inside a dust devil it must be buffeted 1.6 degrees as made");
        set(CosmosClientConfig.CAMERA_SHAKE, 2.0);
        close(ReentryFeel.degrees(1), 1.8, "At comfort.cameraShake 2 it must swing twice as far");
        close(MarsDustDevils.buffet(1), 3.2, "... and be buffeted twice as hard");
        set(CosmosClientConfig.CAMERA_SHAKE, 0.0);
        close(ReentryFeel.degrees(1), 0, "At 0 it must not swing");
        close(MarsDustDevils.buffet(1), 0, "... nor be buffeted");
        boolean wasOn = CosmosConfig.get(CosmosConfig.DUST_DEVILS);
        int blowing = devils(game);
        set(CosmosConfig.DUST_DEVILS, false);
        int without = devils(game);
        Vec3 plains = devilsSpot();
        say(String.format(Locale.ROOT, "numbers: dust devils within 3,000 blocks of where the Mars smoke watches them (%.0f, %.0f, its ground %s) at four moments: %d (weather.marsDustDevils %s); with it off %d",
                plains.x, plains.z, MarsGeography.at(plains.x, plains.z).region(), blowing, wasOn ? "on" : "off", without));
        CosmosClientSmoke.require(blowing > 0, "Dust devils must blow on Mars as made: " + blowing);
        CosmosClientSmoke.require(without == 0, "With weather.marsDustDevils off none must blow: " + without);
        return true;
    }
    private static Vec3 devilsSpot() { return MarsGameTests.surfaceAt(42, 118); }
    private static int devils(Minecraft game) {
        int devils = 0;
        double time = game.level.getGameTime();
        Vec3 plains = devilsSpot();
        for (int k = 0; k < 4; k++) devils += MarsDustDevils.around(plains.x, plains.z, time + k * 6_000.0, 3_000).size();
        return devils;
    }

    private static boolean suitGauges(Minecraft game) {
        if (et == 1) CosmosClientSmoke.server(player -> {
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(SuitContent.HELMET.get()));
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(SuitContent.TORSO.get()));
            player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(SuitContent.LEGS.get()));
            player.setItemSlot(EquipmentSlot.FEET, new ItemStack(SuitContent.BOOTS.get()));
        });
        CosmosClientSmoke.require(et < 900, "suit gauges: stuck at picture " + phase);
        if (et < 30) return false;
        if (phase < 2) {
            double size = phase == 0 ? 1.5 : 0.5;
            set(CosmosClientConfig.SUIT_HUD_SCALE, size);
            BufferedImage image = picture(game, "config-effect-suit-gauges-" + (phase == 0 ? "1.5" : "0.5") + ".png", true);
            if (image == null) return false;
            int[] at = SuitHud.bounds();
            CosmosClientSmoke.require(at != null, "The suit's gauges must show while the torso is worn");
            double gui = game.getWindow().getGuiScale();
            int level = pixel(image, (at[0] + 24.5 * size) * gui, (at[1] + 8.5 * size) * gui);
            int rim = pixel(image, (at[0] + 1.5 * size) * gui, (at[1] + 12.5 * size) * gui);
            say(String.format(Locale.ROOT, "suit gauges at %.1f: %d by %d at %d, %d (GUI); the oxygen's level drawn %06X (5FC8E8 wanted), the brass %06X (DDAE4E)",
                    size, at[2], at[3], at[0], at[1], level & 0xFFFFFF, rim & 0xFFFFFF));
            CosmosClientSmoke.require(at[2] == Math.round(116 * size) && at[3] == Math.round(36 * size), "At hud.suitHudScale " + size + " the gauges must be " + size + " times as big: " + at[2] + " by " + at[3]);
            CosmosClientSmoke.require(near(level, 0x5FC8E8, 24), "At " + size + " the oxygen's level must be drawn where that size puts it: " + Integer.toHexString(level & 0xFFFFFF));
            CosmosClientSmoke.require(near(rim, 0xDDAE4E, 24), "At " + size + " the brass frame must be drawn where that size puts it: " + Integer.toHexString(rim & 0xFFFFFF));
            phase++;
            return false;
        }
        CosmosClientSmoke.server(player -> {
            for (var slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) player.setItemSlot(slot, ItemStack.EMPTY);
        });
        return true;
    }

    private static boolean mapKeys(Minecraft game) {
        if (et == 1) game.setScreen(new OrbitMapScreen());
        CosmosClientSmoke.require(et < 900, "map keys: stuck at picture " + phase);
        if (et < 20) return false;
        if (phase < 2) {
            if (phase == 1) set(CosmosClientConfig.KEY_HINTS, false);
            BufferedImage image = picture(game, "config-effect-map-keys-" + (phase == 0 ? "on" : "off") + ".png", true);
            if (image == null) return false;
            seen[phase] = OrbitMapScreen.helpShown().size();
            phase++;
            return false;
        }
        game.setScreen(null);
        say(String.format(Locale.ROOT, "map keys: %.0f lines of the keys at the map's top left with hud.keyHints on, %.0f with it off", seen[0], seen[1]));
        CosmosClientSmoke.require(seen[0] >= 1, "The keys (or the line saying how to see them) must be written at the map's top left as made: " + seen[0] + " lines");
        CosmosClientSmoke.require(seen[1] == 0, "With hud.keyHints off they must not be: " + seen[1] + " lines");
        return true;
    }

    private static boolean moon(Minecraft game) {
        if (et == 1) command("cosmos tp moon");
        CosmosClientSmoke.require(et < 2400, "the Moon: stuck at phase " + phase + " (in " + (game.level == null ? "no world" : game.level.dimension().location())
                + ", the far ground's rings " + FarGround.ringsReady() + " of " + FarGround.rings() + ")");
        switch (phase) {
            case 0 -> {
                boolean there = et > 40 && CosmosClientSmoke.ready(CelestialBodies.MOON_DIMENSION);
                if (there && since == 0) since = et;
                if (there && FarGround.rings() > 0 && (FarGround.ringsReady() == FarGround.rings() || et > since + 200)) next();
            }
            case 1 -> {
                if (!framesSince(4)) return false;
                seen[0] = SpaceNavigationHud.panelRight();
                set(CosmosClientConfig.WORLD_INFO_PANEL, false);
                next();
            }
            case 2 -> {
                if (!framesSince(4)) return false;
                seen[1] = SpaceNavigationHud.panelRight();
                putBack();
                count = FarGround.framesDrawn();
                next();
            }
            case 3 -> {
                if (!framesSince(10)) return false;
                seen[2] = FarGround.framesDrawn() - count;
                set(CosmosClientConfig.FAR_GROUND, false);
                next();
            }
            case 4 -> {
                if (!framesSince(2)) return false;
                count = FarGround.framesDrawn();
                next();
            }
            case 5 -> {
                if (!framesSince(10)) return false;
                seen[3] = FarGround.framesDrawn() - count;
                putBack();
                seen[4] = FarGround.rings();
                set(CosmosClientConfig.FAR_GROUND_DETAIL, CosmosClientConfig.FarGroundDetail.HALF);
                next();
            }
            case 6 -> {
                if (et < since + 3) return false;
                seen[5] = FarGround.rings();
                set(CosmosClientConfig.FAR_GROUND_DETAIL, CosmosClientConfig.FarGroundDetail.QUARTER);
                next();
            }
            case 7 -> {
                if (et < since + 3) return false;
                seen[6] = FarGround.rings();
                putBack();
                say(String.format(Locale.ROOT, "the Moon: the panel naming the world reaching %.0f across with hud.worldInfoPanel on, %.0f with it off; the far ground drawn in %.0f of 10 frames, "
                        + "%.0f with looks.farGround off; its rings %.0f at full detail, %.0f at half, %.0f at a quarter", seen[0], seen[1], seen[2], seen[3], seen[4], seen[5], seen[6]));
                CosmosClientSmoke.require(seen[0] > 0, "On the Moon the panel naming it must show as made");
                CosmosClientSmoke.require(seen[1] == 0, "With hud.worldInfoPanel off it must not");
                CosmosClientSmoke.require(seen[2] >= 5, "The far ground must be drawn as made: " + seen[2] + " frames of 10");
                CosmosClientSmoke.require(seen[3] == 0, "With looks.farGround off it must not be: " + seen[3] + " frames of 10");
                CosmosClientSmoke.require(seen[6] < seen[4] && seen[5] <= seen[4] && seen[6] <= seen[5], "At a lower quality.farGroundDetail the far ground must take fewer rings to the same reach: "
                        + seen[4] + ", " + seen[5] + ", " + seen[6]);
                return true;
            }
            default -> throw new IllegalStateException("the Moon: phase " + phase);
        }
        return false;
    }

    private static boolean space(Minecraft game) {
        if (et == 1) CosmosClientSmoke.server(player -> {
            long time = player.level().getGameTime();
            var earth = CelestialBodies.EARTH;
            Vec3 centre = earth.center(time), side = JupiterSmoke.across(CelestialBodies.sunPosition(time).subtract(centre).normalize());
            Vec3 eye = centre.add(side.scale(earth.halfSize() * 20));
            CosmosClientSmoke.lookTrue(player, eye, eye.add(side.scale(1000)));
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        CosmosClientSmoke.require(et < 2400, "space: stuck at phase " + phase + " (shadows ready " + SpaceSunShadows.readyNow() + ")");
        double made = 2.0 * 80 / 2048;
        switch (phase) {
            case 0 -> {
                if (et > 60 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) {
                    if (!SpaceSunlight.on()) { say("space: its own light is off here: its shadows are not looked at"); phase = 7; }
                    else if (SpaceSunShadows.readyNow()) next();
                }
            }
            case 1 -> {
                if (!framesSince(3)) return false;
                seen[0] = SpaceSunShadows.texelBlocks();
                set(CosmosClientConfig.SHADOW_SHARPNESS, CosmosClientConfig.ShadowSharpness.HIGH);
                next();
            }
            case 2 -> {
                if (!framesSince(3)) return false;
                seen[1] = SpaceSunShadows.texelBlocks();
                set(CosmosClientConfig.SHADOW_REACH, 40);
                next();
            }
            case 3 -> {
                if (!framesSince(3)) return false;
                seen[2] = SpaceSunShadows.texelBlocks();
                set(CosmosClientConfig.SHADOW_SHARPNESS, CosmosClientConfig.ShadowSharpness.LOW);
                set(CosmosClientConfig.SHADOW_REACH, 160);
                next();
            }
            case 4 -> {
                if (!framesSince(3)) return false;
                seen[3] = SpaceSunShadows.texelBlocks();
                putBack();
                set(CosmosClientConfig.SPACE_SUN_SHADOWS, false);
                next();
            }
            case 5 -> {
                if (!framesSince(3)) return false;
                seen[4] = SpaceSunShadows.readyNow() ? 1 : 0;
                seen[5] = SpaceSunlight.shadowTexture();
                putBack();
                next();
            }
            case 6 -> {
                if (!framesSince(3)) return false;
                say(String.format(Locale.ROOT, "space: a texel of the Sun's shadow map %.5f blocks as made (%.5f wanted), %.5f at HIGH sharpness, %.5f at HIGH and 40 blocks' reach, %.5f at LOW and 160; "
                        + "with looks.spaceSunShadows off the map ready %s (its texture %.0f), on again %s", seen[0], made, seen[1], seen[2], seen[3], seen[4] > 0, seen[5], SpaceSunShadows.readyNow()));
                close(seen[0], made, "As made a texel of the shadow map must be 160 blocks over 2,048");
                close(seen[1], made / 2, "At HIGH sharpness the map must be twice as fine");
                close(seen[2], made / 4, "At HIGH and 40 blocks' reach four times as fine");
                close(seen[3], made * 4, "At LOW and 160 blocks' reach four times as coarse (half the map's size, twice its reach)");
                CosmosClientSmoke.require(seen[4] == 0 && seen[5] == -1, "With looks.spaceSunShadows off no shadow map must be drawn or read");
                CosmosClientSmoke.require(SpaceSunShadows.readyNow(), "On again the shadows must come back");
                phase = 7;
            }
            case 7, 8 -> {
                boolean dim = phase == 7;
                set(CosmosClientConfig.STAR_BRIGHTNESS, dim ? 0.25 : 2.0);
                BufferedImage image = picture(game, "config-effect-stars-" + (dim ? "0.25" : "2") + ".png", false);
                if (image == null) return false;
                double[] light = starLight(image);
                seen[dim ? 6 : 8] = light[0];
                seen[dim ? 7 : 9] = light[1];
                phase++;
            }
            case 9 -> {
                say(String.format(Locale.ROOT, "space: the stars at comfort.starBrightness 0.25: brightness %.3f on the whole, %.0f pixels over 40; at 2: %.3f, %.0f pixels",
                        seen[6], seen[7], seen[8], seen[9]));
                CosmosClientSmoke.require(seen[8] > seen[6] * 1.2 && seen[9] > seen[7], "At comfort.starBrightness 2 the stars must be brighter than at 0.25: " + seen[8] + " against " + seen[6]
                        + ", " + seen[9] + " bright pixels against " + seen[7]);
                return true;
            }
            default -> throw new IllegalStateException("space: phase " + phase);
        }
        return false;
    }
    private static double[] starLight(BufferedImage image) {
        double sum = 0;
        int bright = 0;
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            int rgb = image.getRGB(x, y);
            double v = ((rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255)) / 3.0;
            sum += v;
            if (v > 40) bright++;
        }
        return new double[] {sum / ((double) image.getWidth() * image.getHeight()), bright};
    }

    private static boolean rings(Minecraft game) {
        if (et == 1) {
            Vec3 drawn = JupiterSmoke.drawnSun(game);
            CosmosClientSmoke.server(player -> {
                var saturn = CelestialBodies.SATURN;
                long time = player.level().getGameTime();
                Vec3 center = saturn.center(time), axis = saturn.spinAxis(), sun = JupiterSmoke.sunFrom(drawn, center, time);
                Vec3 out = ringWay(saturn, sun, time);
                double lit = sun.dot(axis) >= 0 ? 1 : -1;
                Vec3 at = center.add(out.scale(1.75 * saturn.halfSize())).add(axis.scale(lit * 1_000));
                Vec3 along = axis.cross(out).normalize();
                CosmosClientSmoke.lookTrue(player, at, at.add(along.scale(1000)).add(out.scale(300)).subtract(axis.scale(lit * 600)));
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            });
        }
        CosmosClientSmoke.require(et < 2400, "Saturn's rings: stuck at phase " + phase + " (rings drawn " + SaturnRings.drawn() + ", their chunks " + SaturnRings.chunksDrawn() + ")");
        switch (phase) {
            case 0 -> {
                if (et > 80 && CosmosClientSmoke.ready(CelestialBodies.SPACE) && SaturnRings.chunksDrawn()) next();
            }
            case 1 -> {
                if (!framesSince(3)) return false;
                seen[0] = SaturnRings.chunksDrawn() ? 1 : 0;
                set(CosmosClientConfig.RING_CHUNK_REACH, 600);
                next();
            }
            case 2 -> {
                if (!framesSince(4)) return false;
                seen[1] = SaturnRings.chunksDrawn() ? 1 : 0;
                seen[2] = SaturnRings.drawn() ? 1 : 0;
                putBack();
                set(CosmosClientConfig.SATURN_RING_CHUNKS, false);
                next();
            }
            case 3 -> {
                if (!framesSince(4)) return false;
                seen[3] = SaturnRings.chunksDrawn() ? 1 : 0;
                putBack();
                next();
            }
            case 4 -> {
                if (!framesSince(4)) return false;
                seen[4] = SaturnRings.chunksDrawn() ? 1 : 0;
                say(String.format(Locale.ROOT, "Saturn's rings, 1,000 blocks over them: their chunks drawn %s as made, %s with quality.saturnRingChunkReach 600 (the rings %s), %s with looks.saturnRingChunks off, %s on again",
                        seen[0] > 0, seen[1] > 0, seen[2] > 0 ? "still drawn" : "gone", seen[3] > 0, seen[4] > 0));
                CosmosClientSmoke.require(seen[0] > 0, "1,000 blocks over Saturn's rings their chunks must be drawn as made");
                CosmosClientSmoke.require(seen[1] == 0 && seen[2] > 0, "With their reach 600 blocks they must not be (the rings still drawn)");
                CosmosClientSmoke.require(seen[3] == 0, "With looks.saturnRingChunks off they must not be");
                CosmosClientSmoke.require(seen[4] > 0, "On again they must come back");
                return true;
            }
            default -> throw new IllegalStateException("Saturn's rings: phase " + phase);
        }
        return false;
    }
    private static Vec3 ringWay(CelestialBody saturn, Vec3 toward, long time) {
        Vec3 axis = saturn.spinAxis();
        if (PlanetShape.round()) return toward.subtract(axis.scale(toward.dot(axis))).normalize();
        Vec3 own = saturn.toBodyDirection(toward, time);
        Vec3 face = Math.abs(own.x) >= Math.abs(own.z) ? new Vec3(Math.signum(own.x), 0, 0) : new Vec3(0, 0, Math.signum(own.z));
        return saturn.toSpaceDirection(face, time).normalize();
    }

    private static boolean jupiter(Minecraft game) {
        if (et == 1) CosmosClientSmoke.server(player -> {
            player.teleportTo(player.server.getLevel(CelestialBodies.JUPITER_DIMENSION), 0.5, 136, 0.5, 0, 0);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        CosmosClientSmoke.require(et < 2400, "Jupiter: stuck at phase " + phase + " (its decks drawable " + JupiterClouds.active() + ")");
        switch (phase) {
            case 0 -> {
                if (et > 60 && CosmosClientSmoke.ready(CelestialBodies.JUPITER_DIMENSION) && JupiterClouds.active()) {
                    count = JupiterClouds.drawn();
                    next();
                }
            }
            case 1 -> {
                if (!framesSince(10)) return false;
                seen[0] = JupiterClouds.drawn() - count;
                set(CosmosClientConfig.GIANT_STORM_CLOUDS, false);
                seen[1] = JupiterClouds.active() ? 1 : 0;
                next();
            }
            case 2 -> {
                if (!framesSince(2)) return false;
                count = JupiterClouds.drawn();
                next();
            }
            case 3 -> {
                if (!framesSince(10)) return false;
                seen[2] = JupiterClouds.drawn() - count;
                putBack();
                count = JupiterClouds.drawn();
                next();
            }
            case 4 -> {
                if (!framesSince(10)) return false;
                seen[3] = JupiterClouds.drawn() - count;
                say(String.format(Locale.ROOT, "Jupiter: its storm decks drawn in %.0f of 10 frames as made; with looks.giantStormClouds off drawable %s, drawn in %.0f; on again %.0f",
                        seen[0], seen[1] > 0, seen[2], seen[3]));
                CosmosClientSmoke.require(seen[0] >= 5, "Inside Jupiter's top deck its clouds must be drawn as made: " + seen[0] + " frames of 10");
                CosmosClientSmoke.require(seen[1] == 0 && seen[2] == 0, "With looks.giantStormClouds off they must not be: " + seen[2] + " frames of 10");
                CosmosClientSmoke.require(seen[3] >= 5, "On again they must come back: " + seen[3] + " frames of 10");
                return true;
            }
            default -> throw new IllegalStateException("Jupiter: phase " + phase);
        }
        return false;
    }

    private static boolean venus(Minecraft game) {
        if (et == 1) CosmosClientSmoke.server(player -> {
            player.teleportTo(player.server.getLevel(CelestialBodies.VENUS_DIMENSION), 0.5, 400, 0.5, 0, 0);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        CosmosClientSmoke.require(et < 2400, "Venus: stuck at phase " + phase + " (its clouds drawable " + VenusVolumetricClouds.active() + ", "
                + VenusVolumetricClouds.timedFrames() + " frames timed)");
        switch (phase) {
            case 0 -> {
                if (et > 80 && CosmosClientSmoke.ready(CelestialBodies.VENUS_DIMENSION) && VenusVolumetricClouds.active()) {
                    VenusVolumetricClouds.startTiming();
                    next();
                }
            }
            case 1, 3 -> {
                if (et < since + 60) return false;
                seen[phase == 1 ? 0 : 2] = VenusVolumetricClouds.averageMillis();
                seen[phase == 1 ? 1 : 3] = VenusVolumetricClouds.timedFrames();
                if (phase == 1) set(CosmosClientConfig.CLOUD_QUALITY, 0.5);
                next();
            }
            case 2 -> {
                if (!framesSince(3)) return false;
                VenusVolumetricClouds.startTiming();
                next();
            }
            case 4 -> {
                say(String.format(Locale.ROOT, "Venus: inside the deck its clouds took %.3f ms a frame on the graphics card as made (%.0f frames timed), %.3f at quality.cloudQuality 0.5 (%.0f frames)",
                        seen[0], seen[1], seen[2], seen[3]));
                CosmosClientSmoke.require(seen[1] >= 10 && seen[3] >= 10, "Venus's clouds must have been timed over ten frames at least: " + seen[1] + " and " + seen[3]);
                CosmosClientSmoke.require(seen[2] > 0 && seen[2] < seen[0], "At quality.cloudQuality 0.5 they must take less time than as made: " + seen[2] + " ms against " + seen[0]);
                return true;
            }
            default -> throw new IllegalStateException("Venus: phase " + phase);
        }
        return false;
    }

    private static boolean auroras(Minecraft game) {
        if (et == 1) CosmosClientSmoke.server(player -> {
            var server = player.getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(server.getLevel(CelestialBodies.SPACE)), "aurora start 600");
            var earth = server.overworld();
            dayBefore = earth.getDayTime();
            earth.setDayTime(18_000);
            earth.setWeatherParameters(12_000, 0, false, false);
            player.teleportTo(earth, 4200.5, 200, -1300.5, 180, -30);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        CosmosClientSmoke.require(et < 1800, "auroras: stuck at phase " + phase + " (the aurora at "
                + (game.level == null ? 0 : Auroras.seen(Auroras.Sky.EARTH, game.level.getGameTime())) + ", drawn at " + AuroraRenderer.lastEarth() + ")");
        switch (phase) {
            case 0 -> {
                if (et > 60 && CosmosClientSmoke.ready(Level.OVERWORLD) && Auroras.seen(Auroras.Sky.EARTH, game.level.getGameTime()) > 0.97f) next();
            }
            case 1 -> {
                if (!framesSince(3)) return false;
                seen[0] = AuroraRenderer.lastEarth();
                set(CosmosClientConfig.SHOW_AURORAS, false);
                next();
            }
            case 2 -> {
                if (!framesSince(3)) return false;
                seen[1] = AuroraRenderer.lastEarth();
                putBack();
                next();
            }
            case 3 -> {
                if (!framesSince(3)) return false;
                seen[2] = AuroraRenderer.lastEarth();
                long day = dayBefore;
                CosmosClientSmoke.server(player -> {
                    var server = player.getServer();
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(server.getLevel(CelestialBodies.SPACE)), "aurora stop");
                    if (day >= 0) server.overworld().setDayTime(day);
                });
                say(String.format(Locale.ROOT, "auroras: Earth's drawn at %.2f as made, %.2f with quality.showAuroras off, %.2f on again", seen[0], seen[1], seen[2]));
                CosmosClientSmoke.require(seen[0] > 0.5, "A strong aurora over Earth at midnight must be drawn as made: " + seen[0]);
                CosmosClientSmoke.require(seen[1] == 0, "With quality.showAuroras off it must not be: " + seen[1]);
                CosmosClientSmoke.require(seen[2] > 0.5, "On again it must come back: " + seen[2]);
                return true;
            }
            default -> throw new IllegalStateException("auroras: phase " + phase);
        }
        return false;
    }

    private static boolean home() {
        if (et == 1) CosmosClientSmoke.server(player -> {
            player.teleportTo(player.server.overworld(), 4200.5, 300, -1300.5, 0, 0);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        CosmosClientSmoke.require(et < 900, "The player never came back to Earth");
        return et > 20 && CosmosClientSmoke.ready(Level.OVERWORLD);
    }

    private static void next() {
        phase++;
        mark = CosmosClientSmoke.framesDrawn();
        since = et;
    }
    private static boolean framesSince(int frames) { return CosmosClientSmoke.framesDrawn() >= mark + frames; }
    private static void command(String line) {
        CosmosClientSmoke.server(player -> player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2), line));
    }
    private static <T> void set(ModConfigSpec.ConfigValue<T> setting, T to) {
        if (!WAS.containsKey(setting)) WAS.put(setting, setting.get());
        setting.set(to);
    }
    @SuppressWarnings("unchecked")
    private static void putBack() {
        for (var entry : WAS.entrySet()) ((ModConfigSpec.ConfigValue<Object>) entry.getKey()).set(entry.getValue());
        WAS.clear();
    }
    private static void close(double value, double wanted, String message) {
        CosmosClientSmoke.require(Math.abs(value - wanted) < 1e-5, message + ": " + value + " (" + wanted + " wanted)");
    }
    private static void size(int[] size, int width, int height, String message) {
        CosmosClientSmoke.require(size[0] == width && size[1] == height, message + ": " + size[0] + " by " + size[1]);
    }
    private static int pixel(BufferedImage image, double x, double y) {
        return image.getRGB(Math.clamp((int) x, 0, image.getWidth() - 1), Math.clamp((int) y, 0, image.getHeight() - 1));
    }
    private static boolean near(int rgb, int wanted, int within) {
        return Math.abs((rgb >> 16 & 255) - (wanted >> 16 & 255)) <= within && Math.abs((rgb >> 8 & 255) - (wanted >> 8 & 255)) <= within
                && Math.abs((rgb & 255) - (wanted & 255)) <= within;
    }
    private static BufferedImage picture(Minecraft game, String file, boolean hud) {
        if (!file.equals(shotFile)) {
            shotFile = file;
            shotAsked = false;
            shotWritten = false;
            game.options.hideGui = !hud;
            shotFrom = CosmosClientSmoke.framesDrawn();
            return null;
        }
        if (!shotAsked) {
            if (CosmosClientSmoke.framesDrawn() < shotFrom + 4) return null;
            shotAsked = true;
            Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {
                CosmosClientSmoke.CAPTURES.incrementAndGet();
                System.out.println("COSMOS_SMOKE: captured " + file);
                shotWritten = true;
            });
            return null;
        }
        if (!shotWritten) return null;
        BufferedImage image = JupiterSmoke.shot(game, file);
        if (image != null) game.options.hideGui = false;
        return image;
    }
    private static void say(String what) { System.out.println("COSMOS_SMOKE: config: " + what); }

    private ConfigSmoke() {}
}
