package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.space.sable.SableGravity;
import com.beyondthecosmos.client.suit.SuitFlight;
import com.beyondthecosmos.gravity.GravityContent;
import com.beyondthecosmos.gravity.GravityFalls;
import com.beyondthecosmos.gravity.GravityGeneratorBlock;
import com.beyondthecosmos.gravity.GravityGeneratorBlockEntity;
import com.beyondthecosmos.power.BatteryBlockEntity;
import com.beyondthecosmos.power.PowerContent;
import com.beyondthecosmos.power.Sunlight;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.sable.CraftGravity;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniondc;
import org.joml.Vector3d;

/** Ship gravity in the player's game. */
final class GravitySmoke {
    private static final String MODE = System.getProperty("beyondthecosmos.smoke.only", "");
    private static final double[] SPEEDS = {500, 5000};
    private static final int SPEED_WATCH = 60;
    private static final double FALL = 7;
    private static int step, ticks, arrivedAt, seatedFor, outAt, fallsBefore, onWallAt;
    private static boolean judged;
    private static volatile UUID craft;
    private static volatile BlockPos floorGen, wallGen, seat;
    private static final List<String> FAILURES = new ArrayList<>();
    private static volatile String serverFailure;
    private static Vec3 from;
    private static double highest, worstOff;
    private static int notGrounded, notHeld, falls, landingsBefore, jumpsBefore, footstepsBefore, phase;
    private static String worst = "";

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (serverFailure != null) {
            FAILURES.add(serverFailure);
            serverFailure = null;
            step = 9;
            ticks = 0;
        }
        var player = game.player;
        switch (step) {
            case 0 -> {
                if (ticks == 1) CosmosClientSmoke.server(GravitySmoke::goOut);
                if (arrivedAt == 0 && ticks > 1 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) arrivedAt = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got out to space");
                if (arrivedAt == 0) return false;
                if (ticks == arrivedAt + 40) CosmosClientSmoke.server(GravitySmoke::build);
                if (ticks == arrivedAt + 50) CosmosClientSmoke.server(GravitySmoke::sit);
                seatedFor = seated(game) ? seatedFor + 1 : 0;
                if (seatedFor > 20) {
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    next();
                }
                CosmosClientSmoke.require(ticks < arrivedAt + 400, "The cabin never became a craft with the player sat in it: craft " + craft + ", seated " + player.isPassenger());
            }
            case 1 -> {
                game.options.keyShift.setDown(ticks >= 10 && ticks < 13);
                if (outAt == 0 && ticks >= 10 && !player.isPassenger()) outAt = ticks;
                if (outAt == 0) {
                    if (ticks > 80) fail("the player never got out of the seat");
                    return false;
                }
                int since = ticks - outAt;
                watch(game, since, "out of the seat");
                if (since == 30) {
                    Vec3 spot = SableCrew.heldSpot();
                    double above = spot == null ? Double.NaN : spot.y - floorTop();
                    String figures = String.format(Locale.ROOT, "out of the seat, 30 ticks on: held %s (%s), pulled %s, standing %s, on face %s, their feet %.3f above the floor "
                            + "(the seat's top 0.5), %d ticks not standing", SableCrew.heldCraft() != null, SableCrew.why, SableGravity.pulled(), SableGravity.grounded(),
                            SableCrew.heldFace(), above, notGrounded);
                    System.out.println("COSMOS_SMOKE: gravity: " + figures);
                    if (!SableGravity.pulled() || !SableGravity.grounded() || SableCrew.heldFace() != Direction.UP || !(above >= -0.01 && above <= 0.51)) FAILURES.add(figures);
                    CosmosClientSmoke.capture("gravity-1-out-of-the-seat.png");
                    next();
                }
            }
            case 2 -> {
                if (ticks == 1) {
                    CosmosClientSmoke.require(SuitFlight.mode() == SuitFlight.Mode.DECK, "In the pull the view must stand upright to the floor (the deck's mode): " + SuitFlight.mode());
                    SuitFlight.turn(player, -90 - SuitFlight.deckYaw(), -SuitFlight.deckPitch());
                }
                if (ticks == 5) {
                    from = SableCrew.heldSpot();
                    footstepsBefore = SableGravity.footsteps;
                    clear();
                }
                game.options.keyUp.setDown(ticks >= 5 && ticks < 30);
                if (ticks >= 5) watch(game, ticks - 5, "walking");
                if (ticks == 22) CosmosClientSmoke.capture("gravity-2-walking.png");
                if (ticks == 40) {
                    Vec3 to = SableCrew.heldSpot();
                    double walked = from == null || to == null ? 0 : Math.hypot(to.x - from.x, to.z - from.z);
                    String figures = String.format(Locale.ROOT, "walking 25 ticks facing along the cabin (deck heading %.1f): %.2f blocks along the floor (%.2f east), standing at the end %s, "
                            + "their feet %.3f above the floor, %d footsteps, %d ticks not held", SuitFlight.deckYaw(), walked, to == null || from == null ? 0 : to.x - from.x,
                            SableGravity.grounded(), to == null ? Double.NaN : to.y - floorTop(), SableGravity.footsteps - footstepsBefore, notHeld);
                    System.out.println("COSMOS_SMOKE: gravity: " + figures);
                    if (walked < 3 || to.x - from.x < 2.5 || !SableGravity.grounded() || Math.abs(to.y - floorTop()) > 0.01 || SableGravity.footsteps == footstepsBefore || notHeld > 0)
                        FAILURES.add(figures);
                    next();
                }
            }
            case 3 -> {
                if (ticks == 1) {
                    clear();
                    jumpsBefore = SableGravity.jumps;
                    landingsBefore = SableGravity.landings;
                }
                game.options.keyJump.setDown(ticks >= 2 && ticks < 4);
                if (ticks >= 2) watch(game, ticks - 2, "jumping");
                if (ticks == 40) {
                    String figures = String.format(Locale.ROOT, "a jump: %.3f blocks high at most (Minecraft's 1.252), %d jumps, %d landings, standing again %s, on face %s",
                            highest, SableGravity.jumps - jumpsBefore, SableGravity.landings - landingsBefore, SableGravity.grounded(), SableCrew.heldFace());
                    System.out.println("COSMOS_SMOKE: gravity: " + figures);
                    if (highest < 1.1 || highest > 1.35 || SableGravity.jumps - jumpsBefore != 1 || SableGravity.landings == landingsBefore || !SableGravity.grounded()) FAILURES.add(figures);
                    next();
                }
            }
            case 4 -> {
                if (ticks == 1) {
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                }
                if (ticks == 3) {
                    var on = craftHere(game);
                    if (on == null) { fail("the craft was gone before the fall"); return false; }
                    Vec3 spot = new Vec3(floorGen.getX() + 0.5, floorTop() + FALL, floorGen.getZ() + 0.5);
                    player.setPos(on.logicalPose().transformPosition(spot));
                    player.setDeltaMovement(Vec3.ZERO);
                }
                if (ticks == 6) {
                    fallsBefore = GravityFalls.falls;
                    landingsBefore = SableGravity.landings;
                    judged = false;
                    CosmosClientSmoke.server(player1 -> {
                        player1.setGameMode(GameType.SURVIVAL);
                        player1.setHealth(player1.getMaxHealth());
                        player1.getFoodData().setFoodLevel(20);
                    });
                }
                if (ticks > 6) watch(game, ticks - 6, "falling");
                if (ticks > 6 && !judged && SableGravity.landings > landingsBefore && GravityFalls.falls > fallsBefore) {
                    double fell = SableGravity.lastFall, counted = counted(FALL);
                    float hurt = GravityFalls.lastHurt;
                    double expected = Math.max(0, Mth.ceil((float) fell - 3.0f));
                    String figures = String.format(Locale.ROOT, "a fall in survival: %.3f blocks counted (put %.1f over the floor, of which Minecraft counts %.3f), the server hurt "
                            + "them %.1f (Minecraft's %.0f for that fall), their health %.1f, standing %s", fell, FALL, counted, hurt, expected, player.getHealth(), SableGravity.grounded());
                    System.out.println("COSMOS_SMOKE: gravity: " + figures);
                    if (Math.abs(fell - counted) > 0.02 || Math.abs(hurt - expected) > 0.01 || expected < 3) FAILURES.add(figures);
                    CosmosClientSmoke.capture("gravity-3-after-the-fall.png");
                    CosmosClientSmoke.server(player1 -> {
                        player1.setGameMode(GameType.CREATIVE);
                        player1.setHealth(player1.getMaxHealth());
                    });
                    judged = true;
                }
                if (judged && player.getAbilities().mayfly && !player.getAbilities().flying && ticks > 20) {
                    next();
                    return false;
                }
                if (ticks > 200) fail("the player never landed after the fall: held " + (SableCrew.heldCraft() != null) + " (" + SableCrew.why + "), pulled "
                        + SableGravity.pulled() + ", landings " + (SableGravity.landings - landingsBefore) + ", falls on the server " + (GravityFalls.falls - fallsBefore)
                        + ", judged " + judged);
            }
            case 5 -> {
                if (ticks == 1) {
                    clear();
                    onWallAt = 0;
                    CosmosClientSmoke.server(player1 -> switchTo(player1, false, true));
                }
                if (ticks == 3) SableGravity.forget();
                if (ticks >= 3) watch(game, ticks - 3, "to the wall");
                boolean onWall = SableCrew.heldFace() == Direction.WEST && SableGravity.grounded();
                int marked = onWallAt;
                if (onWall && marked == 0) onWallAt = marked = ticks;
                if (marked > 0 && ticks == marked + 5) SuitFlight.turn(player, 90 - SuitFlight.deckYaw(), 10 - SuitFlight.deckPitch());
                if (marked > 0 && ticks == marked + 30) {
                    Vec3 spot = SableCrew.heldSpot();
                    Vec3 bodyUp = up(SuitFlight.body());
                    var on = craftHere(game);
                    Vec3 wallUp = on == null ? Vec3.ZERO : vec(on.logicalPose().transformNormal(new Vector3d(-1, 0, 0)));
                    String figures = String.format(Locale.ROOT, "the wall's generator on: standing on the east wall %s (face %s, %s), their feet %.3f from its face, the body's up "
                            + "against the wall's %.3f (dot), view mode %s", onWall, SableCrew.heldFace(), SableCrew.why, spot == null ? Double.NaN : wallGen.getX() - spot.x,
                            bodyUp.dot(wallUp), SuitFlight.mode());
                    System.out.println("COSMOS_SMOKE: gravity: " + figures);
                    if (!onWall || spot == null || Math.abs(wallGen.getX() - spot.x) > 0.01 || bodyUp.dot(wallUp) < 0.98 || SuitFlight.mode() != SuitFlight.Mode.DECK) FAILURES.add(figures);
                    CosmosClientSmoke.capture("gravity-3-on-the-wall.png");
                }
                if (marked > 0 && ticks == marked + 40) {
                    CosmosClientSmoke.server(player1 -> switchTo(player1, true, false));
                }
                if (marked > 0 && ticks == marked + 42) SableGravity.forget();
                if (marked > 0 && ticks > marked + 42 && SableCrew.heldFace() == Direction.UP && SableGravity.grounded()) {
                    System.out.println("COSMOS_SMOKE: gravity: the floor's generator on again: back on the floor " + (ticks - marked - 40) + " ticks after");
                    next();
                    return false;
                }
                if (ticks > 300) fail("the player never stood on the wall and back on the floor: face " + SableCrew.heldFace() + ", standing " + SableGravity.grounded()
                        + " (" + SableCrew.why + "), on the wall from tick " + marked);
            }
            case 6 -> {
                if (ticks == 1) {
                    clear();
                    CosmosClientSmoke.server(player1 -> spin(player1, 36));
                    SuitFlight.turn(player, -90 - SuitFlight.deckYaw(), 15 - SuitFlight.deckPitch());
                }
                if (ticks == 51) CosmosClientSmoke.server(player1 -> spin(player1, 0));
                if (ticks >= 2) watch(game, ticks - 2, "turning");
                if (ticks == 70) {
                    var on = craftHere(game);
                    Vec3 craftUp = on == null ? Vec3.ZERO : vec(on.logicalPose().transformNormal(new Vector3d(0, 1, 0)));
                    Vec3 bodyUp = up(SuitFlight.body());
                    String figures = String.format(Locale.ROOT, "the craft turned: its floor's up %s in the world (%.0f degrees from it), the body's up against it %.3f (dot), "
                            + "%d ticks not standing, %d not held, at most %.3f off the floor (%s)", fmt(craftUp), Math.toDegrees(Math.acos(Math.clamp(craftUp.y, -1, 1))),
                            bodyUp.dot(craftUp), notGrounded, notHeld, worstOff, worst);
                    System.out.println("COSMOS_SMOKE: gravity: " + figures);
                    if (craftUp.y > 0.866 || bodyUp.dot(craftUp) < 0.98 || notGrounded > 0 || notHeld > 0 || worstOff > 0.01) FAILURES.add(figures);
                    CosmosClientSmoke.capture("gravity-4-turned.png");
                    phase = 0;
                    next();
                }
            }
            case 7 -> {
                double speed = SPEEDS[phase];
                if (ticks == 1) {
                    clear();
                    CosmosClientSmoke.server(player1 -> send(player1, speed));
                }
                if (ticks >= 10) watch(game, ticks - 10, "at " + (int) speed);
                if (ticks == 10 + SPEED_WATCH / 2) CosmosClientSmoke.capture(String.format(Locale.ROOT, "gravity-5-%04d.png", (int) speed));
                if (ticks == 10 + SPEED_WATCH) {
                    var on = craftHere(game);
                    double off = on == null ? Double.NaN : vec(on.logicalPose().transformPositionInverse(new Vector3d(player.getX(), player.getY(), player.getZ())))
                            .distanceTo(SableCrew.heldSpot() == null ? Vec3.ZERO : SableCrew.heldSpot());
                    String figures = String.format(Locale.ROOT, "at %.0f b/s, turned: %d ticks not standing, %d not held, at most %.3f off the floor, standing at the end %s (%s); "
                            + "their place %.2f from where the hold has them (under the eye on a turned craft); worst: %s", speed, notGrounded, notHeld, worstOff,
                            SableGravity.grounded(), SableCrew.why, off, worst);
                    System.out.println("COSMOS_SMOKE: gravity: " + figures);
                    if (notGrounded > 0 || notHeld > 0 || worstOff > 0.01 || !SableGravity.grounded() || !(off < 2.5)) FAILURES.add(figures);
                    phase++;
                    ticks = 0;
                    if (phase == SPEEDS.length) next();
                }
            }
            case 8 -> {
                if (ticks == 1) CosmosClientSmoke.server(player1 -> {
                    send(player1, 0);
                    switchTo(player1, false, false);
                });
                if (ticks == 3) SableGravity.forget();
                if (ticks == 30) {
                    String figures = String.format(Locale.ROOT, "both generators off: pulled %s, held %s (%s) on face %s, aboard %s", SableGravity.pulled(),
                            SableCrew.heldCraft() != null, SableCrew.why, SableCrew.heldFace(), SableCrew.aboard(player));
                    System.out.println("COSMOS_SMOKE: gravity: " + figures);
                    if (SableGravity.pulled() || SableCrew.heldCraft() == null || !"held".equals(SableCrew.why) || SableCrew.heldFace() != Direction.UP) FAILURES.add(figures);
                    next();
                }
            }
            case 9 -> {
                game.options.keyUp.setDown(false);
                game.options.keyJump.setDown(false);
                game.options.keyShift.setDown(false);
                if (ticks == 1) CosmosClientSmoke.server(GravitySmoke::removeCraft);
                if (ticks > 10) {
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "Ship gravity (" + MODE + "): " + String.join("; ", FAILURES));
                    return true;
                }
            }
        }
        return false;
    }

    private static void next() {
        step++;
        ticks = 0;
    }
    private static void fail(String why) {
        FAILURES.add(why);
        step = 9;
        ticks = 0;
    }
    private static void clear() {
        highest = 0;
        worstOff = 0;
        notGrounded = 0;
        notHeld = 0;
        worst = "";
    }
    private static double floorTop() { return floorGen.getY() + 1; }
    private static double counted(double height) {
        double left = height, speed = 0, counted = 0;
        while (left + speed > 0) {
            left += speed;
            counted -= speed;
            speed = (speed - 0.08) * 0.98;
        }
        return counted;
    }

    private static void watch(Minecraft game, int since, String doing) {
        var player = game.player;
        Vec3 spot = SableCrew.heldSpot();
        boolean held = craft != null && craft.equals(SableCrew.heldCraft());
        if (!held) notHeld++;
        if (!SableGravity.grounded()) notGrounded++;
        double above = spot == null ? Double.NaN : spot.y - floorTop();
        if (spot != null && SableCrew.heldFace() == Direction.UP) {
            highest = Math.max(highest, above);
            double off = SableGravity.grounded() ? Math.abs(above) : 0;
            if (off > worstOff) {
                worstOff = off;
                worst = since + " ticks " + doing + ": " + fmt(spot);
            }
        }
        if (since <= 3 || since % 10 == 0)
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gravity: %d ticks %s: held %s (%s), pulled %s, standing %s, face %s, feet %s (%.3f over the floor), "
                            + "motion %s, view %s, seated %s, flying %s", since, doing, held, SableCrew.why, SableGravity.pulled(), SableGravity.grounded(), SableCrew.heldFace(),
                    spot == null ? "none" : fmt(spot), above, fmt(SableGravity.motion()), SuitFlight.mode(), player.isPassenger(), player.getAbilities().flying));
    }

    @Nullable
    private static ClientSubLevel craftHere(Minecraft game) {
        var crafts = SubLevelContainer.getContainer(game.level);
        return crafts != null && craft != null && crafts.getSubLevel(craft) instanceof ClientSubLevel on && !on.isRemoved() ? on : null;
    }
    private static boolean seated(Minecraft game) {
        if (craft == null || !game.player.isPassenger()) return false;
        var on = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(game.player);
        return on != null && on.getUniqueId().equals(craft);
    }

    private static void goOut(ServerPlayer player) {
        for (var level : player.server.getAllLevels()) {
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts != null) for (var left : List.copyOf(crafts.getAllSubLevels()))
                crafts.removeSubLevel(left, SubLevelRemovalReason.REMOVED);
        }
        double x = 1_500_000.5 + (System.nanoTime() % 60_000L + 60_000L) % 60_000L, z = -60_000.5;
        long time = player.level().getGameTime();
        for (int tries = 0; tries < 40 && nearAWorld(x, z, time); tries++) x += 100_000;
        ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gravity: out at %.1f 101 %.1f, near a world %s", x, z, nearAWorld(x, z, time)));
        player.teleportTo(space, x, 101, z, Set.of(), -90, 10);
        player.setDeltaMovement(Vec3.ZERO);
    }
    private static boolean nearAWorld(double x, double z, long time) {
        double length = 0;
        for (double speed : SPEEDS) length += speed * (SPEED_WATCH + 20) / 20.0;
        Vec3 from = new Vec3(x, 101, z), to = new Vec3(x + length, 101, z);
        for (var body : CelestialBodies.ALL)
            if (apart(body.center(time), from, to) < 2 * body.halfSize() + 5_000) return true;
        return apart(CelestialBodies.sunPosition(time), from, to) < 30_000;
    }
    private static double apart(Vec3 point, Vec3 from, Vec3 to) {
        Vec3 line = to.subtract(from);
        double along = Math.clamp(point.subtract(from).dot(line) / line.lengthSqr(), 0, 1);
        return point.distanceTo(from.add(line.scale(along)));
    }

    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        CosmosClientSmoke.require(level.dimension().equals(CelestialBodies.SPACE), "The cabin must be built in space, but the player is in " + level.dimension().location());
        BlockPos base = BlockPos.containing(player.position()).below();
        BlockState glass = Blocks.GLASS.defaultBlockState(), iron = Blocks.IRON_BLOCK.defaultBlockState();
        for (int x = -5; x <= 5; x++) for (int y = 0; y <= 11; y++) for (int z = -3; z <= 3; z++) {
            boolean shell = x == -5 || x == 5 || y == 0 || y == 11 || z == -3 || z == 3;
            level.setBlockAndUpdate(base.offset(x, y, z), !shell ? Blocks.AIR.defaultBlockState() : y == 0 ? iron : glass);
        }
        for (int x = -3; x <= 3; x += 3) for (int z = -3; z <= 3; z += 6) level.setBlockAndUpdate(base.offset(x, 2, z), Blocks.SEA_LANTERN.defaultBlockState());
        level.setBlockAndUpdate(base, GravityContent.GRAVITY_GENERATOR.get().defaultBlockState().setValue(GravityGeneratorBlock.FACING, Direction.UP));
        level.setBlockAndUpdate(base.below(), PowerContent.BATTERY.get().defaultBlockState());
        ((BatteryBlockEntity) level.getBlockEntity(base.below())).set(400_000);
        BlockPos wall = base.offset(5, 3, 0);
        level.setBlockAndUpdate(wall, GravityContent.GRAVITY_GENERATOR.get().defaultBlockState().setValue(GravityGeneratorBlock.FACING, Direction.WEST));
        ((GravityGeneratorBlockEntity) level.getBlockEntity(wall)).toggle();
        level.setBlockAndUpdate(wall.east(), PowerContent.BATTERY.get().defaultBlockState());
        ((BatteryBlockEntity) level.getBlockEntity(wall.east())).set(400_000);
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:white_seat"));
        CosmosClientSmoke.require(block != Blocks.AIR, "Getting out of a seat needs Create's seat");
        level.setBlockAndUpdate(base.offset(-3, 1, 0), block.defaultBlockState());
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                base.getX() - 5, base.getY() - 1, base.getZ() - 3, base.getX() + 6, base.getY() + 11, base.getZ() + 3));
    }

    private static void sit(ServerPlayer player) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        if (crafts == null || crafts.getAllSubLevels().size() != 1) {
            serverFailure = "The cabin must have become one craft: " + (crafts == null ? "no crafts there" : crafts.getAllSubLevels().size() + " crafts");
            return;
        }
        var sub = (ServerSubLevel) crafts.getAllSubLevels().getFirst();
        craft = sub.getUniqueId();
        CraftGravity.exempt(sub, true);
        send(player, 0);
        var blocks = sub.getPlot().getBoundingBox();
        for (BlockPos at : BlockPos.betweenClosed(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX(), blocks.maxY(), blocks.maxZ())) {
            BlockState state = sub.getLevel().getBlockState(at);
            if (BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_seat")) seat = at.immutable();
            if (state.getBlock() instanceof GravityGeneratorBlock)
                if (state.getValue(GravityGeneratorBlock.FACING) == Direction.UP) floorGen = at.immutable(); else wallGen = at.immutable();
        }
        if (seat == null || floorGen == null || wallGen == null) { serverFailure = "The seat and both generators must be among the craft's blocks: " + seat + ", " + floorGen + ", " + wallGen; return; }
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        try {
            Class.forName("com.simibubi.create.content.contraptions.actors.seat.SeatBlock")
                    .getMethod("sitDown", Level.class, BlockPos.class, Entity.class)
                    .invoke(null, player.serverLevel(), seat, player);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("COSMOS_SMOKE: could not sit the player in the seat", e);
        }
        System.out.println("COSMOS_SMOKE: gravity: a craft at " + BlockPos.containing(player.position()) + ", " + craft + ", its seat at " + seat + ", the floor's generator at "
                + floorGen + ", the wall's at " + wallGen + "; the player seated " + player.isPassenger());
    }

    @Nullable
    private static ServerSubLevel craft(MinecraftServer server) {
        var crafts = SubLevelContainer.getContainer(server.getLevel(CelestialBodies.SPACE));
        return crafts == null || craft == null ? null : crafts.getSubLevel(craft) instanceof ServerSubLevel sub ? sub : null;
    }
    private static void switchTo(ServerPlayer player, boolean floor, boolean wall) {
        var sub = craft(player.server);
        if (sub == null) { serverFailure = "The craft must be there to switch its generators"; return; }
        var level = sub.getLevel();
        if (!(level.getBlockEntity(floorGen) instanceof GravityGeneratorBlockEntity a) || !(level.getBlockEntity(wallGen) instanceof GravityGeneratorBlockEntity b)) {
            serverFailure = "Both generators must be on the craft still";
            return;
        }
        for (var it : floor ? List.of(a, b) : List.of(b, a)) {
            boolean want = it == a ? floor : wall;
            if (it.switchedOn() != want) it.toggle();
        }
        System.out.println("COSMOS_SMOKE: gravity: the floor's generator " + a.rest() + ", the wall's " + b.rest());
    }
    private static void send(ServerPlayer player, double speed) {
        var sub = craft(player.server);
        if (sub == null) { serverFailure = "The craft must be there to be sent along at " + speed; return; }
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        Vector3d v = handle.getLinearVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(new Vector3d(speed, 0, 0).sub(v), new Vector3d());
    }
    private static void spin(ServerPlayer player, double degrees) {
        var sub = craft(player.server);
        if (sub == null) { serverFailure = "The craft must be there to turn"; return; }
        Vec3 toSun = Sunlight.at(player.serverLevel(), player.position()).toSun();
        Vector3d axis = Math.abs(toSun.x) >= Math.abs(toSun.z) ? new Vector3d(1, 0, 0) : new Vector3d(0, 0, 1);
        if (degrees != 0) System.out.println("COSMOS_SMOKE: gravity: the craft turned about " + (axis.x != 0 ? "X" : "Z") + ", the way to the Sun " + fmt(toSun));
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        Vector3d w = handle.getAngularVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(new Vector3d(), axis.mul(Math.toRadians(degrees)).sub(w));
    }
    private static void removeCraft(ServerPlayer player) {
        player.stopRiding();
        player.setGameMode(GameType.CREATIVE);
        var sub = craft(player.server);
        if (sub != null) SubLevelContainer.getContainer(sub.getLevel()).removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
    }

    private static Vec3 up(Quaterniondc turn) { return vec(turn.transform(new Vector3d(0, 1, 0))); }
    private static Vec3 vec(Vector3d v) { return new Vec3(v.x, v.y, v.z); }
    private static String fmt(Vec3 v) { return String.format(Locale.ROOT, "%.3f, %.3f, %.3f", v.x, v.y, v.z); }

    private GravitySmoke() {}
}
