package com.beyondthecosmos.client.space.sable;

import com.beyondthecosmos.client.suit.SuitFlight;
import com.beyondthecosmos.space.CraftClock;
import com.beyondthecosmos.space.PoseKept;
import com.beyondthecosmos.space.sable.CabinEyes;
import com.beyondthecosmos.suit.Suit;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class SableEva {
    private static final double REACH = 64, BRAKE_REACH = 256;
    private static final double FASTEST = 8;
    private static final double LANDING = 0.3;
    private record Kept(UUID craft, Vec3 off, Vec3 past, Vec3 place, Vec3 motion, double eye) {}
    @Nullable private static Kept kept;
    private static int sinceTaken = 1000;
    public static int keptOn, takenUp;
    public static int magneticTakes, pulledTakes;
    @Nullable public static Vec3 spotNow;
    public static String stoppedAs = "";

    @Nullable public static UUID keptBy(LocalPlayer player) { return kept == null || player.tickCount - keptTick > 2 ? null : kept.craft; }
    @Nullable public static Vec3 keptSpot(LocalPlayer player) { return kept == null || player.tickCount - keptTick > 2 ? null : spotNow; }
    private static int keptTick;

    @Nullable private static ClientSubLevel nearest(LocalPlayer player, ClientSubLevelContainer crafts, Vec3 position, double within) {
        ClientSubLevel best = null;
        double nearest = within * within;
        for (ClientSubLevel craft : crafts.getAllSubLevels()) {
            if (craft.isRemoved()) continue;
            Vec3 feet = CabinEyes.feet(player, lastPose(craft), position);
            if (craft.boundingBox().toMojang().distanceToSqr(lastPose(craft).transformPosition(feet)) > nearest) continue;
            double distance = craft.getPlot().getBoundingBox().toAABB().distanceToSqr(feet);
            if (distance < nearest || distance == nearest && best != null && kept != null && craft.getUniqueId().equals(kept.craft)) {
                nearest = distance;
                best = craft;
            }
        }
        return best;
    }
    private static Pose3dc lastPose(ClientSubLevel craft) {
        return craft.lastPose().rotationPoint().lengthSquared() > 0 ? craft.lastPose() : craft.logicalPose();
    }
    private static Vec3 along(ClientSubLevel craft, Vec3 place) {
        return craft.logicalPose().transformPosition(lastPose(craft).transformPositionInverse(place));
    }

    static Vec3 speedAt(Level level, ClientSubLevelContainer crafts, ClientSubLevel craft, Vec3 spot) {
        double ticks = 1;
        var state = crafts.getInterpolation();
        if (state != null) {
            double between = CraftClock.gameTime(level.dimension(), state.mostRecentInterpolationTick) - CraftClock.gameTime(level.dimension(), state.lastInterpolationTick);
            if (between >= 0.25) ticks = between;
            else if (Double.isFinite(between)) {
                Went before = WENT.get(craft);
                if (before != null) return before.at(spot);
            }
        }
        Went went = new Went(new Pose3d(lastPose(craft)), new Pose3d(craft.logicalPose()), ticks);
        WENT.put(craft, went);
        return went.at(spot);
    }
    private record Went(Pose3d from, Pose3d to, double ticks) {
        Vec3 at(Vec3 spot) { return to.transformPosition(spot).subtract(from.transformPosition(spot)).scale(1 / ticks); }
    }
    private static final Map<ClientSubLevel, Went> WENT = new WeakHashMap<>();
    private static Vec3 middle(ClientSubLevel craft) {
        var at = craft.logicalPose().position();
        return new Vec3(at.x(), at.y(), at.z());
    }

    @Nullable private static UUID trackedBefore;
    private static final double PUSHED_OUT = 0.6;
    public static void noteTracking(Player player) {
        var on = SableCompanion.INSTANCE.getTrackingSubLevel(player);
        trackedBefore = on == null ? null : on.getUniqueId();
    }

    public static boolean carriedAlong(LocalPlayer player, Vec3 from, Vec3 to) {
        Vec3 moved = to.subtract(from);
        double far = moved.length(), ticks = SableCrew.drawnOn(player.level());
        if (far < 1.0E-4) return true;
        if (!(SubLevelContainer.getContainer(player.level()) instanceof ClientSubLevelContainer crafts)) return false;
        var tracked = SableCompanion.INSTANCE.getTrackingSubLevel(player);
        UUID id = tracked != null ? tracked.getUniqueId() : trackedBefore;
        if (id == null) {
            var last = SableCompanion.INSTANCE.getLastTrackingSubLevel(player);
            id = last == null ? null : last.getUniqueId();
        }
        if (id == null || !(crafts.getSubLevel(id) instanceof ClientSubLevel craft) || craft.isRemoved()) return false;
        Vec3 goes = speedAt(player.level(), crafts, craft, lastPose(craft).transformPositionInverse(from));
        double speed = goes.length();
        boolean keptThere = kept != null && kept.craft.equals(craft.getUniqueId()) && kept.place.equals(from);
        if ((speed > PUSHED_OUT || keptThere) && to.distanceTo(along(craft, from)) <= PUSHED_OUT) return true;
        return speed > 1.0E-4 && far <= 700 * ticks && moved.dot(goes) > 0.97 * far * speed && far <= speed * (ticks + 1.5) + 0.3;
    }

    public static boolean lendCraft(LocalPlayer player) {
        if (player.isPassenger() || ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel() != null
                || !(SubLevelContainer.getContainer(player.level()) instanceof ClientSubLevelContainer crafts)) return false;
        ClientSubLevel craft;
        Vec3 at;
        UUID deck = SableCrew.heldSince(player);
        boolean byDeck = deck != null && crafts.getSubLevel(deck) instanceof ClientSubLevel on && !on.isRemoved();
        if (byDeck) {
            craft = (ClientSubLevel) crafts.getSubLevel(deck);
            at = SableCrew.heldPlace(player, craft.logicalPose());
        } else if (kept != null && spotNow != null && player.tickCount - keptTick <= 2 && crafts.getSubLevel(kept.craft) instanceof ClientSubLevel on && !on.isRemoved()) {
            craft = on;
            at = CabinEyes.place(player, on.logicalPose(), spotNow);
        } else return false;
        Vec3 spot = craft.logicalPose().transformPositionInverse(at);
        var plot = SableCompanion.INSTANCE.getContaining(player.level(), spot.x, spot.z);
        if (plot == null || !plot.getUniqueId().equals(craft.getUniqueId())) return false;
        var moved = (EntityMovementExtension) player;
        lentFrom = player.position();
        lentTracking = moved.sable$getTrackingSubLevel();
        moved.sable$setPosField(at);
        moved.sable$setTrackingSubLevel(craft);
        if (byDeck) heldSent++; else lent++;
        return true;
    }
    public static void movedByServer() { kept = null; }
    public static void takeBackCraft(LocalPlayer player) {
        var moved = (EntityMovementExtension) player;
        moved.sable$setTrackingSubLevel(lentTracking);
        if (lentFrom != null) moved.sable$setPosField(lentFrom);
        lentFrom = null;
        lentTracking = null;
    }
    @Nullable private static Vec3 lentFrom;
    @Nullable private static SubLevel lentTracking;
    public static int lent, heldSent;

    @Nullable public static Vec3[] letGo(LocalPlayer player, @Nullable UUID id, @Nullable Vec3 spot, Vec3 push) {
        if (id == null || spot == null || !(SubLevelContainer.getContainer(player.level()) instanceof ClientSubLevelContainer crafts)
                || !(crafts.getSubLevel(id) instanceof ClientSubLevel craft) || craft.isRemoved()) return null;
        Vec3 place = CabinEyes.place(player, craft.logicalPose(), spot);
        Vec3 motion = speedAt(player.level(), crafts, craft, spot).add(push);
        kept = new Kept(id, place.subtract(middle(craft)), push, place, motion, player.getEyeHeight());
        keptTick = player.tickCount;
        spotNow = spot;
        return new Vec3[] {place, motion};
    }

    @Nullable public static Vec3 past() { return kept == null ? null : kept.past; }
    @Nullable public static Vec3 velocityNear(LocalPlayer player, Vec3 position) {
        if (!(SubLevelContainer.getContainer(player.level()) instanceof ClientSubLevelContainer crafts)) return null;
        ClientSubLevel craft = nearest(player, crafts, position, BRAKE_REACH);
        return craft == null ? null : speedAt(player.level(), crafts, craft, lastPose(craft).transformPositionInverse(position));
    }

    private static void floatsUpright(LocalPlayer player) {
        if (!player.isAlive()) return;
        if (player.getPose() != Pose.STANDING) player.setPose(Pose.STANDING);
        ((PoseKept) player).cosmos$keepPose(3);
    }
    private record Body(@Nullable Direction up) {
        static final Body UPRIGHT = new Body(Direction.UP), HEAD = new Body(null);
        boolean blocked(Level level, LocalPlayer player, Vec3 spot) {
            if (up == Direction.UP) return SableCrew.blocked(level, player, spot);
            return up == null ? SableCrew.headBlocked(level, player, eye(player, spot)) : SableCrew.blocked(level, player, feet(player, spot), up);
        }
        Vec3 feet(LocalPlayer player, Vec3 spot) { return standing(player, eye(player, spot), up == null ? Direction.UP : up); }
    }
    private static Vec3 eye(LocalPlayer player, Vec3 spot) { return spot.add(0, player.getEyeHeight(), 0); }
    private static Vec3 standing(LocalPlayer player, Vec3 eyeAt, Direction face) {
        return eyeAt.subtract(SableGravity.normal(face).scale(player.getEyeHeight()));
    }
    @Nullable private static Body body(Level level, LocalPlayer player, Pose3dc pose, Vec3 spot) {
        if (!Body.UPRIGHT.blocked(level, player, spot)) return Body.UPRIGHT;
        Vec3 head = pose.transformNormalInverse(SuitFlight.above());
        Direction toward = Direction.getNearest(head.x, head.y, head.z);
        if (toward != Direction.UP) {
            Body lying = new Body(toward);
            if (!lying.blocked(level, player, spot)) return lying;
        }
        return Body.HEAD.blocked(level, player, spot) ? null : Body.HEAD;
    }
    @Nullable private static Vec3 headOut(Level level, LocalPlayer player, Vec3 spot) {
        for (int step = 1; step <= 16; step++) for (Direction way : Direction.values()) {
            Vec3 to = spot.add(SableGravity.normal(way).scale(step / 16.0));
            if (!Body.HEAD.blocked(level, player, to)) return to;
        }
        return null;
    }

    @Nullable public static Vec3[] move(LocalPlayer player, Vec3 position, Vec3 drift, Vec3 pull) {
        sinceTaken = Math.min(sinceTaken + 1, 1000);
        Level level = player.level();
        if (!(SubLevelContainer.getContainer(level) instanceof ClientSubLevelContainer crafts)) { kept = null; return null; }
        ClientSubLevel craft = nearest(player, crafts, position, REACH);
        if (craft == null) { kept = null; return null; }
        var pose = craft.logicalPose();
        Vec3 middle = middle(craft);
        double eyeWas = player.getEyeHeight();
        floatsUpright(player);
        boolean same = kept != null && kept.craft.equals(craft.getUniqueId()) && kept.place.equals(position);
        Vec3 off, past;
        if (same) keptOn++; else takenUp++;
        if (same) {
            off = kept.off.add(0, kept.eye - player.getEyeHeight(), 0);
            past = kept.past.add(drift.subtract(kept.motion)).subtract(pull);
        } else {
            Vec3 at = along(craft, position.add(0, eyeWas - player.getEyeHeight(), 0));
            off = at.subtract(middle);
            past = drift.subtract(speedAt(level, crafts, craft, pose.transformPositionInverse(at)));
        }
        Vec3 spot = CabinEyes.feet(player, pose, middle.add(off));
        Vec3 own = pose.transformNormalInverse(past);
        double speed = own.length();
        boolean stoppedDownward = false;
        Body body = speed >= FASTEST ? null : body(level, player, pose, spot);
        if (speed < FASTEST && body == null) {
            Vec3 out = headOut(level, player, spot);
            if (out != null) {
                spot = out;
                body = Body.HEAD;
            }
        }
        stoppedAs = body == null ? "nothing" : body.up == null ? "head" : body.up.getName();
        if (body == null) {
            spot = spot.add(own);
        } else {
            int steps = Math.max(1, (int) Math.ceil(speed / 0.3));
            double x = own.x / steps, y = own.y / steps, z = own.z / steps;
            for (int step = 0; step < steps; step++) {
                if (x != 0) { Vec3 to = spot.add(x, 0, 0); if (body.blocked(level, player, to)) x = 0; else spot = to; }
                if (y != 0) { Vec3 to = spot.add(0, y, 0); if (body.blocked(level, player, to)) { stoppedDownward |= y < 0; y = 0; } else spot = to; }
                if (z != 0) { Vec3 to = spot.add(0, 0, z); if (body.blocked(level, player, to)) z = 0; else spot = to; }
            }
            own = new Vec3(x * steps, y * steps, z * steps);
            if (body == Body.UPRIGHT && sinceTaken > 20 && own.length() < LANDING && (stoppedDownward || own.y <= 0.02) && SableCrew.blocked(level, player, spot.subtract(0, 0.2, 0))) {
                for (int nudge = 0; nudge < 24; nudge++) {
                    Vec3 lower = spot.subtract(0, 1.0 / 64, 0);
                    if (SableCrew.blocked(level, player, lower)) break;
                    spot = lower;
                }
                SableCrew.take(craft.getUniqueId(), spot);
                sinceTaken = 0;
                kept = null;
                return new Vec3[] {CabinEyes.place(player, pose, spot), speedAt(level, crafts, craft, spot)};
            }
            if (sinceTaken > 20 && own.length() < LANDING && Suit.magnetic(player)) {
                double eye = player.getEyeHeight();
                Vec3 eyeAt = spot.add(0, eye, 0);
                Vec3 feetWay = pose.transformNormalInverse(SuitFlight.above().scale(-1));
                var face = SableCrew.magneticFace(level, player, eyeAt, feetWay);
                Vec3 feet = face == null ? null : SableCrew.feetOn(level, player, eyeAt, face);
                if (feet != null) {
                    SableCrew.take(craft.getUniqueId(), feet, face);
                    sinceTaken = 0;
                    kept = null;
                    magneticTakes++;
                    return new Vec3[] {SableCrew.placeFor(player, pose, feet, face), speedAt(level, crafts, craft, feet)};
                }
            }
        }
        if (speed < FASTEST) {
            Direction face = body == null ? Direction.UP : body.up();
            Vec3 feet = spot;
            Direction pulls;
            if (face != null) {
                if (face != Direction.UP) feet = body.feet(player, spot);
                pulls = SableGravity.pullAt(level, craft, SableGravity.middle(player, feet, face));
            } else {
                pulls = face = SableGravity.pullAt(level, craft, eye(player, spot));
                if (face != null) {
                    feet = standing(player, eye(player, spot), face);
                    for (int step = 0; step < 32 && SableCrew.blocked(level, player, feet, face); step++) feet = feet.add(SableGravity.normal(face).scale(1.0 / 16));
                    if (SableCrew.blocked(level, player, feet, face)) pulls = null;
                }
            }
            if (pulls != null) {
                SableCrew.take(craft.getUniqueId(), feet, face);
                SableGravity.start(craft.getUniqueId(), own);
                sinceTaken = 0;
                kept = null;
                pulledTakes++;
                return new Vec3[] {SableCrew.placeFor(player, pose, feet, face), speedAt(level, crafts, craft, feet).add(pose.transformNormal(own))};
            }
        }
        Vec3 place = CabinEyes.place(player, pose, spot);
        spotNow = spot;
        past = pose.transformNormal(own);
        Vec3 motion = speedAt(level, crafts, craft, spot).add(past);
        kept = new Kept(craft.getUniqueId(), place.subtract(middle), past, place, motion, player.getEyeHeight());
        keptTick = player.tickCount;
        return new Vec3[] {place, motion};
    }

    private SableEva() {}
}
