package com.beyondthecosmos.client.space.sable;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.space.CraftClock;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.PoseKept;
import com.beyondthecosmos.space.sable.CabinEyes;
import com.beyondthecosmos.suit.Suit;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.LivingEntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.lang.reflect.Field;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;

public final class SableCrew {
    public static boolean aboard(Player player) {
        if (((PlayerFreezeExtension) player).sable$getFrozenToSubLevel() != null || held != null) return true;
        if (SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) != null) return true;
        return deck(player) != null;
    }

    @Nullable public static UUID craftAboard(Player player) {
        if (held != null) return held.craft();
        UUID frozen = ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel();
        if (frozen != null) return frozen;
        var on = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player);
        if (on != null) return on.getUniqueId();
        var near = deck(player);
        return near == null ? null : near.getUniqueId();
    }

    public record Chord(UUID craft, Vec3 from, Vec3 to, double fromTick, double toTick) {}
    @Nullable public static Chord chord(Player player) {
        UUID id = craftAboard(player);
        if (id == null) return null;
        if (!(SubLevelContainer.getContainer(player.level()) instanceof ClientSubLevelContainer crafts)
                || !(crafts.getSubLevel(id) instanceof ClientSubLevel on)) return null;
        var state = crafts.getInterpolation();
        if (state == null) return null;
        var world = player.level().dimension();
        double fromTick = CraftClock.gameTime(world, state.lastInterpolationTick), toTick = CraftClock.gameTime(world, state.mostRecentInterpolationTick);
        if (!Double.isFinite(fromTick) || !Double.isFinite(toTick)) return null;
        var last = on.lastPose().position();
        var newest = on.logicalPose().position();
        return new Chord(id, new Vec3(last.x(), last.y(), last.z()), new Vec3(newest.x(), newest.y(), newest.z()), fromTick, toTick);
    }

    public static double drawnTick(Player player, float partial) {
        if (!aboard(player)) return Double.NaN;
        if (!(SubLevelContainer.getContainer(player.level()) instanceof ClientSubLevelContainer crafts)) return Double.NaN;
        var state = crafts.getInterpolation();
        if (state == null) return Double.NaN;
        return CraftClock.gameTime(player.level().dimension(),
                state.lastInterpolationTick + (state.mostRecentInterpolationTick - state.lastInterpolationTick) * partial);
    }

    public static double drawnOn(Level level) {
        var state = SubLevelContainer.getContainer(level) instanceof ClientSubLevelContainer crafts ? crafts.getInterpolation() : null;
        double ticks = state == null ? 1 : state.mostRecentInterpolationTick - state.lastInterpolationTick;
        return Double.isFinite(ticks) ? Math.max(1, ticks) : 1;
    }

    public static void carriedFar(Player player) {
        double ticks = drawnOn(player.level());
        if (ticks > 2 && SableCompanion.INSTANCE.getTrackingSubLevel(player) != null)
            ((LivingEntityMovementExtension) player).sable$getInheritedVelocity().div(ticks);
    }

    @Nullable
    private static SubLevelAccess deck(Player player) {
        var on = SableCompanion.INSTANCE.getTrackingSubLevel(player);
        if (on == null) on = SableCompanion.INSTANCE.getLastTrackingSubLevel(player);
        return on != null && on.boundingBox().toMojang().inflate(1.5).intersects(player.getBoundingBox()) ? on : null;
    }

    private record Held(UUID craft, Vec3 spot, Direction face) {
        Held(UUID craft, Vec3 spot) { this(craft, spot, Direction.UP); }
    }
    @Nullable private static Held held;

    public static boolean onDeck() {
        var player = Minecraft.getInstance().player;
        return held != null || player != null && ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel() != null;
    }
    public static boolean carried(Player player) {
        return held != null || ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel() != null;
    }
    @Nullable public static Quaterniondc deckTurn(float partial) {
        var game = Minecraft.getInstance();
        UUID craft = held != null ? held.craft() : game.player == null ? null : ((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel();
        if (craft == null || game.level == null) return null;
        var crafts = SubLevelContainer.getContainer(game.level);
        if (!(crafts != null && crafts.getSubLevel(craft) instanceof ClientSubLevel on)) return null;
        var turn = on.renderPose(partial).orientation();
        return held == null || held.face() == Direction.UP ? turn : new Quaterniond(turn).mul(faceTurn(held.face()));
    }
    @Nullable public static Vec3 cabinUp(Player player) {
        var turn = deckTurn(1);
        if (turn == null && player.isPassenger() && SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) instanceof ClientSubLevel on)
            turn = on.renderPose(1).orientation();
        if (turn == null) return null;
        var up = turn.transform(new Vector3d(0, 1, 0));
        return new Vec3(up.x, up.y, up.z);
    }
    @Nullable public static UUID heldCraft() {
        if (held != null) return held.craft();
        var player = Minecraft.getInstance().player;
        return player == null ? null : ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel();
    }
    @Nullable public static Vec3 heldSpot() {
        if (held != null) return held.spot();
        var player = Minecraft.getInstance().player;
        var anchor = player == null || ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel() == null ? null : ((PlayerFreezeExtension) player).sable$getFrozenToSubLevelAnchor();
        return anchor == null ? null : new Vec3(anchor.x(), anchor.y(), anchor.z());
    }
    @Nullable private static Held lastMoved;
    @Nullable private static Vec3 lastPlaced;
    @Nullable public static UUID lastHeldCraft() { return lastMoved == null ? null : lastMoved.craft(); }
    @Nullable public static Vec3 lastHeldSpot() { return lastMoved == null ? null : lastPlaced != null ? lastPlaced : lastMoved.spot(); }
    private static void leaveDeck(Player player, Pose3dc pose) {
        if (!held.equals(lastMoved)) {
            lastMoved = held;
            lastPlaced = CabinEyes.feet(player, pose, placeFor(player, pose, held.spot(), held.face()));
        }
        steppedOffTick = player.tickCount;
    }
    @Nullable public static Vec3 lastHeldUp(Level level) {
        return lastMoved != null && SubLevelContainer.getContainer(level) instanceof ClientSubLevelContainer crafts
                && crafts.getSubLevel(lastMoved.craft()) instanceof ClientSubLevel on && !on.isRemoved()
                ? on.logicalPose().transformNormal(normal(lastMoved.face())) : null;
    }
    @Nullable public static Direction heldFace() { return held == null ? null : held.face(); }
    public static Vec3 heldUp() { return held == null ? new Vec3(0, 1, 0) : normal(held.face()); }
    static void take(UUID craft, Vec3 spot) { take(craft, spot, Direction.UP); }
    static void take(UUID craft, Vec3 spot, Direction face) {
        held = new Held(craft, spot, face);
        deckWas = null;
        strayTicks = 0;
        SableGravity.reset();
    }

    @Nullable public static Vec3 outOfSeat(Player player, @Nullable UUID craft, @Nullable Vec3 seatTop) {
        if (craft == null || lastFrozen != null || ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel() != null
                || !(SubLevelContainer.getContainer(player.level()) instanceof ClientSubLevelContainer crafts)
                || !(crafts.getSubLevel(craft) instanceof ClientSubLevel on) || on.isRemoved()) return null;
        Vec3 spot = on.logicalPose().transformPositionInverse(player.position());
        boolean seatSays = seatTop != null && spot.distanceToSqr(seatTop) > 4;
        double reach = 1.5 + (seatSays ? 2 * SableEva.speedAt(player.level(), crafts, on, seatTop).length() : 0);
        if (!on.boundingBox().toMojang().inflate(reach).intersects(player.getBoundingBox())) return null;
        if (seatSays) {
            spot = seatTop;
            byTheSeat++;
        }
        Vec3 goes = SableEva.speedAt(player.level(), crafts, on, spot);
        Vec3 standing = spot;
        for (int step = 0; step < 8 && blocked(player.level(), player, standing); step++) standing = standing.add(0, 0.125, 0);
        take(craft, blocked(player.level(), player, standing) ? spot : standing);
        return goes;
    }

    public static int byTheSeat;

    @Nullable public static Vec3 seatTop(Player player, @Nullable UUID craft) {
        var seat = player.getVehicle();
        if (craft == null || seat == null || !(SubLevelContainer.getContainer(player.level()) instanceof ClientSubLevelContainer crafts)
                || !(crafts.getSubLevel(craft) instanceof ClientSubLevel on)) return null;
        var blocks = on.getPlot().getBoundingBox();
        Vec3 at = seat.position();
        if (blocks == null || !blocks.contains(Mth.floor(at.x), Mth.floor(at.y), Mth.floor(at.z))) return null;
        return at.add(0, 0.5, 0);
    }

    public static Vec3 offCraft(Player player) {
        var sables = ((LivingEntityMovementExtension) player).sable$getInheritedVelocity();
        Vec3 was = new Vec3(sables.x, sables.y, sables.z);
        sables.zero();
        return was;
    }

    static Quaterniond faceTurn(Direction face) {
        return switch (face) {
            case UP -> new Quaterniond();
            case DOWN -> new Quaterniond().rotateX(Math.PI);
            case NORTH -> new Quaterniond().rotateX(-Math.PI / 2);
            case SOUTH -> new Quaterniond().rotateX(Math.PI / 2);
            case EAST -> new Quaterniond().rotationZ(-Math.PI / 2);
            case WEST -> new Quaterniond().rotationZ(Math.PI / 2);
        };
    }
    static Vec3 fromFace(Vec3 v, Direction face) {
        if (face == Direction.UP) return v;
        var t = faceTurn(face).transform(new Vector3d(v.x, v.y, v.z));
        return new Vec3(t.x, t.y, t.z);
    }
    private static Vec3 toFace(Vec3 v, Direction face) {
        if (face == Direction.UP) return v;
        var t = faceTurn(face).transformInverse(new Vector3d(v.x, v.y, v.z));
        return new Vec3(t.x, t.y, t.z);
    }
    private static Vec3 normal(Direction face) { return Vec3.atLowerCornerOf(face.getNormal()); }

    static Vec3 placeFor(Player player, Pose3dc pose, Vec3 spot, Direction face) {
        double eye = player.getEyeHeight();
        return pose.transformPosition(spot.add(normal(face).scale(eye))).subtract(0, eye, 0);
    }

    @Nullable static Direction magneticFace(Level level, Player player, Vec3 eyeAt, Vec3 feetWay) {
        Direction best = null;
        double bestDot = 0.64, eye = player.getEyeHeight();
        for (Direction toward : Direction.values()) {
            if (toward == Direction.DOWN) continue;
            Vec3 d = normal(toward);
            double dot = feetWay.dot(d);
            if (dot <= bestDot || !blocked(level, player, eyeAt.add(d.scale(eye + 0.2)), toward.getOpposite())) continue;
            best = toward;
            bestDot = dot;
        }
        return best == null ? null : best.getOpposite();
    }
    @Nullable static Vec3 feetOn(Level level, Player player, Vec3 eyeAt, Direction face) {
        double eye = player.getEyeHeight();
        Vec3 toward = normal(face).scale(-1), feet = eyeAt.add(toward.scale(eye - 0.6));
        for (int step = 0; step < 32 && blocked(level, player, feet, face); step++) feet = feet.add(normal(face).scale(1.0 / 32));
        if (blocked(level, player, feet, face)) return null;
        for (int step = 0; step < 64; step++) {
            Vec3 on = feet.add(toward.scale(1.0 / 32));
            if (blocked(level, player, on, face)) return feet;
            feet = on;
        }
        return null;
    }
    @Nullable private static Held lastFrozen;

    public static void noteHold(Player player) {
        var freeze = (PlayerFreezeExtension) player;
        UUID frozen = freeze.sable$getFrozenToSubLevel();
        var anchor = frozen == null ? null : freeze.sable$getFrozenToSubLevelAnchor();
        if (anchor == null) return;
        lastFrozen = new Held(frozen, new Vec3(anchor.x(), anchor.y(), anchor.z()));
        held = null;
        deckWas = null;
        strayTicks = 0;
        awaiting = 0;
        SableGravity.reset();
    }

    public static void holdToDeck(LocalPlayer player) {
        SableGravity.tick();
        var freeze = (PlayerFreezeExtension) player;
        UUID frozen = freeze.sable$getFrozenToSubLevel();
        if (frozen != null) {
            var anchor = freeze.sable$getFrozenToSubLevelAnchor();
            lastFrozen = anchor == null ? null : new Held(frozen, new Vec3(anchor.x(), anchor.y(), anchor.z()));
        }
        if (player.isPassenger() || SpaceCarry.flies(player) || frozen != null) {
            why = frozen != null ? "Sable holds them" : player.isPassenger() ? "seated" : "flying";
            letGo();
            if (frozen == null && lastFrozen != null && !player.isPassenger() && CabinEyes.applies(player.level())
                    && SubLevelContainer.getContainer(player.level()) instanceof ClientSubLevelContainer all
                    && all.getSubLevel(lastFrozen.craft()) instanceof ClientSubLevel on) {
                var pose = on.logicalPose();
                Vec3 by = CabinEyes.place(player, pose, lastFrozen.spot()).subtract(pose.transformPosition(lastFrozen.spot()));
                player.setPos(player.position().add(by));
                player.xo += by.x; player.yo += by.y; player.zo += by.z;
                player.xOld += by.x; player.yOld += by.y; player.zOld += by.z;
            }
            if (frozen == null) lastFrozen = null;
            return;
        }
        var crafts = SubLevelContainer.getContainer(player.level());
        if (held == null && lastFrozen != null && crafts != null && crafts.getSubLevel(lastFrozen.craft()) != null) held = lastFrozen;
        lastFrozen = null;
        boolean pack = Suit.pack(player);
        SubLevelAccess on = held == null ? (pack ? null : deck(player)) : crafts == null ? null : crafts.getSubLevel(held.craft());
        boolean inside = false;
        if (on == null && held == null && !pack && crafts instanceof ClientSubLevelContainer all) {
            on = inside(player, all);
            inside = on != null;
        }
        Direction pull = on == null ? null : pullFor(player, on);
        if (inside && pull == null) on = null;
        if (on != null) awaiting = 0;
        else if (held != null && awaiting > 0 && !player.input.jumping) {
            awaiting--;
            why = "waiting for its craft";
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
            return;
        }
        if (on == null || (player.input.jumping && pull == null)) {
            why = on != null ? "jumped" : held != null ? "its craft gone from this game" : "no deck under them";
            if (on != null && held != null) leaveDeck(player, on.logicalPose());
            letGo();
            return;
        }
        var pose = on.logicalPose();
        if (held == null) {
            Vec3 spot = CabinEyes.feet(player, pose, player.position());
            if (pull == null && !stands(player.level(), player, spot)) {
                Vec3 placed = pose.transformPositionInverse(player.position());
                if (stands(player.level(), player, placed)) spot = placed;
            }
            for (int step = 0; step < 8 && blocked(player.level(), player, spot); step++) spot = spot.add(0, 0.125, 0);
            if (pull == null && (blocked(player.level(), player, spot) || !blocked(player.level(), player, spot.subtract(0, 0.5, 0)))) { why = "not on its floor"; return; }
            held = new Held(on.getUniqueId(), spot);
            SableGravity.reset();
        }
        var at = pose.position();
        Vec3 craftAt = new Vec3(at.x(), at.y(), at.z());
        if (deckWas != null && craftAt.distanceTo(deckWas) > STRAY && strayTicks < STRAY_FOR) {
            why = "its craft drawn " + Math.round(craftAt.distanceTo(deckWas)) + " blocks off: not followed";
            strayTicks++;
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
            return;
        }
        strayTicks = 0;
        deckWas = craftAt;
        if (pull != null) {
            pulledHold(player, pose, pull);
            return;
        }
        if (SableGravity.pulled() && !leftPull(player, pose)) return;
        Vec3 spot = held.spot();
        Direction face = held.face();
        float forward = player.input.forwardImpulse, left = player.input.leftImpulse;
        if (forward != 0 || left != 0) {
            Vec3 ahead = toFace(DeckHeading.ahead(player, pose, face), face);
            Vec3 side = new Vec3(ahead.z, 0, -ahead.x);
            Vec3 step = ahead.scale(forward).add(side.scale(left));
            if (step.lengthSqr() > 1) step = step.normalize();
            step = step.scale(WALK * (player.isSprinting() ? 1.3 : 1));
            Vec3 before = spot;
            Vec3 along = spot.add(fromFace(new Vec3(step.x, 0, 0), face));
            if (!blocked(player.level(), player, along, face)) spot = along;
            along = spot.add(fromFace(new Vec3(0, 0, step.z), face));
            if (!blocked(player.level(), player, along, face)) spot = along;
            if (!blocked(player.level(), player, spot.subtract(normal(face).scale(0.5)), face)) {
                if (!Suit.magnetic(player)) {
                    why = "walked off its edge";
                    walkedOffStep = pose.transformNormal(spot.subtract(before));
                    walkedOffTick = player.tickCount;
                    leaveDeck(player, pose);
                    letGo();
                    return;
                }
                spot = before;
            }
            held = new Held(held.craft(), spot, face);
        }
        Vec3 placed = placeFor(player, pose, spot, face);
        player.setPos(placed);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        why = "held";
        placedTick = player.tickCount;
        lastMoved = held;
        lastPlaced = CabinEyes.feet(player, pose, placed);
        tell(held);
    }
    @Nullable private static Direction pullFor(LocalPlayer player, SubLevelAccess on) {
        if (!(on instanceof ClientSubLevel craft) || craft.isRemoved()) return null;
        Vec3 spot = held != null ? held.spot() : CabinEyes.feet(player, craft.logicalPose(), player.position());
        return SableGravity.pullAt(player.level(), craft, SableGravity.middle(player, spot, held != null ? held.face() : Direction.UP));
    }
    @Nullable private static SubLevelAccess inside(Player player, ClientSubLevelContainer crafts) {
        return around(crafts, player.getEyePosition());
    }
    @Nullable public static ClientSubLevel around(ClientSubLevelContainer crafts, Vec3 place) {
        ClientSubLevel best = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (var craft : crafts.getAllSubLevels()) {
            if (craft.isRemoved() || !craft.boundingBox().toMojang().contains(place)) continue;
            double distance = craft.getPlot().getBoundingBox().toAABB().distanceToSqr(craft.logicalPose().transformPositionInverse(place));
            if (distance < nearest) {
                nearest = distance;
                best = craft;
            }
        }
        return best;
    }
    private static boolean stands(Level level, Player player, Vec3 spot) {
        for (int step = 0; step < 8 && blocked(level, player, spot); step++) spot = spot.add(0, 0.125, 0);
        return !blocked(level, player, spot) && blocked(level, player, spot.subtract(0, 0.5, 0));
    }

    private static void pulledHold(LocalPlayer player, Pose3dc pose, Direction up) {
        var moved = SableGravity.step(player, held.craft(), pose, held.spot(), held.face(), up);
        held = new Held(held.craft(), moved.spot(), moved.face());
        Vec3 placed = SableGravity.place(player, pose, moved.spot(), moved.face());
        player.setPos(placed);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.setOnGround(moved.grounded());
        why = moved.grounded() ? "in a pull, standing" : "in a pull, in the air";
        placedTick = player.tickCount;
        lastMoved = held;
        lastPlaced = CabinEyes.feet(player, pose, placed);
        tell(held);
    }
    private static boolean leftPull(LocalPlayer player, Pose3dc pose) {
        if (SableGravity.grounded() && (held.face() == Direction.UP || Suit.magnetic(player))) {
            SableGravity.left(player, null);
            return true;
        }
        Vec3 goes = pose.transformNormal(SableGravity.motion());
        why = "out of the pull: floating on";
        walkedOffStep = goes;
        walkedOffTick = steppedOffTick = player.tickCount;
        SableGravity.left(player, goes);
        letGo();
        return false;
    }

    private static final double WALK = 0.13;
    private static int placedTick = Integer.MIN_VALUE / 2;

    @Nullable static UUID heldSince(Player player) {
        return held == null || ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel() != null || player.tickCount - placedTick > 2 ? null : held.craft();
    }
    static Vec3 heldPlace(Player player, Pose3dc pose) {
        return placeFor(player, pose, held.spot(), held.face());
    }
    @Nullable public static Vec3 deckMotion(Player player) {
        if (held == null || !(SubLevelContainer.getContainer(player.level()) instanceof ClientSubLevelContainer crafts)
                || !(crafts.getSubLevel(held.craft()) instanceof ClientSubLevel on) || on.isRemoved()) return null;
        return SableEva.speedAt(player.level(), crafts, on, held.spot());
    }
    public static Vec3 walkedOff(Player player) {
        return walkedOffStep != null && walkedOffTick == player.tickCount ? walkedOffStep : Vec3.ZERO;
    }
    @Nullable private static Vec3 walkedOffStep;
    private static int walkedOffTick = Integer.MIN_VALUE / 2;
    public static boolean steppedOff(Player player) { return steppedOffTick == player.tickCount; }
    private static int steppedOffTick = Integer.MIN_VALUE / 2;
    public static String why = "";
    @Nullable private static Vec3 deckWas;
    private static int strayTicks;
    private static final double STRAY = 20_000;
    private static final int STRAY_FOR = 20;

    public static void shifted(Vec3 by) { if (deckWas != null) deckWas = deckWas.add(by); }

    public static void letGo() {
        held = null;
        deckWas = null;
        strayTicks = 0;
        awaiting = 0;
        SableGravity.reset();
        tell(null);
    }

    private static final int AWAIT = 40;
    private static int awaiting;
    public static void moved(UUID from, UUID to, Vec3 by) {
        if (held != null && held.craft().equals(from)) {
            held = new Held(to, held.spot().add(by), held.face());
            deckWas = null;
            strayTicks = 0;
            awaiting = AWAIT;
        }
        if (lastMoved != null && lastMoved.craft().equals(from)) {
            lastMoved = new Held(to, lastMoved.spot().add(by), lastMoved.face());
            if (lastPlaced != null) lastPlaced = lastPlaced.add(by);
        }
    }

    @Nullable private static Held told;
    private static int toldAgo;
    private static void tell(@Nullable Held now) {
        toldAgo++;
        if (Objects.equals(now, told) && (now == null || toldAgo < 10)) return;
        if (Minecraft.getInstance().getConnection() == null) return;
        told = now;
        toldAgo = 0;
        PacketDistributor.sendToServer(now == null
                ? new DeckSpot(DeckSpot.NONE, 0, 0, 0)
                : new DeckSpot(now.craft(), now.spot().x, now.spot().y, now.spot().z));
    }

    static boolean blocked(Level level, Player player, Vec3 spot) { return blocked(level, player, spot, Direction.UP); }
    static boolean blocked(Level level, Player player, Vec3 spot, Direction face) {
        var size = player.getDimensions(player.getPose());
        double w = size.width() / 2, h = size.height();
        double x0 = spot.x - w, x1 = spot.x + w, y0 = spot.y - w, y1 = spot.y + w, z0 = spot.z - w, z1 = spot.z + w;
        switch (face) {
            case UP -> { y0 = spot.y; y1 = spot.y + h; }
            case DOWN -> { y0 = spot.y - h; y1 = spot.y; }
            case EAST -> { x0 = spot.x; x1 = spot.x + h; }
            case WEST -> { x0 = spot.x - h; x1 = spot.x; }
            case SOUTH -> { z0 = spot.z; z1 = spot.z + h; }
            case NORTH -> { z0 = spot.z - h; z1 = spot.z; }
        }
        return meets(level, new AABB(x0, y0, z0, x1, y1, z1).deflate(1.0E-4));
    }
    static boolean headBlocked(Level level, Player player, Vec3 eyeAt) {
        var size = player.getDimensions(player.getPose());
        double half = Math.max(0.05, Math.min(size.width() / 2, size.height() - player.getEyeHeight()) - 0.01);
        return meets(level, new AABB(eyeAt, eyeAt).inflate(half));
    }
    private static boolean meets(Level level, AABB box) {
        for (BlockPos at : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            var shape = level.getBlockState(at).getCollisionShape(level, at);
            if (!shape.isEmpty() && shape.bounds().move(at).intersects(box)) return true;
        }
        return false;
    }

    private static Field heldFor;
    private static boolean unreachable;
    public static void crossed(Player player) {
        if (craftAboard(player) != null) ((PoseKept) player).cosmos$keepPose(PoseKept.ACROSS);
        held = null;
        lastFrozen = null;
        deckWas = null;
        strayTicks = 0;
        awaiting = 0;
        SableGravity.reset();
        if (unreachable) return;
        try {
            if (heldFor == null) {
                heldFor = Player.class.getDeclaredField("sable$frozenTicks");
                heldFor.setAccessible(true);
            }
            heldFor.setInt(player, 0);
        } catch (ReflectiveOperationException | RuntimeException e) {
            unreachable = true;
            BeyondTheCosmos.LOGGER.debug("Could not reach Sable's count of ticks held to a craft", e);
        }
    }

    private SableCrew() {}
}
