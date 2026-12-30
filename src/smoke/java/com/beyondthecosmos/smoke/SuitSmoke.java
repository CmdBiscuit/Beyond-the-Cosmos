package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.rocketry.RcsPuffRenderer;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.client.space.SpaceFrameCamera;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.space.sable.SableEva;
import com.beyondthecosmos.client.suit.SuitFlight;
import com.beyondthecosmos.client.suit.SuitHud;
import com.beyondthecosmos.client.suit.SuitPoses;
import com.beyondthecosmos.client.suit.SuitPuffs;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosCommand;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.sable.CraftGravity;
import com.beyondthecosmos.suit.Oxygen;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitContent;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

final class SuitSmoke {
    private static int step = -1, ticks, mark;
    private static final List<String> FAILURES = new ArrayList<>();
    private static volatile int sOxygen = -1, sPropellant = -1, sAir = 300, sTank = -1;
    private static volatile float sHealth = 20;
    private static volatile boolean sPack = true, sNoAir, sFlying;
    private static volatile UUID craft;
    private static volatile Vec3 craftAt;
    private static volatile String serverFailure;
    private static BlockPos deck;
    private static double y0, yMax, yBefore, dBefore, minForward, lowestHead, apex;
    private static float[] floatAt = new float[8];
    private static int o0, p0, hurtAt, landedAt, leftAt, restAt, puffs0, drawn0;
    private static boolean airborne, landed, sawBrake, sawBrakeJets, descending;
    private static double firstTurned, farthest, mostBank;
    private static Vec3 f0 = Vec3.ZERO, u0 = Vec3.ZERO, d0 = Vec3.ZERO, d1 = Vec3.ZERO;
    private static Vec3 spotBefore;

    private static Vec3 ahead() { return v(SuitFlight.shown().transform(new Vector3d(0, 0, -1))); }
    private static Vec3 head() { return v(SuitFlight.shown().transform(new Vector3d(0, 1, 0))); }
    private static Vec3 right() { return v(SuitFlight.shown().transform(new Vector3d(1, 0, 0))); }
    private static Vec3 v(Vector3d a) { return new Vec3(a.x, a.y, a.z); }
    private static double degrees(Vec3 a, Vec3 b) { return Math.toDegrees(Math.acos(Math.clamp(a.normalize().dot(b.normalize()), -1, 1))); }

    private static void read(ServerPlayer player) {
        ItemStack torso = Suit.torso(player);
        sOxygen = torso.isEmpty() ? -1 : Suit.oxygen(torso);
        sPropellant = torso.isEmpty() ? -1 : Suit.propellant(torso);
        sAir = player.getAirSupply();
        sHealth = player.getHealth();
        sPack = Oxygen.packOn(player);
        sFlying = player.getAbilities().flying;
        var hurtBy = player.getLastDamageSource();
        sNoAir = hurtBy != null && hurtBy.getMsgId().equals("beyondthecosmos.no_air");
        int tank = -1;
        for (int slot = 0; slot < 36; slot++) if (player.getInventory().getItem(slot).is(SuitContent.OXYGEN_TANK.get())) tank = Suit.oxygen(player.getInventory().getItem(slot));
        sTank = tank;
        UUID id = craft;
        if (id != null && SubLevelContainer.getContainer(player.serverLevel()) != null
                && SubLevelContainer.getContainer(player.serverLevel()).getSubLevel(id) instanceof ServerSubLevel sub) {
            var at = sub.logicalPose().position();
            craftAt = new Vec3(at.x(), at.y(), at.z());
        }
    }
    private static void command(String command) {
        CosmosClientSmoke.server(player -> player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2), command));
    }
    private static void suitUp(ServerPlayer player) {
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(SuitContent.HELMET.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(SuitContent.TORSO.get()));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(SuitContent.LEGS.get()));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(SuitContent.BOOTS.get()));
    }
    private static void strip(ServerPlayer player) {
        for (var slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) player.setItemSlot(slot, ItemStack.EMPTY);
        player.getInventory().clearContent();
    }
    private static void keys(Minecraft game, boolean forward, boolean left, boolean jump, boolean sneak) {
        game.options.keyUp.setDown(forward);
        game.options.keyLeft.setDown(left);
        game.options.keyJump.setDown(jump);
        game.options.keyShift.setDown(sneak);
    }
    private static boolean arrived(ResourceKey<Level> dimension, int from) {
        if (mark == 0 && ticks > from && CosmosClientSmoke.ready(dimension)) { mark = ticks; return false; }
        CosmosClientSmoke.require(mark > 0 || ticks < from + 900, "suit step " + step + ": the player never got to " + dimension.location());
        return mark > 0;
    }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (serverFailure != null) { fail(serverFailure); serverFailure = null; }
        var player = game.player;
        if (player == null || game.level == null) return false;
        if (step >= 0 && ticks % 4 == 2) CosmosClientSmoke.server(SuitSmoke::read);
        int t = mark > 0 ? ticks - mark : -1;
        switch (step) {
            case -1 -> {
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) {
                    if ("suitclip".equals(System.getProperty("beyondthecosmos.smoke.only"))) { step = 99; next("a clip of the suit's flight"); }
                    else next("Earth: a survival player breathes");
                }
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 0 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    Oxygen.forced = true;
                    p.setGameMode(GameType.SURVIVAL);
                    strip(p);
                    p.setHealth(p.getMaxHealth());
                    p.getFoodData().setFoodLevel(20);
                    p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), "cosmos tp earth");
                });
                if (ticks == 100) {
                    say("on Earth, no suit: breath %d of %d, in need of air %s", player.getAirSupply(), player.getMaxAirSupply(), Oxygen.airless(player));
                    if (player.getAirSupply() != player.getMaxAirSupply() || Oxygen.airless(player)) fail("On Earth a player must breathe freely: breath " + player.getAirSupply());
                    next("the Moon without a suit: the breath runs down, then harm");
                }
            }
            case 1 -> {
                if (ticks == 1) { command("cosmos tp moon"); hurtAt = 0; }
                if (!arrived(CelestialBodies.MOON_DIMENSION, 5)) return false;
                if (t == 150) {
                    say("on the Moon, no suit, 150 ticks on: breath %d in the game, %d on the server; in need of air %s", player.getAirSupply(), sAir, Oxygen.airless(player));
                    if (player.getAirSupply() > 300 - 120 || sAir > 300 - 110) fail("On the Moon without a suit the breath must run down a tick a tick: " + player.getAirSupply() + " in the game, " + sAir + " on the server after 150 ticks");
                }
                if (hurtAt == 0 && sNoAir) {
                    hurtAt = t;
                    say("first hurt for want of air %d ticks after arriving: health %.1f", t, sHealth);
                    if (t < 260 || t > 480) fail("Without air a player must be hurt after some sixteen seconds (300 ticks of breath, 20 more): after " + t);
                    CosmosClientSmoke.captureWithGui("suit-no-air.png");
                }
                CosmosClientSmoke.require(hurtAt > 0 || t < 700, "On the Moon without a suit the player was never hurt (health " + sHealth + ", breath " + sAir + ")");
                if (hurtAt > 0 && t > hurtAt + 8) next("the suit on: the breath comes back, the tank is used");
            }
            case 2 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> { suitUp(p); p.setHealth(p.getMaxHealth()); });
                if (ticks == 130) {
                    say("suit on for 130 ticks: breath %d, health %.1f, the tank %d of %d (%s), breathing from it %s, air-tight %s",
                            player.getAirSupply(), sHealth, sOxygen, Suit.OXYGEN_FULL, Suit.clock(Math.max(0, sOxygen)), Oxygen.onTank(player), Suit.sealed(player));
                    if (player.getAirSupply() != player.getMaxAirSupply()) fail("In the suit the breath must come back: " + player.getAirSupply());
                    if (sHealth < 20) fail("In the suit nothing must hurt: health " + sHealth);
                    if (!(sOxygen <= Suit.OXYGEN_FULL - 60 && sOxygen >= Suit.OXYGEN_FULL - 200)) fail("The tank must be used a second a second: " + (Suit.OXYGEN_FULL - sOxygen) + " ticks of it in 130");
                    if (!Oxygen.onTank(player) || !Suit.sealed(player)) fail("The player's game must have them air-tight and on the tank");
                    if (SuitHud.bounds() == null) fail("The suit's gauges must show while the torso is worn");
                    CosmosClientSmoke.captureWithGui("suit-gauges.png");
                }
                if (ticks >= 140) {
                    BufferedImage image = shot(game, "suit-gauges.png");
                    int[] at = SuitHud.bounds();
                    if (image == null && ticks < 260) return false;
                    if (image != null && at != null) {
                        double scale = game.getWindow().getGuiScale();
                        int level = image.getRGB((int) ((at[0] + 24.5) * scale), (int) ((at[1] + 8.5) * scale)), rim = image.getRGB((int) ((at[0] + 1.5) * scale), (int) ((at[1] + 12.5) * scale));
                        say("the gauges at %d, %d (GUI): the oxygen's level drawn %06X (5FC8E8 wanted), the panel's brass %06X (DDAE4E)", at[0], at[1], level & 0xFFFFFF, rim & 0xFFFFFF);
                        if (!near(level, 0x5FC8E8, 24)) fail("The oxygen gauge must show its level: " + Integer.toHexString(level & 0xFFFFFF) + " there");
                        if (!near(rim, 0xDDAE4E, 24)) fail("The gauges' brass frame must be drawn: " + Integer.toHexString(rim & 0xFFFFFF) + " there");
                    } else fail("The gauges' shot was not taken");
                    next("the helmet off: the breath runs down again");
                }
            }
            case 3 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY));
                if (ticks == 70) {
                    say("helmet off for 70 ticks: breath %d", player.getAirSupply());
                    if (player.getAirSupply() > 300 - 40) fail("With the helmet off the suit is not air-tight: breath " + player.getAirSupply());
                    CosmosClientSmoke.server(p -> p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(SuitContent.HELMET.get())));
                }
                if (ticks == 170) {
                    if (player.getAirSupply() != 300) fail("With the helmet back on the breath must come back: " + player.getAirSupply());
                    next("a spare tank: drawn on when the suit runs dry");
                }
            }
            case 4 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    Suit.oxygen(Suit.torso(p), 30);
                    p.getInventory().setItem(9, new ItemStack(SuitContent.OXYGEN_TANK.get()));
                    p.setHealth(p.getMaxHealth());
                });
                if (ticks == 90) {
                    say("the suit run dry with a spare tank carried: the suit's tank %d, the spare's %d, breath %d, health %.1f", sOxygen, sTank, player.getAirSupply(), sHealth);
                    if (sOxygen < Suit.OXYGEN_FULL - 400) fail("Run dry, the suit must fill from a spare tank: " + sOxygen);
                    if (sTank < 0 || sTank > 400) fail("The spare tank must be drawn down: " + sTank);
                    if (sHealth < 20) fail("With a spare tank carried nothing must hurt: health " + sHealth);
                    next("Earth again: suit and pack fill by themselves");
                }
            }
            case 5 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    Suit.oxygen(Suit.torso(p), 1000);
                    Suit.propellant(Suit.torso(p), 100);
                    p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), "cosmos tp earth");
                });
                if (!arrived(Level.OVERWORLD, 5)) return false;
                if (t == 10) { o0 = sOxygen; p0 = sPropellant; }
                if (t == 110) {
                    say("on Earth 100 ticks: the tank from %d to %d, the propellant from %d to %d", o0, sOxygen, p0, sPropellant);
                    if (!(sOxygen - o0 >= 1800 && sOxygen - o0 <= 4200)) fail("In Earth's air the tank must fill a minute's worth in a second (600 a second): " + (sOxygen - o0) + " in five");
                    if (!(sPropellant - p0 >= 120 && sPropellant - p0 <= 280)) fail("In Earth's air the propellant must fill (40 a second): " + (sPropellant - p0) + " in five");
                    game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                }
                if (t == 122) CosmosClientSmoke.capture("suit-worn-earth.png");
                if (t == 132) { game.options.setCameraType(CameraType.FIRST_PERSON); next("the pack on the Moon: it lifts, and lands softly"); }
            }
            case 6 -> {
                if (ticks == 1) descending = false;
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    Suit.oxygen(Suit.torso(p), Suit.OXYGEN_FULL);
                    Suit.propellant(Suit.torso(p), Suit.PROPELLANT_FULL);
                    p.setHealth(p.getMaxHealth());
                    p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), "cosmos tp moon");
                });
                if (!arrived(CelestialBodies.MOON_DIMENSION, 5)) return false;
                if (t == 60 && !descending) {
                    if (!player.onGround()) fail("The player must stand on the Moon before the pack is tried");
                    y0 = player.getY(); apex = y0; descending = false; landedAt = 0;
                    keys(game, false, false, true, false);
                }
                if (t > 60 && !descending) {
                    apex = Math.max(apex, player.getY());
                    if (player.getY() - y0 >= 20) {
                        say("on the Moon, jump held on the pack: 20 blocks up in %d ticks, rising %.3f a tick; propellant %d of %d",
                                t - 60, player.getY() - player.yo, sPropellant, Suit.PROPELLANT_FULL);
                        if (t - 60 < 40) fail("On the Moon the pack must lift its wearer at its own gentle pace: 20 blocks in " + (t - 60) + " ticks");
                        if (sPropellant > Suit.PROPELLANT_FULL - 30) fail("Lifting must use propellant: " + (Suit.PROPELLANT_FULL - sPropellant) + " in " + (t - 60) + " ticks");
                        descending = true; mark = ticks;
                    }
                    CosmosClientSmoke.require(t < 900, "On the Moon the pack never lifted the player 20 blocks: " + (player.getY() - y0));
                    return false;
                }
                if (descending) {
                    keys(game, false, false, landedAt == 0 && t % 20 < 14, false);
                    if (landedAt == 0 && t > 20 && player.onGround()) {
                        landedAt = t;
                        yBefore = player.yo - player.getY();
                        keys(game, false, false, false, false);
                    }
                    CosmosClientSmoke.require(landedAt > 0 || t < 2400, "Coming down on the pack the player never landed: " + (player.getY() - y0) + " up");
                    if (landedAt > 0 && t == landedAt + 12) {
                        say("down from %.1f blocks on the pack (on 14 ticks in 20) in %d ticks: health %.1f", apex - y0, landedAt, sHealth);
                        if (sHealth < 20) fail("Brought down slowly on the pack a player must land unhurt (Minecraft counts the whole fall): health " + sHealth);
                        next("the pack on Mars: it lightens, it does not lift");
                    }
                }
            }
            case 7 -> {
                if (ticks == 1) command("cosmos tp mars");
                if (!arrived(CelestialBodies.MARS_DIMENSION, 5)) return false;
                if (t == 60) { y0 = player.getY(); yMax = y0; airborne = landed = false; keys(game, false, false, true, false); }
                if (t > 60 && t <= 260) {
                    yMax = Math.max(yMax, player.getY());
                    if (!player.onGround()) airborne = true; else if (airborne) landed = true;
                }
                if (t == 260) {
                    keys(game, false, false, false, false);
                    say("on Mars, jump held 200 ticks on the pack: at most %.1f blocks up, back on the ground %s", yMax - y0, landed);
                    if (!landed || yMax - y0 > 12) fail("On Mars the pack must not lift its wearer away: " + (yMax - y0) + " up, landed " + landed);
                    if (yMax - y0 < 1.5) fail("On Mars a jump must still be a jump: " + (yMax - y0) + " up");
                    next("floating in space: roll, over the top, push, coast, brake, the pack off");
                }
            }
            case 8 -> {
                if (ticks == 1) command("cosmos view earth 20");
                if (!arrived(CelestialBodies.SPACE, 5)) return false;
                if (t == 40) {
                    say("far from Earth: the suit %s, a surface frame's hold %.2f", SuitFlight.mode(), SuitFlight.level());
                    if (SuitFlight.mode() != SuitFlight.Mode.FREE) fail("Floating in space in the suit its own turn must rule: " + SuitFlight.mode());
                    f0 = ahead(); u0 = head();
                    SuitFlight.ROLL_RIGHT.setDown(true);
                }
                if (t == 60) SuitFlight.ROLL_RIGHT.setDown(false);
                if (t == 70) {
                    say("the roll key held a second: the head turned %.1f degrees, the look %.2f; the camera's roll %.1f, the player's look %.1f / %.1f",
                            degrees(u0, head()), degrees(f0, ahead()), game.gameRenderer.getMainCamera().getRoll(), player.getYRot(), player.getXRot());
                    if (degrees(u0, head()) < 60) fail("The roll key must roll the suit: " + degrees(u0, head()) + " degrees in a second");
                    if (degrees(f0, ahead()) > 1) fail("Rolling must leave the look where it was: " + degrees(f0, ahead()) + " degrees off");
                    f0 = ahead(); minForward = 1; lowestHead = 1; u0 = head();
                }
                if (t > 70 && t <= 110) {
                    player.turn(0, -9 / 0.15);
                    minForward = Math.min(minForward, ahead().dot(f0));
                    lowestHead = Math.min(lowestHead, head().dot(u0));
                    if (Math.abs(player.getXRot()) > 90.01 || !Float.isFinite(player.getYRot())) fail("The player's own look must stay a look Minecraft knows: " + player.getYRot() + " / " + player.getXRot());
                }
                if (t == 114) {
                    say("the mouse moved 360 degrees upward: the look went as far as %.1f degrees from where it began and came back to %.2f; the head as far as %.1f from where it pointed",
                            Math.toDegrees(Math.acos(Math.clamp(minForward, -1, 1))), degrees(f0, ahead()), Math.toDegrees(Math.acos(Math.clamp(lowestHead, -1, 1))));
                    if (minForward > -0.95) fail("The mouse must turn the suit over the top and on, with no stop at straight up: the look got " + Math.toDegrees(Math.acos(minForward)) + " degrees round");
                    if (degrees(f0, ahead()) > 2) fail("Once round, the look must be back where it began: " + degrees(f0, ahead()) + " degrees off");
                    if (lowestHead > -0.95) fail("Half way round the suit must be upside down: its head got " + Math.toDegrees(Math.acos(lowestHead)) + " degrees over");
                }
                if (t == 115) { d0 = SpaceCarry.drift(); p0 = sPropellant; f0 = ahead(); keys(game, true, false, false, false); }
                if (t == 155) keys(game, false, false, false, false);
                if (t == 160) {
                    d1 = SpaceCarry.drift();
                    Vec3 gained = d1.subtract(d0);
                    double along = gained.dot(f0), across = gained.subtract(f0.scale(along)).length(), wanted = 40 * Suit.SPACE_THRUST;
                    say("forward held 40 ticks: %.4f blocks a tick gained along the look (%.4f wanted), %.4f across it; going %.3f blocks a second", along, wanted, across, d1.length() * 20);
                    if (Math.abs(along - wanted) > wanted * 0.1) fail("Forward must add the pack's push along the suit's look: " + along + " of " + wanted);
                    if (across > wanted * 0.08) fail("Forward must push along the look alone: " + across + " across it");
                }
                if (t == 180) {
                    say("propellant used for 40 ticks of one thruster: %d", p0 - sPropellant);
                    if (Math.abs(p0 - sPropellant - 40) > 5) fail("A tick of one thruster's push must use one of the tank's propellant: " + (p0 - sPropellant) + " for 40");
                }
                if (t == 215) {
                    double changed = SpaceCarry.drift().subtract(d1).length();
                    say("55 ticks with no key held: the motion changed by %.5f blocks a tick", changed);
                    if (changed > 0.008) fail("With no key held the suit's wearer must coast on: motion changed by " + changed);
                    SuitFlight.BRAKE.setDown(true);
                    d1 = SpaceCarry.drift();
                }
                if (t == 226) {
                    say("the brake, far from any craft or world: nothing to brake against %s; the motion changed by %.5f", SuitFlight.brakeIdle(), SpaceCarry.drift().subtract(d1).length());
                    if (!SuitFlight.brakeIdle()) fail("Far from any craft or world the brake must find nothing to brake against");
                    SuitFlight.BRAKE.setDown(false);
                }
                if (t == 230) { d0 = SpaceCarry.drift(); f0 = right(); keys(game, false, true, false, false); }
                if (t == 250) keys(game, false, false, false, false);
                if (t == 253) {
                    double along = SpaceCarry.drift().subtract(d0).dot(f0), wanted = -20 * Suit.SPACE_THRUST;
                    say("left held 20 ticks: %.4f along the suit's right (%.4f wanted)", along, wanted);
                    if (Math.abs(along - wanted) > Math.abs(wanted) * 0.12) fail("Left must push to the suit's left: " + along + " along its right");
                    d0 = SpaceCarry.drift(); f0 = head(); keys(game, false, false, true, false);
                }
                if (t == 273) keys(game, false, false, false, false);
                if (t == 276) {
                    double along = SpaceCarry.drift().subtract(d0).dot(f0), wanted = 20 * Suit.SPACE_THRUST;
                    say("jump held 20 ticks: %.4f along the suit's head (%.4f wanted)", along, wanted);
                    if (Math.abs(along - wanted) > wanted * 0.12) fail("Jump must push the way the suit's head points: " + along);
                }
                if (t == 280) SuitFlight.PACK.setDown(true);
                if (t == 283) SuitFlight.PACK.setDown(false);
                if (t == 300) {
                    say("the pack's key pressed: thrusters on %s in the game, %s on the server", SuitFlight.packOn(), sPack);
                    if (SuitFlight.packOn() || sPack) fail("The pack's key must switch its thrusters off, and the server must be told");
                    d0 = SpaceCarry.drift();
                    keys(game, true, false, false, false);
                }
                if (t == 320) {
                    keys(game, false, false, false, false);
                    double changed = SpaceCarry.drift().subtract(d0).length();
                    say("forward held 20 ticks with the pack off: the motion changed by %.5f", changed);
                    if (changed > 0.004) fail("With its thrusters off the pack must push nothing: " + changed);
                    SuitFlight.PACK.setDown(true);
                }
                if (t == 323) SuitFlight.PACK.setDown(false);
                if (t == 340) {
                    if (!SuitFlight.packOn() || !sPack) fail("The pack's key must switch its thrusters back on (in the game " + SuitFlight.packOn() + ", on the server " + sPack + ")");
                }
                if (t == 345) {
                    f0 = ahead(); u0 = head(); farthest = 0; mostBank = 0;
                    player.turn(60 / 0.15, 0);
                }
                if (t > 345 && t <= 365) {
                    double turned = degrees(f0, ahead());
                    if (t == 346) firstTurned = turned;
                    farthest = Math.max(farthest, turned);
                    mostBank = Math.max(mostBank, SuitFlight.bank());
                }
                if (t == 365) {
                    double turned = degrees(f0, ahead());
                    say("the mouse flicked 60 degrees right: a tick on the look had turned %.1f, at most %.1f, a second on %.2f (the head %.2f from where it pointed); the view banked as far as %.1f degrees right, %.2f now",
                            firstTurned, farthest, turned, degrees(u0, head()), mostBank, SuitFlight.bank());
                    if (firstTurned > 50) fail("The mouse's turn must be eased in: " + firstTurned + " of 60 degrees a tick on");
                    if (Math.abs(turned - 60) > 1.5) fail("The mouse's whole turn must be carried out: " + turned + " of 60 degrees a second on");
                    if (farthest > 64) fail("Eased in, the turn must settle softly, not swing far past: " + farthest + " degrees for 60");
                    if (degrees(u0, head()) > 1.5) fail("A turn to the right must leave the head where it pointed: " + degrees(u0, head()) + " degrees off");
                    if (mostBank < 1) fail("Turning, the view must bank into the turn: at most " + mostBank + " degrees");
                    if (Math.abs(SuitFlight.bank()) > 0.3) fail("The turn over, the view must come level again: " + SuitFlight.bank() + " degrees");
                    game.options.keyRight.setDown(true);
                }
                if (t == 380) {
                    say("pushed to the right 15 ticks: the view banked %.1f degrees right", SuitFlight.bank());
                    if (SuitFlight.bank() < 1) fail("A push to the side must bank the view into it: " + SuitFlight.bank() + " degrees");
                    game.options.keyRight.setDown(false);
                }
                if (t == 400) {
                    say("the push let go 20 ticks: the bank %.2f degrees", SuitFlight.bank());
                    if (Math.abs(SuitFlight.bank()) > 0.3) fail("The push over, the view must come level again: " + SuitFlight.bank() + " degrees");
                    next("by Earth: the view level, rolled, upside down; the suit seen floating");
                }
            }
            case 9 -> {
                if (ticks == 1) command("cosmos view earth 3");
                if (ticks == 40) { mark = ticks; return false; }
                if (mark == 0) return false;
                if (t == 20) {
                    if (SuitFlight.mode() != SuitFlight.Mode.FREE) fail("Three half widths from Earth the suit's own turn must rule: " + SuitFlight.mode());
                    u0 = head();
                    CosmosClientSmoke.capture("suit-view-level.png");
                }
                if (t == 30) SuitFlight.ROLL_RIGHT.setDown(true);
                if (t == 47) SuitFlight.ROLL_RIGHT.setDown(false);
                if (t == 60) { say("rolled %.0f degrees", degrees(u0, head())); CosmosClientSmoke.capture("suit-view-rolled.png"); }
                if (t == 70) SuitFlight.ROLL_RIGHT.setDown(true);
                if (t == 88) SuitFlight.ROLL_RIGHT.setDown(false);
                if (t == 100) {
                    say("rolled %.0f degrees: upside down", degrees(u0, head()));
                    if (degrees(u0, head()) < 140) fail("Rolled twice a quarter turn the suit must be upside down: " + degrees(u0, head()) + " degrees");
                    CosmosClientSmoke.capture("suit-view-upside-down.png");
                }
                if (t == 110) game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (t == 120) { CosmosClientSmoke.capture("suit-floating-back.png"); floatAt = SuitPoses.ownLimbs(); }
                if (t == 130) game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                if (t == 140) CosmosClientSmoke.capture("suit-floating-front.png");
                if (t == 146) {
                    float[] now = SuitPoses.ownLimbs();
                    say("floating: held by the float %.2f; the right arm %.2f forward, %.2f out (radians), the right leg %.2f forward; in 26 ticks the right arm drifted %.3f, the left leg %.3f",
                            SuitPoses.ownHold(), -now[0], now[1], -now[4], Math.abs(now[0] - floatAt[0]), Math.abs(now[6] - floatAt[6]));
                    if (SuitPoses.ownHold() < 0.9) fail("Floating in space, a player's limbs must take the float: held " + SuitPoses.ownHold());
                    if (!(now[0] < -0.35 && now[4] < -0.1)) fail("Floating, the arms must be up in front and the legs forward: the right arm " + now[0] + ", the right leg " + now[4]);
                    if (Math.abs(now[0] - floatAt[0]) + Math.abs(now[2] - floatAt[2]) + Math.abs(now[4] - floatAt[4]) + Math.abs(now[6] - floatAt[6]) < 0.02)
                        fail("Floating, the limbs must drift: they moved " + (Math.abs(now[0] - floatAt[0]) + Math.abs(now[6] - floatAt[6])) + " radians in 26 ticks");
                }
                if (t == 150) {
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    keys(game, true, false, false, false);
                    puffs0 = SuitPuffs.queued(); drawn0 = RcsPuffRenderer.drawnOthers();
                }
                if (t == 172) CosmosClientSmoke.capture("suit-pushing-forward.png");
                if (t == 182) {
                    say("pushed forward, seen from behind: the pack's jets %s; puffs handed on %d, drawn %d", Integer.toBinaryString(SuitFlight.jets()),
                            SuitPuffs.queued() - puffs0, RcsPuffRenderer.drawnOthers() - drawn0);
                    if (SuitFlight.jets() != 1) fail("Pushing forward, the pack's jets must fire out behind alone: " + Integer.toBinaryString(SuitFlight.jets()));
                    if (SuitPuffs.queued() - puffs0 < 20 || RcsPuffRenderer.drawnOthers() - drawn0 < 20)
                        fail("Pushing, the pack's jets must be drawn: " + (SuitPuffs.queued() - puffs0) + " handed on, " + (RcsPuffRenderer.drawnOthers() - drawn0) + " drawn");
                    keys(game, false, true, true, false);
                    game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                }
                if (t == 200) CosmosClientSmoke.capture("suit-puffs-front.png");
                if (t == 206) {
                    say("pushed left and up: the pack's jets %s", Integer.toBinaryString(SuitFlight.jets()));
                    if (SuitFlight.jets() != (4 | 16)) fail("Pushing left and up, the pack's jets must fire those two ways: " + Integer.toBinaryString(SuitFlight.jets()));
                    keys(game, false, false, false, false);
                }
                if (t == 216) puffs0 = SuitPuffs.queued();
                if (t == 236) {
                    say("let go: puffs handed on from half a second after to a second and a half after: %d", SuitPuffs.queued() - puffs0);
                    if (SuitPuffs.queued() != puffs0) fail("Let go, the pack's jets must die away: " + (SuitPuffs.queued() - puffs0) + " puffs after");
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    next("near Earth: upright within its surface frame, levelled coming into it");
                }
            }
            case 10 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    p.setGameMode(GameType.CREATIVE);
                    p.getAbilities().flying = false;
                    p.onUpdateAbilities();
                    place(p, 2 * CelestialBodies.EARTH.launchClearance() + 110);
                });
                if (ticks == 30) {
                    say("in the fading edge of Earth's surface frame: the suit %s, the frame's hold %.2f", SuitFlight.mode(), SuitFlight.level());
                    if (SuitFlight.mode() != SuitFlight.Mode.FREE || !(SuitFlight.level() > 0.1 && SuitFlight.level() < 0.9)) fail("Where the surface frame fades the suit's turn must still rule, held " + SuitFlight.level());
                    SuitFlight.ROLL_RIGHT.setDown(true);
                }
                if (ticks == 42) { SuitFlight.ROLL_RIGHT.setDown(false); yBefore = Math.abs(SuitFlight.tilt()); }
                if (ticks == 70) {
                    say("rolled there and let be 28 ticks: %.1f degrees from level in the frame as the key was let go, %.1f now (hold %.2f)", yBefore, Math.abs(SuitFlight.tilt()), SuitFlight.level());
                    if (Math.abs(SuitFlight.tilt()) > Math.max(12, yBefore * 0.5)) fail("Coming into a world's surface frame the suit must level: " + SuitFlight.tilt() + " degrees off a second and a half on");
                    CosmosClientSmoke.server(p -> place(p, 1.5 * CelestialBodies.EARTH.launchClearance()));
                }
                if (ticks == 95) {
                    say("within Earth's surface frame: the suit %s, the frame's hold %.2f, the surface frame's view %s", SuitFlight.mode(), SuitFlight.level(),
                            SpaceFrameCamera.active());
                    if (SuitFlight.mode() != SuitFlight.Mode.NONE || !SpaceFrameCamera.active())
                        fail("Within a world's surface frame the view must be that frame's own, as for any player: the suit " + SuitFlight.mode());
                    next("an EVA: off a craft's deck, beside it, braked against it, back onto it");
                }
            }
            case 11 -> {
                if (ticks == 1) {
                    craft = null; craftAt = null; leftAt = restAt = landedAt = 0; sawBrake = sawBrakeJets = false;
                    CosmosClientSmoke.server(p -> {
                        long time = p.level().getGameTime();
                        Vec3 middle = CelestialBodies.EARTH.center(time), from = CosmosCommand.before(CelestialBodies.EARTH, 20, time).subtract(middle);
                        Vec3 flat = new Vec3(from.x, 0, from.z).normalize().scale(CelestialBodies.EARTH.halfSize() * 20);
                        CosmosClientSmoke.toSpace(p, new Vec3(middle.x + flat.x, 100, middle.z + flat.z), p.getYRot(), 0);
                        p.setDeltaMovement(Vec3.ZERO);
                        p.getAbilities().flying = true;
                        p.onUpdateAbilities();
                    });
                }
                if (ticks == 50) CosmosClientSmoke.server(SuitSmoke::build);
                if (ticks == 60) CosmosClientSmoke.server(SuitSmoke::board);
                if (ticks == 90) CosmosClientSmoke.server(p -> send(p, new Vec3(5, 0, 0)));
                if (ticks == 150) {
                    say("on the deck of a craft going 100 blocks a second: the suit %s, on its deck %s, going %.1f blocks a second with it", SuitFlight.mode(), SableCrew.onDeck(), SpaceCarry.drift().length() * 20);
                    if (SuitFlight.mode() != SuitFlight.Mode.DECK) fail("On a craft's deck the suit must stand upright to it: " + SuitFlight.mode());
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                }
                if (ticks == 200) {
                    say("standing on the deck: weightless %s, held by the float %.2f", SuitFlight.weightless(), SuitPoses.ownHold());
                    if (SuitFlight.weightless() || SuitPoses.ownHold() > 0.1) fail("Standing on a craft's deck a player must not float: weightless " + SuitFlight.weightless() + ", held " + SuitPoses.ownHold());
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                }
                if (ticks == 260) {
                    if (!SableCrew.onDeck()) fail("The deck must still hold the player 200 ticks after boarding");
                    u0 = head();
                    keys(game, false, false, true, false);
                }
                if (ticks == 263) keys(game, false, false, false, false);
                if (ticks > 260 && leftAt == 0 && !SableCrew.onDeck()) leftAt = ticks;
                if (ticks >= 258 && ticks <= 266) say("eva tick %d: %.2f blocks from the craft's middle, going %.2f blocks a tick (%.3f %.3f %.3f), at %.2f %.2f %.2f; on its deck %s, carried %s, the suit %s, pushing %d",
                        ticks, apart(game), SpaceCarry.drift().length(), SpaceCarry.drift().x, SpaceCarry.drift().y, SpaceCarry.drift().z, player.getX(), player.getY(), player.getZ(),
                        SableCrew.onDeck(), SableCrew.carried(player), SuitFlight.mode(), SuitFlight.pushing());
                if (ticks == 275) {
                    say("jump pressed on the deck: let go %s, the suit %s", leftAt > 0 ? (leftAt - 260) + " ticks after" : "never", SuitFlight.mode());
                    if (leftAt == 0 || SuitFlight.mode() != SuitFlight.Mode.FREE) fail("A jump must let go of the deck, the suit's own turn ruling from there: " + SuitFlight.mode());
                    dBefore = apart(game);
                }
                if (ticks == 335) {
                    double apart = apart(game);
                    say("60 ticks on, the craft still going 100 blocks a second: %.2f blocks from its middle (%.2f sixty ticks ago): drifting off %.3f blocks a tick", apart, dBefore, (apart - dBefore) / 60);
                    if (!(apart < 14)) fail("Let go of a deck its wearer must go on beside the craft: " + apart + " blocks from it after three seconds");
                    if (!(apart - dBefore > 1 && apart - dBefore < 8)) fail("Let go of a deck its wearer must drift slowly off it: " + (apart - dBefore) + " blocks in three seconds");
                    keys(game, false, false, true, false);
                }
                if (ticks == 355) { keys(game, false, false, false, false); dBefore = apart(game); }
                if (ticks == 365) {
                    double speed = (apart(game) - dBefore) / 10;
                    say("pushed off 20 ticks more: going off at %.3f blocks a tick", speed);
                    if (speed < 0.1) fail("The pack must push its wearer off the craft: " + speed + " blocks a tick");
                    SuitFlight.BRAKE.setDown(true);
                    dBefore = apart(game);
                }
                if (ticks > 365 && restAt == 0) {
                    sawBrake |= (SuitFlight.pushing() & 64) != 0;
                    sawBrakeJets |= (SuitFlight.pushing() & 64) != 0 && SuitFlight.jets() != 0;
                    if (ticks % 10 == 5) {
                        double apart = apart(game);
                        if (ticks > 380 && Math.abs(apart - dBefore) < 0.05) { restAt = ticks; SuitFlight.BRAKE.setDown(false); }
                        dBefore = apart;
                    }
                    CosmosClientSmoke.require(restAt > 0 || ticks < 900, "The brake never brought the player to rest by the craft: " + apart(game) + " blocks off");
                    if (restAt > 0) {
                        say("the brake held %d ticks: at rest %.2f blocks from the craft's middle; it pushed %s, its jets fired %s", restAt - 365, apart(game), sawBrake, sawBrakeJets);
                        if (!sawBrake) fail("The brake must push against the motion past the craft");
                        if (!sawBrakeJets) fail("The brake's push must fire the pack's jets the way it pushes");
                        game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    }
                    return false;
                }
                if (restAt > 0 && ticks == restAt + 4) player.turn(0, 60 / 0.15);
                if (restAt > 0 && ticks == restAt + 10) CosmosClientSmoke.capture("suit-eva.png");
                if (restAt > 0 && ticks == restAt + 18) player.turn(0, -60 / 0.15);
                if (restAt > 0 && ticks == restAt + 20) { game.options.setCameraType(CameraType.FIRST_PERSON); keys(game, false, false, false, true); }
                if (restAt > 0 && ticks == restAt + 40) keys(game, false, false, false, false);
                if (restAt > 0 && ticks > restAt + 40 && landedAt == 0 && SableCrew.onDeck()) landedAt = ticks;
                if (restAt > 0 && landedAt == 0 && ticks >= restAt + 18 && ticks % 10 == 0) {
                    Vec3 past = SableEva.past(), spot = SableEva.spotNow;
                    say("eva back, tick %d: %.2f blocks from the craft's middle; on it at %s (the deck's top is at Y %d, its middle at %d.5 %d.5); going past it %s; kept on %d ticks, taken up afresh %d; the suit's head %.1f degrees from where it pointed on the deck",
                            ticks, apart(game), spot == null ? "nowhere" : String.format(Locale.ROOT, "%.2f %.2f %.2f", spot.x, spot.y, spot.z), deck.getY() + 1, deck.getX(), deck.getZ(),
                            past == null ? "unkept" : String.format(Locale.ROOT, "%.4f %.4f %.4f", past.x, past.y, past.z),
                            SableEva.keptOn, SableEva.takenUp, degrees(u0, head()));
                }
                CosmosClientSmoke.require(restAt == 0 || landedAt > 0 || ticks < restAt + 900, "Pushed back toward the deck the player never came to stand on it: " + apart(game) + " blocks from the craft's middle, the suit " + SuitFlight.mode());
                if (landedAt > 0 && ticks == landedAt + 40) {
                    say("pushed back down 20 ticks: on the deck again %d ticks later, %.2f blocks from the craft's middle, the suit %s, its head %.1f degrees from where it pointed on the deck before",
                            landedAt - restAt - 20, apart(game), SuitFlight.mode(), degrees(u0, head()));
                    if (SuitFlight.mode() != SuitFlight.Mode.DECK || apart(game) > 4) fail("Come to rest on a deck, the deck must take the suit's wearer: " + SuitFlight.mode() + ", " + apart(game) + " blocks from the craft's middle");
                    if (degrees(u0, head()) > 5) fail("On the deck again the suit must stand upright to it: " + degrees(u0, head()) + " degrees off");
                    next("creative: the pack takes over creative flight, a double tap gives it back");
                }
            }
            case 12 -> {
                if (ticks == 1) {
                    keys(game, false, false, false, false);
                    CosmosClientSmoke.server(p -> {
                        p.setGameMode(GameType.CREATIVE);
                        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), "cosmos view earth 20");
                    });
                }
                if (ticks == 60) {
                    say("creative, after /cosmos view (which leaves one who may fly flying): flying %s in the game, %s on the server; the suit %s; chose creative flight %s",
                            player.getAbilities().flying, sFlying, SuitFlight.mode(), SuitFlight.flightChosen());
                    if (player.getAbilities().flying || sFlying) fail("In space, out of a world's surface frame, the pack must take a creative player's own flight from them (in the game "
                            + player.getAbilities().flying + ", on the server " + sFlying + ")");
                    if (SuitFlight.mode() != SuitFlight.Mode.FREE) fail("Flown by the pack, a creative player's suit must turn freely: " + SuitFlight.mode());
                    d0 = SpaceCarry.drift(); f0 = ahead();
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    keys(game, true, false, false, false);
                }
                if (ticks == 72) CosmosClientSmoke.capture("suit-creative-pushing.png");
                if (ticks == 80) {
                    keys(game, false, false, false, false);
                    double along = SpaceCarry.drift().subtract(d0).dot(f0), wanted = 20 * Suit.SPACE_THRUST;
                    say("creative, forward held 20 ticks: %.4f blocks a tick along the look (%.4f by the pack; the rest the pull), the limbs held by the pack's stance %.2f",
                            along, wanted, SuitPoses.ownHold());
                    if (Math.abs(along - wanted) > wanted * 0.15) fail("In creative the pack must push as in survival: " + along + " of " + wanted);
                    if (SuitPoses.ownHold() < 0.5) fail("Pushed by the pack, the wearer's limbs must take its stance: held " + SuitPoses.ownHold());
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                }
                if (ticks == 90 || ticks == 93) game.options.keyJump.setDown(true);
                if (ticks == 91 || ticks == 94) game.options.keyJump.setDown(false);
                if (ticks == 110) {
                    say("creative, jump tapped twice: flying %s in the game, %s on the server; the suit %s", player.getAbilities().flying, sFlying, SuitFlight.mode());
                    if (!player.getAbilities().flying || !sFlying) fail("A double tap of jump must give a creative player their own flight back (in the game " + player.getAbilities().flying + ", on the server " + sFlying + ")");
                    if (SuitFlight.mode() != SuitFlight.Mode.NONE) fail("Flying as in creative, the suit's own turn must not rule: " + SuitFlight.mode());
                }
                if (ticks == 120 || ticks == 123) game.options.keyJump.setDown(true);
                if (ticks == 121 || ticks == 124) game.options.keyJump.setDown(false);
                if (ticks == 140) {
                    say("creative, tapped twice again: flying %s, the suit %s", player.getAbilities().flying, SuitFlight.mode());
                    if (player.getAbilities().flying || SuitFlight.mode() != SuitFlight.Mode.FREE) fail("Tapped twice again, the pack must fly them once more: flying " + player.getAbilities().flying + ", the suit " + SuitFlight.mode());
                    SuitFlight.PACK.setDown(true);
                }
                if (ticks == 143) SuitFlight.PACK.setDown(false);
                if (ticks == 160) {
                    say("creative, thrusters switched off: flying %s, the suit %s", player.getAbilities().flying, SuitFlight.mode());
                    if (!player.getAbilities().flying) fail("With the thrusters off out here, a creative player must fly as creative players do, not drift");
                    SuitFlight.PACK.setDown(true);
                }
                if (ticks == 163) SuitFlight.PACK.setDown(false);
                if (ticks == 180) {
                    say("creative, thrusters switched on again: flying %s, the suit %s", player.getAbilities().flying, SuitFlight.mode());
                    if (player.getAbilities().flying || SuitFlight.mode() != SuitFlight.Mode.FREE) fail("Thrusters on again, the pack must fly them: flying " + player.getAbilities().flying + ", the suit " + SuitFlight.mode());
                    CosmosClientSmoke.server(SuitSmoke::strip);
                    game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                }
                if (ticks == 215) floatAt = SuitPoses.ownLimbs();
                if (ticks == 225) CosmosClientSmoke.capture("float-no-suit.png");
                if (ticks == 240) {
                    float[] now = SuitPoses.ownLimbs();
                    say("no suit, flying as in creative in space: flying %s, weightless %s, held by the float %.2f, the right arm %.2f forward; drifted %.3f in 25 ticks",
                            player.getAbilities().flying, SuitFlight.weightless(), SuitPoses.ownHold(), -now[0], Math.abs(now[0] - floatAt[0]) + Math.abs(now[6] - floatAt[6]));
                    if (!player.getAbilities().flying) fail("The torso off out here, a creative player whose flight the pack took must fly again");
                    if (!SuitFlight.weightless() || SuitPoses.ownHold() < 0.9) fail("In space without the suit, flying, a player must float all the same: weightless " + SuitFlight.weightless() + ", held " + SuitPoses.ownHold());
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    next("magnetic boots: a craft's hull holds them wherever their feet touch it");
                }
            }
            case 13 -> {
                if (ticks == 1) {
                    keys(game, false, false, false, false);
                    craft = null; craftAt = null; spotBefore = null;
                    CosmosClientSmoke.server(p -> {
                        p.setGameMode(GameType.SURVIVAL);
                        suitUp(p);
                        long time = p.level().getGameTime();
                        Vec3 middle = CelestialBodies.EARTH.center(time), from = CosmosCommand.before(CelestialBodies.EARTH, 20, time).subtract(middle);
                        Vec3 flat = new Vec3(from.x, 0, from.z).normalize().scale(CelestialBodies.EARTH.halfSize() * 20);
                        CosmosClientSmoke.toSpace(p, new Vec3(middle.x + flat.x + 30, 100, middle.z + flat.z + 30), 180, 0);
                        p.setDeltaMovement(Vec3.ZERO);
                        p.getAbilities().flying = true;
                        p.onUpdateAbilities();
                    });
                }
                if (ticks == 50) CosmosClientSmoke.server(SuitSmoke::buildBlock);
                if (ticks == 60) CosmosClientSmoke.server(SuitSmoke::findBlock);
                if (ticks == 70) CosmosClientSmoke.server(p -> { p.getAbilities().flying = false; p.onUpdateAbilities(); });
                if (ticks == 80) SuitFlight.turnTo(new Quaterniond().rotationZ(-Math.PI / 2));
                if (ticks == 85) keys(game, false, false, false, true);
                if (ticks == 95) keys(game, false, false, false, false);
                if (ticks == 160) {
                    say("in the suit's own boots, pushed feet first at a craft's wall: held %s, the suit %s, %.2f blocks from its middle", SableCrew.onDeck(), SuitFlight.mode(), apart(game));
                    if (SableCrew.onDeck()) fail("In the suit's own boots a craft's wall must not hold its wearer: held on its " + SableCrew.heldFace() + " face");
                    if (!(apart(game) < 6)) fail("Pushed at the craft's wall, its wearer must come to it: " + apart(game) + " blocks from its middle");
                    CosmosClientSmoke.server(p -> p.setItemSlot(EquipmentSlot.FEET, new ItemStack(SuitContent.MAGNETIC_BOOTS.get())));
                }
                if (ticks == 200) {
                    Vec3 headWay = head();
                    say("in magnetic boots: held %s on its %s face, the suit %s, its head %.2f %.2f %.2f; a face took them %d times",
                            SableCrew.onDeck(), SableCrew.heldFace(), SuitFlight.mode(), headWay.x, headWay.y, headWay.z, SableEva.magneticTakes);
                    if (!SableCrew.onDeck() || SableCrew.heldFace() != Direction.EAST) fail("In magnetic boots the craft's east wall must hold its wearer: held " + SableCrew.onDeck() + " on " + SableCrew.heldFace());
                    if (SuitFlight.mode() != SuitFlight.Mode.DECK) fail("Held on a wall the suit must stand upright to it: " + SuitFlight.mode());
                    if (headWay.x < 0.9) fail("Standing on the east wall the suit's head must point east, away from it: " + headWay);
                    spotBefore = SableCrew.heldSpot();
                    dBefore = apart(game);
                    CosmosClientSmoke.server(p -> spin(p, new Vec3(2, 0, 0), new Vec3(0, 0.6, 0)));
                }
                if (ticks == 250) game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (ticks == 262) CosmosClientSmoke.capture("suit-magnetic-boots.png");
                if (ticks == 270) game.options.setCameraType(CameraType.FIRST_PERSON);
                if (ticks == 280) {
                    Vec3 spot = SableCrew.heldSpot();
                    double apart = apart(game), moved = spot == null || spotBefore == null ? Double.NaN : spot.distanceTo(spotBefore);
                    say("the craft sent 40 blocks a second and turning 34 degrees a second, 80 ticks on: held %s on its %s face, the feet moved %.4f on it, %.2f blocks from its middle (%.2f before)",
                            SableCrew.onDeck(), SableCrew.heldFace(), moved, apart, dBefore);
                    if (!SableCrew.onDeck() || SableCrew.heldFace() != Direction.EAST) fail("The wall must go on holding its wearer as the craft goes and turns");
                    if (!(moved < 0.01)) fail("The wall must keep its wearer where they stand on it: moved " + moved);
                    if (!(Math.abs(apart - dBefore) < 0.3)) fail("Held on the wall, its wearer must keep their distance from the craft's middle: " + apart + " (" + dBefore + " before)");
                    keys(game, true, false, false, false);
                }
                if (ticks == 340) {
                    keys(game, false, false, false, false);
                    Vec3 spot = SableCrew.heldSpot();
                    double walked = spot == null || spotBefore == null ? Double.NaN : spot.distanceTo(spotBefore);
                    say("walked forward 60 ticks along the wall: held %s on its %s face, %.2f blocks from where they stood", SableCrew.onDeck(), SableCrew.heldFace(), walked);
                    if (!SableCrew.onDeck()) fail("Walking along the wall to its edge, magnetic boots must hold at the edge, not let go");
                    if (!(walked > 1.5 && walked < 4)) fail("Walking along the wall its wearer must go along it, and stop at its edge: " + walked + " blocks");
                }
                if (ticks == 350) keys(game, false, false, true, false);
                if (ticks == 353) keys(game, false, false, false, false);
                if (ticks == 380) {
                    say("jump pressed on the wall: held %s, the suit %s, %.2f blocks from the craft's middle", SableCrew.onDeck(), SuitFlight.mode(), apart(game));
                    if (SableCrew.onDeck() || SuitFlight.mode() != SuitFlight.Mode.FREE) fail("A jump must let go of the wall: held " + SableCrew.onDeck() + ", the suit " + SuitFlight.mode());
                    next("done");
                }
            }
            case 100 -> {
                if (ticks == 1) {
                    CosmosClientSmoke.server(p -> { suitUp(p); p.setGameMode(GameType.SURVIVAL); });
                    command("cosmos view earth 4");
                }
                if (!arrived(CelestialBodies.SPACE, 5)) return false;
                if (t == 40) { game.options.hideGui = true; game.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
                if (t == 60) FrameGrabber.start(game, "suit-flight");
                if (t == 80) player.turn(70 / 0.15, 0);
                if (t >= 115 && t < 127) player.turn(-70 / 12.0 / 0.15, 0);
                if (t == 155) game.options.keyRight.setDown(true);
                if (t == 180) game.options.keyRight.setDown(false);
                if (t == 195) keys(game, false, false, true, false);
                if (t == 215) keys(game, false, false, false, false);
                if (t == 230) keys(game, true, false, false, false);
                if (t == 250) keys(game, false, false, false, false);
                if (t == 265) game.options.keyDown.setDown(true);
                if (t == 290) game.options.keyDown.setDown(false);
                if (t == 305) game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                if (t == 315) keys(game, false, true, true, false);
                if (t == 340) keys(game, false, false, false, false);
                if (t == 360) game.options.setCameraType(CameraType.FIRST_PERSON);
                if (t == 375) player.turn(80 / 0.15, 0);
                if (t >= 410 && t < 426) player.turn(-80 / 16.0 / 0.15, -1.5 / 0.15);
                if (t == 450) keys(game, false, true, false, false);
                if (t == 470) keys(game, false, false, false, false);
                if (t == 500) {
                    int frames = FrameGrabber.stop();
                    game.options.hideGui = false;
                    if (frames < 100) fail("The clip took too few frames: " + frames);
                    next("done");
                }
            }
            default -> { return finish(game); }
        }
        return false;
    }

    private static void place(ServerPlayer player, double above) {
        var earth = CelestialBodies.EARTH;
        long time = player.level().getGameTime();
        var spawn = player.server.overworld().getSharedSpawnPos();
        Vec3 at = earth.spacePosition(new Vec3(spawn.getX() + 0.5, earth.surfaceAltitude(above), spawn.getZ() + 0.5), time);
        CosmosClientSmoke.toSpace(player, at, player.getYRot(), 0);
        player.setDeltaMovement(Vec3.ZERO);
    }
    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        deck = BlockPos.containing(player.position()).below(2);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setBlockAndUpdate(deck.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                deck.getX() - 2, deck.getY(), deck.getZ() - 2, deck.getX() + 2, deck.getY(), deck.getZ() + 2));
    }
    private static void board(ServerPlayer player) {
        var level = player.serverLevel();
        var crafts = SubLevelContainer.getContainer(level);
        ServerSubLevel sub = null;
        if (crafts != null) for (var any : crafts.getAllSubLevels())
            if (any instanceof ServerSubLevel found && found.logicalPose().position().distance(deck.getX() + 0.5, deck.getY() + 0.5, deck.getZ() + 0.5) < 4) sub = found;
        if (sub == null) { serverFailure = "The deck must have become a craft in space"; return; }
        craft = sub.getUniqueId();
        CraftGravity.exempt(sub, true);
        Vector3d at = new Vector3d(deck.getX() + 0.5, deck.getY() + 1.0, deck.getZ() + 0.5);
        player.teleportTo(level, at.x, at.y, at.z, Set.of(), player.getYRot(), 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        Vector3d spot = sub.logicalPose().transformPositionInverse(new Vector3d(at));
        ((PlayerFreezeExtension) player).sable$freezeTo(craft, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft, spot)));
    }
    private static void buildBlock(ServerPlayer player) {
        var level = player.serverLevel();
        BlockPos at = BlockPos.containing(player.getEyePosition());
        deck = at.offset(-5, -1, 0);
        for (int dx = -7; dx <= -3; dx++) for (int dy = -2; dy <= 1; dy++) for (int dz = -2; dz <= 2; dz++)
            level.setBlockAndUpdate(at.offset(dx, dy, dz), Blocks.OAK_PLANKS.defaultBlockState());
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                at.getX() - 7, at.getY() - 2, at.getZ() - 2, at.getX() - 3, at.getY() + 1, at.getZ() + 2));
    }
    private static void findBlock(ServerPlayer player) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        ServerSubLevel sub = null;
        if (crafts != null) for (var any : crafts.getAllSubLevels())
            if (any instanceof ServerSubLevel found && found.logicalPose().position().distance(deck.getX() + 0.5, deck.getY() + 0.5, deck.getZ() + 0.5) < 4) sub = found;
        if (sub == null) { serverFailure = "The block must have become a craft in space"; return; }
        craft = sub.getUniqueId();
        CraftGravity.exempt(sub, true);
    }
    private static void spin(ServerPlayer player, Vec3 velocity, Vec3 turning) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        if (crafts == null || craft == null || !(crafts.getSubLevel(craft) instanceof ServerSubLevel sub)) { serverFailure = "The craft must be in space to be sent along"; return; }
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        Vector3d now = handle.getAngularVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(new Vector3d(velocity.x * 20, velocity.y * 20, velocity.z * 20), new Vector3d(turning.x, turning.y, turning.z).sub(now));
    }
    private static void send(ServerPlayer player, Vec3 velocity) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        if (crafts == null || craft == null || !(crafts.getSubLevel(craft) instanceof ServerSubLevel sub)) { serverFailure = "The craft must be in space to be sent along"; return; }
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(new Vector3d(velocity.x * 20, velocity.y * 20, velocity.z * 20), handle.getAngularVelocity(new Vector3d()).negate());
    }
    private static double apart(Minecraft game) {
        UUID id = craft;
        if (id != null && SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts
                && crafts.getSubLevel(id) instanceof ClientSubLevel on) {
            var middle = on.logicalPose().position();
            return game.player.position().distanceTo(new Vec3(middle.x(), middle.y(), middle.z()));
        }
        return Double.NaN;
    }

    private static boolean finish(Minecraft game) {
        if (ticks == 1) CosmosClientSmoke.server(p -> {
            Oxygen.forced = null;
            p.setGameMode(GameType.CREATIVE);
            strip(p);
            p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), "cosmos tp earth");
        });
        if (ticks < 80) return false;
        keys(game, false, false, false, false);
        System.out.println("COSMOS_SMOKE: suit: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "The space suit: " + String.join("; ", FAILURES));
        return true;
    }
    private static void next(String what) {
        step++; ticks = 0; mark = 0;
        System.out.println("COSMOS_SMOKE: suit step " + step + ": " + what);
    }
    private static void say(String format, Object... values) { System.out.println("COSMOS_SMOKE: suit: " + String.format(Locale.ROOT, format, values)); }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: suit FAILURE: " + what);
    }
    private static boolean near(int rgb, int wanted, int by) {
        return Math.abs(((rgb >> 16) & 255) - ((wanted >> 16) & 255)) <= by && Math.abs(((rgb >> 8) & 255) - ((wanted >> 8) & 255)) <= by && Math.abs((rgb & 255) - (wanted & 255)) <= by;
    }
    private static BufferedImage shot(Minecraft game, String file) {
        Path path = game.gameDirectory.toPath().resolve("screenshots").resolve(file);
        if (!Files.exists(path)) return null;
        try { return ImageIO.read(path.toFile()); } catch (Exception partial) { return null; }
    }

    private SuitSmoke() {}
}
