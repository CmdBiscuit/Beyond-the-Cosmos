package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.SpaceFrameCamera;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.space.sable.SableGravity;
import com.beyondthecosmos.client.suit.SuitFlight;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.sable.CabinEyes;
import com.beyondthecosmos.space.sable.CraftTracking;
import com.beyondthecosmos.suit.SuitContent;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import org.joml.Vector3f;

/** Walking a ship while looking exactly straight down or up. */
final class LookDownSmoke {
    private enum Place { UPRIGHT, ASKEW, LOW }
    private record Case(Place place, Direction up, boolean suit, boolean pull) {
        @Override public String toString() {
            return "the ship " + (place == Place.LOW ? "low over Earth" : place.name().toLowerCase(Locale.ROOT)) + ", " + (suit ? "in the suit" : "without the suit")
                    + (pull ? ", pulled onto the side whose up is " : ", held on the side whose up is ") + up.getName() + ": ";
        }
        boolean mouse() { return place != Place.ASKEW || suit || pull; }
    }
    private static final List<Case> ALL = List.of(
            new Case(Place.UPRIGHT, Direction.UP, false, false), new Case(Place.UPRIGHT, Direction.UP, true, false),
            new Case(Place.UPRIGHT, Direction.NORTH, true, false), new Case(Place.UPRIGHT, Direction.DOWN, true, false),
            new Case(Place.UPRIGHT, Direction.EAST, false, true),
            new Case(Place.ASKEW, Direction.UP, false, false), new Case(Place.ASKEW, Direction.EAST, true, false),
            new Case(Place.ASKEW, Direction.SOUTH, false, true),
            new Case(Place.LOW, Direction.UP, false, false), new Case(Place.LOW, Direction.UP, true, false), new Case(Place.LOW, Direction.UP, false, true));
    private static final String ONLY = System.getProperty("beyondthecosmos.smoke.lookdown", "");
    private static final List<Case> CASES = ONLY.isEmpty() ? ALL : Arrays.stream(ONLY.split(",")).map(which -> ALL.get(Integer.parseInt(which.trim()))).toList();
    private static final String[] LOOKS = {"straight down", "straight up", "ten degrees off straight up"}, KEYS = {"W", "S", "A", "D"};
    private static final int AIM = 14;
    private static int step, ticks, arrivedAt, at, marked, look, walks;
    private static Vec3 from, want;
    private static volatile boolean low;
    private static final List<String> FAILURES = new ArrayList<>();

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        var player = game.player;
        if (WallsSmoke.serverFailure != null) { FAILURES.add(WallsSmoke.serverFailure); WallsSmoke.serverFailure = null; go(9); }
        Case now = CASES.get(Math.min(at, CASES.size() - 1));
        switch (step) {
            case 0 -> {
                if (ticks == 1) {
                    NeoForge.EVENT_BUS.addListener(LookDownSmoke::keep);
                    CosmosClientSmoke.server(LookDownSmoke::goOut);
                }
                if (arrivedAt == 0 && ticks > 10 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) arrivedAt = ticks;
                CosmosClientSmoke.require(ticks < 900, "The player never got out to space");
                if (arrivedAt == 0) return false;
                if (ticks == arrivedAt + 40) CosmosClientSmoke.server(WallsSmoke::build);
                if (ticks == arrivedAt + 50) CosmosClientSmoke.server(WallsSmoke::find);
                if (ticks > arrivedAt + 60 && WallsSmoke.craftHere(game) != null) begin(Place.UPRIGHT);
                CosmosClientSmoke.require(ticks < arrivedAt + 300, "The cabin never became a craft");
            }
            case 1 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> { dress(p, now.suit); WallsSmoke.switchTo(p, now.up); });
                if (ticks == 4) SableGravity.forget();
                var on = WallsSmoke.craftHere(game);
                if (on == null) { fail(now + "the craft gone"); go(9); return false; }
                player.getAbilities().flying = ticks < 20;
                if (ticks < 20) {
                    player.setPos(CabinEyes.place(player, on.logicalPose(), floor().add(0, 2.6, 0)));
                    player.setDeltaMovement(Vec3.ZERO);
                    return false;
                }
                if (marked == 0 && SableGravity.grounded() && SableCrew.heldFace() == now.up) marked = ticks;
                if (marked > 0 && ticks == marked + 20) go(now.pull ? 3 : 2);
                if (marked == 0 && ticks > 160) { fail(now + "its generator never stood them on it: on face " + SableCrew.heldFace() + ", " + SableCrew.why); next(); }
            }
            case 2 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> WallsSmoke.switchTo(p, null));
                if (ticks == 4) SableGravity.forget();
                if (ticks == 30) {
                    if (SableGravity.pulled() || SableCrew.heldFace() != now.up) { fail(now + "must be held there: pulled " + SableGravity.pulled() + ", on face " + SableCrew.heldFace() + ", " + SableCrew.why); next(); }
                    else go(3);
                }
            }
            case 3 -> {
                if (ticks <= AIM) { aim(game, now); return false; }
                int key = (ticks - AIM - 1) / 16, tick = (ticks - AIM - 1) % 16;
                if (key < KEYS.length) {
                    if (tick == 0) {
                        if (key == 0) aimed(game, now);
                        from = SableCrew.heldSpot();
                        want = way(game, now.up, key);
                    }
                    keys(game)[key].setDown(tick < 8);
                    if (tick == 15) {
                        Vec3 to = SableCrew.heldSpot(), went = from == null || to == null ? Vec3.ZERO : to.subtract(from);
                        double off = went.length() < 0.01 || want == null ? 180 : degrees(went, want);
                        String said = now + String.format(Locale.ROOT, "looking %s, %s: went %s, the picture's way %s, %.2f degrees off, %s", LOOKS[look], KEYS[key], WallsSmoke.fmt(went), want == null ? "none" : WallsSmoke.fmt(want), off, SableCrew.why);
                        say(said);
                        walks++;
                        if (went.length() < 0.7 || off > 1.5) fail(said);
                    }
                } else if (++look < (now.mouse() ? LOOKS.length : 2)) go(3);
                else next();
            }
            case 7 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> { WallsSmoke.switchTo(p, null); WallsSmoke.spin(p, 36); });
                if (ticks == 51) CosmosClientSmoke.server(p -> WallsSmoke.spin(p, 0));
                if (ticks == 70) go(1);
            }
            case 8 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> { dress(p, false); bringLow(p); });
                if (ticks == 5) low = true;
                if (ticks == 10) CosmosClientSmoke.server(LookDownSmoke::board);
                if (ticks % 40 == 5) CosmosClientSmoke.server(LookDownSmoke::whereIsIt);
                if (ticks % 40 == 5) {
                    var on = WallsSmoke.craftHere(game);
                    var frozen = ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel();
                    say(String.format(Locale.ROOT, "brought low, tick %d, their game: the player at %s, the craft %s, %s, Sable's hold %s, the suit's turn %s, the ground's frame %s", ticks, WallsSmoke.fmt(player.position()),
                            on == null ? "not there" : "at " + String.format(Locale.ROOT, "%.1f %.1f %.1f", on.logicalPose().position().x(), on.logicalPose().position().y(), on.logicalPose().position().z()),
                            SableCrew.why, frozen != null, SuitFlight.mode(), SpaceFrameCamera.active()));
                }
                if (ticks >= 90 && (WallsSmoke.craftHere(game) != null || ticks >= 300)) {
                    if (!SpaceFrameCamera.active()) fail("low over Earth the view must keep the ground's frame");
                    go(1);
                }
            }
            case 9 -> {
                for (var key : keys(game)) key.setDown(false);
                if (ticks == 1) { low = false; CosmosClientSmoke.server(WallsSmoke::cleanUp); }
                if (ticks > 10) {
                    CosmosClientSmoke.require(FAILURES.isEmpty(), FAILURES.size() + " wrong walking with the look straight down or up: " + String.join("; ", FAILURES));
                    CosmosClientSmoke.require(walks > 0, "Nobody walked");
                    System.out.println("COSMOS_SMOKE: lookdown: " + walks + " walks, each the way the picture says");
                    return true;
                }
            }
        }
        return false;
    }
    private static void go(int to) { step = to; ticks = 0; marked = 0; }
    private static void begin(Place was) {
        look = 0;
        Place place = CASES.get(at).place;
        go(place == was ? 1 : place == Place.ASKEW ? 7 : 8);
    }
    private static void next() {
        for (var key : keys(Minecraft.getInstance())) key.setDown(false);
        Place was = CASES.get(at).place;
        if (++at >= CASES.size()) go(9);
        else begin(was);
    }

    private static void aim(Minecraft game, Case now) {
        var player = game.player;
        if (!now.mouse()) {
            Vec3 to = WallsSmoke.craftHere(game).logicalPose().transformNormal(WallsSmoke.normal(now.up)).scale(look == 0 ? -1 : 1);
            player.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            player.setXRot((float) -Math.toDegrees(Math.asin(Math.clamp(to.y, -1, 1))));
            return;
        }
        if (look == 0 && ticks == 1) mouse(game, 25, 0);
        else if (look == 2) { if (ticks == 2) mouse(game, 0, 10); }
        else if (ticks <= 10) mouse(game, 0, look == 0 ? 120 : -120);
    }
    private static void mouse(Minecraft game, double right, double downward) {
        if (!SuitFlight.turn(game.player, right, downward)) game.player.turn(right / 0.15, downward / 0.15);
    }
    private static void aimed(Minecraft game, Case now) {
        Vec3 way = drawn(game, game.gameRenderer.getMainCamera().getLookVector());
        double off = way == null ? 180 : degrees(way, WallsSmoke.normal(now.up).scale(look == 0 ? -1 : 1));
        say(now + String.format(Locale.ROOT, "looking %s: %.3f degrees off, the suit's turn %s, the ground's frame %s", LOOKS[look], off, SuitFlight.mode(), SpaceFrameCamera.active()));
        if (look < 2 ? off > 1 : Math.abs(off - 10) > 1) fail(now + "the look must be " + LOOKS[look] + ": " + off + " degrees off");
        if (now.place == Place.LOW && !SpaceFrameCamera.active()) fail(now + "low over Earth the view must keep the ground's frame");
    }
    @Nullable private static Vec3 way(Minecraft game, Direction up, int key) {
        var camera = game.gameRenderer.getMainCamera();
        Vec3 way = key < 2 ? ahead(drawn(game, camera.getLookVector()), drawn(game, camera.getUpVector()), WallsSmoke.normal(up)) : flat(drawn(game, camera.getLeftVector()), WallsSmoke.normal(up));
        return way == null ? null : way.normalize().scale(key == 1 || key == 3 ? -1 : 1);
    }
    @Nullable static Vec3 ahead(@Nullable Vec3 look, @Nullable Vec3 top, Vec3 out) {
        if (look == null || top == null) return null;
        Vec3 along = flat(look, out);
        return along.lengthSqr() > 0.01 ? along.normalize() : flat(top, out).normalize().scale(look.dot(out) > 0 ? -1 : 1);
    }
    @Nullable private static Vec3 flat(@Nullable Vec3 v, Vec3 out) { return v == null ? null : v.subtract(out.scale(v.dot(out))); }
    @Nullable private static Vec3 drawn(Minecraft game, Vector3f way) { return WallsSmoke.inCraft(game, new Vector3d(way)); }
    private static KeyMapping[] keys(Minecraft game) { return new KeyMapping[] {game.options.keyUp, game.options.keyDown, game.options.keyLeft, game.options.keyRight}; }
    private static double degrees(Vec3 a, Vec3 b) { return Math.toDegrees(Math.acos(Math.clamp(a.normalize().dot(b.normalize()), -1, 1))); }
    private static void say(String what) { System.out.println("COSMOS_SMOKE: lookdown: " + what); }
    private static void fail(String what) { FAILURES.add(what); say("WRONG: " + what); }
    private static Vec3 floor() { return Vec3.atCenterOf(WallsSmoke.GENERATORS.get(Direction.UP)).add(0, 0.5, 0); }

    private static void goOut(ServerPlayer player) {
        for (var level : player.server.getAllLevels()) {
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts != null) for (var left : List.copyOf(crafts.getAllSubLevels()))
                crafts.removeSubLevel(left, SubLevelRemovalReason.REMOVED);
        }
        double out = Math.max(60_000, 1.7 * (CelestialBodies.EARTH.halfSize() + Atmosphere.top(Atmosphere.EARTH)));
        player.teleportTo(player.server.getLevel(CelestialBodies.SPACE), 7000.5, 1000.01, -out - 0.5, Set.of(), 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }
    private static void dress(ServerPlayer player, boolean suit) {
        player.setItemSlot(EquipmentSlot.HEAD, suit ? new ItemStack(SuitContent.HELMET.get()) : ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.CHEST, suit ? new ItemStack(SuitContent.TORSO.get()) : ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.LEGS, suit ? new ItemStack(SuitContent.LEGS.get()) : ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.FEET, suit ? new ItemStack(SuitContent.MAGNETIC_BOOTS.get()) : ItemStack.EMPTY);
    }
    private static void bringLow(ServerPlayer player) {
        var level = player.serverLevel();
        var sub = WallsSmoke.craft(player.server);
        if (sub == null) { WallsSmoke.serverFailure = "The craft must be there to bring over Earth"; return; }
        WallsSmoke.switchTo(player, null);
        var spawn = player.server.overworld().getSharedSpawnPos();
        CraftTracking.leaving(player, level, true);
        ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        var moved = HomecomingSmoke.put(sub, new Vec3(spawn.getX(), 0, spawn.getZ()), new Vec3(0, 120, 0), level.getGameTime());
        Vec3 floor = floor();
        Vector3d there = moved.transformPosition(new Vector3d(floor.x + 1.5, floor.y + 0.05, floor.z));
        player.connection.teleport(there.x, there.y, there.z, 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
        CraftTracking.send(player, sub);
    }
    private static void whereIsIt(ServerPlayer player) {
        for (var level : player.server.getAllLevels()) {
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts == null || !(crafts.getSubLevel(WallsSmoke.craft) instanceof ServerSubLevel sub)) continue;
            var p = sub.logicalPose().position();
            Vec3 place = new Vec3(p.x(), p.y(), p.z());
            double time = level.getGameTime();
            say(String.format(Locale.ROOT, "brought low: the craft in %s%s, the player %s, %.1f from it", level.dimension().location().getPath(), level.dimension().equals(CelestialBodies.SPACE)
                    ? String.format(Locale.ROOT, ", %.1f over Earth's edge", CelestialBodies.EARTH.distanceToSurface(SpaceFrame.toTrue(place, time), time) - CelestialBodies.EARTH.entryClearance()) : "",
                    player.level() == level ? "too" : "in " + player.level().dimension().location().getPath(), player.position().distanceTo(place)));
            return;
        }
        say("brought low: the craft in no world, the player in " + player.level().dimension().location().getPath());
    }
    private static void board(ServerPlayer player) {
        var sub = WallsSmoke.craft(player.server);
        if (sub == null) { WallsSmoke.serverFailure = "The craft must be over Earth"; return; }
        CraftTracking.leaving(player, player.serverLevel(), true);
        CraftTracking.send(player, sub);
        Vec3 floor = floor();
        Vector3d spot = new Vector3d(floor.x + 1.5, floor.y, floor.z);
        ((PlayerFreezeExtension) player).sable$freezeTo(sub.getUniqueId(), spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(sub.getUniqueId(), spot)));
    }
    private static void keep(ServerTickEvent.Pre event) {
        if (low && WallsSmoke.craft(event.getServer()) instanceof ServerSubLevel sub) HomecomingSmoke.push(sub.getLevel(), sub.getUniqueId(), 0, 0);
    }

    private LookDownSmoke() {}
}
