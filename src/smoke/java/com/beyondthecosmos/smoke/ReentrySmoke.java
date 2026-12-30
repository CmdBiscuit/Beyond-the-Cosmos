package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.rocketry.ReentryEffects;
import com.beyondthecosmos.client.rocketry.ReentryHeat;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.HeatShieldBlock;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.sable.CraftAero;
import com.beyondthecosmos.space.sable.CraftTracking;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Coming back in through Earth's air. */
final class ReentrySmoke {
    private static final boolean STEEP = "reentry-steep-round".equals(System.getProperty("beyondthecosmos.smoke.only"));
    private static int crossedAt;
    private static Vec3 lastPlace;
    private static ResourceKey<Level> lastWorld;
    private static final ArrayDeque<String> TRACE = new ArrayDeque<>();
    private static final List<String> JUMPS = new ArrayList<>();
    private static int step, ticks, inSpaceSince, aboardFor, shot, strongSince, peakShot;
    private static volatile UUID craft;
    private static volatile UUID network;
    private static BlockPos origin;
    private static Vector3d originLocal = new Vector3d(), spot;
    private static Vec3 start;
    private static double startSpeed, lowestSpeed = Double.MAX_VALUE, peakPlasma, peakHeat, hottest;
    private static int drawnFrames, frames, measured;
    private static long measureFrom;
    private static double msWith = Double.NaN, msWithout = Double.NaN;
    private static boolean vsyncWas;
    private static long framesSince;
    private static double fps = Double.NaN;
    private static volatile double serverSpeed = Double.NaN, serverAblator, serverHottest;
    private static volatile int serverBurned, burnedBefore;
    private record Chase(Vec3 eye, Vec3 at, boolean inside) {}
    private static Chase chase;
    private static ArmorStand stand;
    private static float chaseYaw, chasePitch, chaseRoll;
    private static Vec3 forward = new Vec3(1, 0, 0);
    private static boolean listening;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener(ReentrySmoke::frame);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ReentrySmoke::angles);
        }
        switch (step) {
            case 0 -> {
                if (ticks == 1 && !CosmosClientSmoke.worldChecked()) { ticks = 0; return false; }
                if (ticks == 1) CosmosClientSmoke.server(ReentrySmoke::goToBuild);
                if (inSpaceSince == 0 && ticks > 1 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) inSpaceSince = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got out to space");
                if (inSpaceSince == 0) return false;
                if (ticks == inSpaceSince + 40) CosmosClientSmoke.server(ReentrySmoke::build);
                if (ticks == inSpaceSince + 50) CosmosClientSmoke.server(ReentrySmoke::moveOut);
                if (ticks == inSpaceSince + 56) CosmosClientSmoke.server(ReentrySmoke::board);
                if (ticks > inSpaceSince + 60 && craft != null && SableCrew.aboard(game.player)) aboardFor++;
                else aboardFor = 0;
                if (aboardFor > 20) next();
                CosmosClientSmoke.require(ticks < inSpaceSince + 400, "The capsule never became a craft in Earth's air with the player in it");
            }
            case 1 -> {
                if (ticks == 1) CosmosClientSmoke.server(ReentrySmoke::launch);
                if (ticks == 3) CosmosClientSmoke.server(ReentrySmoke::takeControls);
                follow(game);
                if (STEEP && ticks >= 5) {
                    step = 3;
                    ticks = 0;
                    System.out.println("COSMOS_SMOKE: re-entry step 3 (steep: watched in, no shots)");
                    return false;
                }
                if (strongSince == 0 && ReentryEffects.plasma(craft) >= 0.8f) strongSince = ticks;
                CosmosClientSmoke.require(ticks < 400, "The capsule's glow never built to strong: " + peakPlasma + " at most (heat " + peakHeat + " K a second)");
                if (strongSince > 0 && ticks >= strongSince + 20) next();
            }
            case 2 -> {
                follow(game);
                shots(game);
            }
            case 3 -> {
                follow(game);
                if (!STEEP && peakShot == 0 && ReentryEffects.plasma(craft) >= 1.5f && !CosmosClientSmoke.capturing()) {
                    peakShot = ticks;
                    chase = new Chase(new Vec3(-3, 3, 18), new Vec3(-6, 0, 0), false);
                    if (stand == null) {
                        stand = new ArmorStand(EntityType.ARMOR_STAND, game.level);
                        stand.setInvisible(true);
                        stand.setNoGravity(true);
                    }
                    game.setCameraEntity(stand);
                }
                if (peakShot > 0 && ticks == peakShot + 5) CosmosClientSmoke.capture("reentry-7-hottest.png");
                if (peakShot > 0 && ticks == peakShot + 12) {
                    vsyncWas = game.options.enableVsync().get();
                    game.options.framerateLimit().set(260);
                    game.options.enableVsync().set(false);
                    measureFrom = System.nanoTime();
                    measured = 0;
                }
                if (peakShot > 0 && ticks == peakShot + 52) {
                    msWith = (System.nanoTime() - measureFrom) / 1e6 / Math.max(1, measured);
                    ReentryEffects.drawGlow = false;
                    measureFrom = System.nanoTime();
                    measured = 0;
                }
                if (peakShot > 0 && ticks == peakShot + 92) {
                    msWithout = (System.nanoTime() - measureFrom) / 1e6 / Math.max(1, measured);
                    ReentryEffects.drawGlow = true;
                    game.options.framerateLimit().set(60);
                    game.options.enableVsync().set(vsyncWas);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: re-entry: a frame took %.2f ms with the glow, %.2f without (%dx%d)",
                            msWith, msWithout, game.getMainRenderTarget().width, game.getMainRenderTarget().height));
                    chase = null;
                    game.setCameraEntity(game.player);
                    game.options.hideGui = false;
                }
                boolean gone = game.level == null || !game.level.dimension().equals(CelestialBodies.SPACE) || clientCraft(game) == null;
                if (STEEP) {
                    if (crossedAt == 0 && game.level != null && !game.level.dimension().equals(CelestialBodies.SPACE)) {
                        crossedAt = ticks;
                        CosmosClientSmoke.server(ReentrySmoke::report);
                        System.out.println("COSMOS_SMOKE: re-entry: crossed into " + game.level.dimension().location() + "; the last ticks before:");
                        TRACE.forEach(System.out::println);
                        TRACE.clear();
                    }
                    watchCrossing(game);
                    if (crossedAt > 0 ? ticks >= crossedAt + 200 : ticks > 1000) {
                        if (crossedAt == 0) CosmosClientSmoke.server(ReentrySmoke::report);
                        next();
                    }
                } else {
                    watchCrossing(game);
                    if (gone || ticks > 1000) {
                        CosmosClientSmoke.server(ReentrySmoke::report);
                        next();
                    }
                }
            }
            case 4 -> {
                if (ticks < 10) return false;
                chase = null;
                if (stand != null) game.setCameraEntity(game.player);
                stand = null;
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: re-entry: began at %.0f blocks a second against the air, slowest seen %.0f; glow at most %.2f"
                        + " (heat %.0f K a second), drawn in %d frames (%.0f frames a second while it glowed); the server had it at %.0f against the air at the last,"
                        + " %.0f K at its hottest, %.3f of a shield's ablator burned, %d blocks burned away", startSpeed, lowestSpeed, peakPlasma, peakHeat,
                        drawnFrames, fps, serverSpeed, serverHottest, serverAblator, serverBurned));
                CosmosClientSmoke.require(peakPlasma >= 0.8, "The capsule must have glowed strongly coming in: " + peakPlasma);
                CosmosClientSmoke.require(drawnFrames > 20, "The glow must have been drawn: " + drawnFrames + " frames");
                CosmosClientSmoke.require(serverHottest > 1000, "The capsule's shield must have got hot: " + serverHottest + " K");
                CosmosClientSmoke.require(serverAblator > 0, "The capsule's shield must have burned some ablator");
                CosmosClientSmoke.require(hottest > 0, "The game must have been told of the capsule's hot blocks (ReentryHeat)");
                double slowest = Math.min(lowestSpeed, Double.isNaN(serverSpeed) ? Double.MAX_VALUE : serverSpeed);
                CosmosClientSmoke.require(slowest < (STEEP ? 0.97 : 0.8) * startSpeed, "The air must have slowed the capsule: " + slowest + " against " + startSpeed + " at first");
                if (STEEP) CosmosClientSmoke.require(crossedAt > 0, "The capsule must have crossed into Earth");
                CosmosClientSmoke.require(JUMPS.isEmpty(), "The player must stay with the capsule: " + String.join("; ", JUMPS));
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static void follow(Minecraft game) {
        if (craft == null) return;
        float plasma = ReentryEffects.plasma(craft);
        peakPlasma = Math.max(peakPlasma, plasma);
        peakHeat = Math.max(peakHeat, ReentryEffects.heat(craft));
        if (ReentryEffects.drawn() > 0) drawnFrames++;
        var hot = ReentryHeat.hot(craft);
        if (hot != null) for (float k : hot.values()) hottest = Math.max(hottest, k);
        var sub = clientCraft(game);
        if (sub != null) {
            Vector3d from = new Vector3d(sub.lastPose().position()), to = new Vector3d(sub.logicalPose().position());
            Vec3 at = new Vec3(to.x, to.y, to.z);
            var air = Atmosphere.at(game.level.dimension(), at, game.level.getGameTime());
            Vec3 velocity = new Vec3(to.x - from.x, to.y - from.y, to.z - from.z).scale(20);
            if (air != null && velocity.lengthSqr() > 1) {
                Vec3 against = velocity.subtract(air.wind());
                if (against.lengthSqr() > 1) forward = forward.scale(0.7).add(against.normalize().scale(0.3)).normalize();
                if (step >= 1 && ticks > 20) lowestSpeed = Math.min(lowestSpeed, against.length());
            }
        }
        if (ticks % 20 == 0) {
            if (framesSince > 0 && plasma > 0.3f) fps = frames / ((System.nanoTime() - framesSince) / 1e9);
            frames = 0;
            framesSince = System.nanoTime();
            CosmosClientSmoke.server(ReentrySmoke::measure);
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: re-entry: glow %.2f, mist %.2f, heat %.0f K a second, mach %.1f, %d sparks; server: %.0f against the air, hottest %.0f K, ablator %.3f",
                    plasma, ReentryEffects.vapor(craft), ReentryEffects.heat(craft), ReentryEffects.mach(craft), ReentryEffects.sparks(craft), serverSpeed, serverHottest, serverAblator));
        }
    }

    private static void shots(Minecraft game) {
        Chase[] views = {
                new Chase(new Vec3(-2, 2.5, 15), new Vec3(-5, 0, 0), false),
                new Chase(new Vec3(11, 3, 8), new Vec3(0, 0, 0), false),
                new Chase(new Vec3(-16, 7, 4), new Vec3(-2, 0, 0), false),
                new Chase(new Vec3(-30, 22, 70), new Vec3(-25, 0, 0), false),
                new Chase(new Vec3(2.0, 3.2, 1.8), new Vec3(-12, 11, -2), true)};
        String[] names = {"reentry-1-side.png", "reentry-2-front.png", "reentry-3-trail.png", "reentry-4-far.png", "reentry-5-cabin.png"};
        int at = ticks - 1;
        int index = at / 12, within = at % 12;
        if (index < views.length) {
            if (within == 0) {
                chase = views[index];
                if (stand == null) {
                    stand = new ArmorStand(EntityType.ARMOR_STAND, game.level);
                    stand.setInvisible(true);
                    stand.setNoGravity(true);
                }
                game.setCameraEntity(stand);
            }
            if (within == 5) CosmosClientSmoke.capture(names[index]);
            return;
        }
        if (index == views.length) {
            if (within == 0) {
                chase = null;
                game.setCameraEntity(game.player);
                game.options.hideGui = false;
            }
            if (within == 5) CosmosClientSmoke.captureWithGui("reentry-6-instruments.png");
            return;
        }
        if (!CosmosClientSmoke.capturing()) {
            game.options.hideGui = false;
            next();
        }
    }

    private static void frame(RenderFrameEvent.Pre event) {
        var game = Minecraft.getInstance();
        frames++;
        measured++;
        if (chase == null || stand == null || game.level == null || craft == null) return;
        var sub = clientCraft(game);
        if (sub == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var pose = sub.renderPose(partial);
        Vector3d middle = pose.transformPosition(new Vector3d(originLocal).add(2.5, 2.5, 2.5));
        Vec3 centre = new Vec3(middle.x, middle.y, middle.z);
        Vec3 up = CelestialBodies.EARTH.upAt(centre, game.level.getGameTime());
        up = up.subtract(forward.scale(up.dot(forward))).normalize();
        Vec3 side = forward.cross(up).normalize();
        Vec3 eye, look;
        if (chase.inside()) {
            Vector3d e = pose.transformPosition(new Vector3d(originLocal).add(chase.eye().x, chase.eye().y, chase.eye().z));
            Vector3d l = pose.transformPosition(new Vector3d(originLocal).add(chase.at().x, chase.at().y, chase.at().z));
            eye = new Vec3(e.x, e.y, e.z);
            look = new Vec3(l.x, l.y, l.z);
            up = pose.transformNormal(new Vec3(0, 0, 1)).normalize();
        } else {
            eye = centre.add(forward.scale(chase.eye().x)).add(up.scale(chase.eye().y)).add(side.scale(chase.eye().z));
            look = centre.add(forward.scale(chase.at().x)).add(up.scale(chase.at().y)).add(side.scale(chase.at().z));
        }
        Vec3 feet = eye.subtract(0, stand.getEyeHeight(), 0);
        stand.setPos(feet);
        stand.xo = feet.x; stand.yo = feet.y; stand.zo = feet.z;
        stand.xOld = feet.x; stand.yOld = feet.y; stand.zOld = feet.z;
        Vec3 way = look.subtract(eye).normalize();
        chaseYaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        chasePitch = (float) -Math.toDegrees(Math.asin(Math.clamp(way.y, -1, 1)));
        stand.setYRot(chaseYaw); stand.yRotO = chaseYaw;
        stand.setXRot(chasePitch); stand.xRotO = chasePitch;
        Vec3 right = way.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() > 1.0E-8) {
            right = right.normalize();
            Vec3 vertical = right.cross(way).normalize();
            Vec3 wanted = up.subtract(way.scale(up.dot(way)));
            chaseRoll = (float) Math.toDegrees(Math.atan2(wanted.dot(right), wanted.dot(vertical)));
        } else chaseRoll = 0;
    }
    private static void angles(ViewportEvent.ComputeCameraAngles event) {
        if (chase == null || stand == null || Minecraft.getInstance().getCameraEntity() != stand) return;
        event.setYaw(chaseYaw);
        event.setPitch(chasePitch);
        event.setRoll(chaseRoll);
    }

    private static ClientSubLevel clientCraft(Minecraft game) {
        if (game.level == null || craft == null) return null;
        var container = SubLevelContainer.getContainer(game.level);
        return container == null ? null : container.getSubLevel(craft) instanceof ClientSubLevel sub ? sub : null;
    }

    private static void goToBuild(ServerPlayer player) {
        ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
        var earth = CelestialBodies.EARTH;
        double out = Math.max(60_000, 1.7 * (earth.halfSize() + Atmosphere.top(Atmosphere.EARTH)));
        player.teleportTo(space, 3000.5, 1000.01, -out - 0.5, Set.of(), 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }
    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        origin = BlockPos.containing(player.position()).offset(-2, -2, -2);
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            level.setBlockAndUpdate(origin.offset(x, 0, z), RocketryContent.HEAT_SHIELD.get().defaultBlockState().setValue(HeatShieldBlock.FACING, Direction.DOWN));
            level.setBlockAndUpdate(origin.offset(x, 1, z), Blocks.IRON_BLOCK.defaultBlockState());
            for (int y = 2; y <= 3; y++) if (x == 0 || z == 0 || x == 4 || z == 4) level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.GLASS.defaultBlockState());
        }
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            var at = origin.offset(x, 0, z);
            level.setBlockAndUpdate(at, HeatShieldBlock.joined(level.getBlockState(at), level, at));
        }
        level.setBlockAndUpdate(origin.offset(2, 2, 1), RocketryContent.CONTROL_PANEL.get().defaultBlockState());
        network = ((ControlPanelBlockEntity) level.getBlockEntity(origin.offset(2, 2, 1))).network();
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                origin.getX(), origin.getY(), origin.getZ(), origin.getX() + 4, origin.getY() + 3, origin.getZ() + 4));
    }
    private static void moveOut(ServerPlayer player) {
        var level = player.serverLevel();
        var crafts = SubLevelContainer.getContainer(level);
        ServerSubLevel sub = null;
        for (var any : crafts.getAllSubLevels())
            if (any instanceof ServerSubLevel found && found.logicalPose().position().distance(origin.getX() + 2.5, origin.getY() + 2, origin.getZ() + 2.5) < 6) sub = found;
        CosmosClientSmoke.require(sub != null, "The capsule must have become a craft");
        craft = sub.getUniqueId();
        var pose = sub.logicalPose();
        spot = pose.transformPositionInverse(new Vector3d(origin.getX() + 2.5, origin.getY() + 2.0, origin.getZ() + 2.5));
        originLocal = pose.transformPositionInverse(new Vector3d(origin.getX(), origin.getY(), origin.getZ()));
        CraftTracking.leaving(player, level, true);
        ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        var earth = CelestialBodies.EARTH;
        long time = level.getGameTime();
        Vec3 axis = earth.spinAxis(), sun = CelestialBodies.sunPosition(time).subtract(earth.center(time)).normalize();
        Vec3 up = sun.subtract(axis.scale(sun.dot(axis))).normalize();
        var kind = Atmosphere.EARTH;
        double edge = (earth.exitAltitude() - 64) / earth.surfaceScale(), top = Atmosphere.top(kind);
        start = earth.center(time).add(up.scale(earth.halfSize() + edge + 0.8 * (top - edge)));
        Vec3 way = way(start, time);
        var turn = new Quaterniond().rotationTo(0, -1, 0, way.x, way.y, way.z).mul(pose.orientation());
        var moved = new Pose3d(pose);
        moved.orientation().set(turn);
        Vector3d at = moved.transformPosition(new Vector3d(spot));
        Vector3d middle = moved.transformPosition(new Vector3d(originLocal).add(2.5, 2.5, 2.5));
        moved.position().add(start.x - middle.x, start.y - middle.y, start.z - middle.z);
        at = moved.transformPosition(new Vector3d(spot));
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        Vector3d feetUp = turn.transform(new Vector3d(0, 0.05, 0));
        player.connection.teleport(at.x + feetUp.x, at.y + feetUp.y, at.z + feetUp.z, 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
        var handle = RigidBodyHandle.of(sub);
        handle.teleport(new Vector3d(moved.position()), turn);
        Vec3 wind = earth.pointVelocity(start, time).scale(20);
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate().add(wind.x, wind.y, wind.z), handle.getAngularVelocity(new Vector3d()).negate());
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: re-entry: the capsule at %.0f over Earth's ground (its air from %.0f to %.0f), %.6f of air there",
                earth.distanceToSurface(start, time), edge, top, Atmosphere.spaceDensity(kind, earth.distanceToSurface(start, time))));
    }
    private static Vec3 way(Vec3 at, double time) {
        var earth = CelestialBodies.EARTH;
        Vec3 up = earth.upAt(at, time), along = earth.pointVelocity(at, time);
        along = along.subtract(up.scale(along.dot(up))).normalize();
        double down = Math.toRadians(STEEP ? 60 : 12);
        return along.scale(Math.cos(down)).subtract(up.scale(Math.sin(down))).normalize();
    }
    private static void board(ServerPlayer player) {
        var level = player.serverLevel();
        var sub = (ServerSubLevel) SubLevelContainer.getContainer(level).getSubLevel(craft);
        CosmosClientSmoke.require(sub != null, "The capsule must be in Earth's air");
        CraftTracking.send(player, sub);
        ((PlayerFreezeExtension) player).sable$freezeTo(craft, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft, spot)));
        burnedBefore = CraftAero.burned;
    }
    private static void launch(ServerPlayer player) {
        var level = player.server.getLevel(CelestialBodies.SPACE);
        var sub = (ServerSubLevel) SubLevelContainer.getContainer(level).getSubLevel(craft);
        CosmosClientSmoke.require(sub != null, "The capsule must still be in space");
        long time = level.getGameTime();
        var centre = sub.logicalPose().transformPosition(new Vector3d(sub.getMassTracker().getCenterOfMass()));
        Vec3 at = new Vec3(centre.x, centre.y, centre.z);
        startSpeed = (STEEP ? 2.0 : 1.7) * Atmosphere.referenceSpeed();
        Vec3 wanted = CelestialBodies.EARTH.pointVelocity(at, time).scale(20).add(way(at, time).scale(startSpeed));
        var handle = RigidBodyHandle.of(sub);
        Vector3d now = handle.getLinearVelocity(new Vector3d());
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(new Vector3d(wanted.x - now.x, wanted.y - now.y, wanted.z - now.z), handle.getAngularVelocity(new Vector3d()).negate());
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: re-entry: let go at %.0f blocks a second against the air", startSpeed));
    }
    private static void takeControls(ServerPlayer player) {
        var level = player.server.getLevel(CelestialBodies.SPACE);
        var panel = RocketNetworks.panel(level, network);
        if (panel != null) RocketControl.use(player, panel);
        System.out.println("COSMOS_SMOKE: re-entry: the controls " + (panel == null ? "not found" : panel.pilot() != null ? "taken" : "out of reach"));
    }
    private static void measure(ServerPlayer player) {
        for (var level : player.server.getAllLevels()) {
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts == null || !(crafts.getSubLevel(craft) instanceof ServerSubLevel sub)) continue;
            var handle = RigidBodyHandle.of(sub);
            var centre = sub.logicalPose().transformPosition(new Vector3d(sub.getMassTracker().getCenterOfMass()));
            Vec3 at = new Vec3(centre.x, centre.y, centre.z);
            var air = Atmosphere.at(level.dimension(), at, level.getGameTime());
            Vector3d v = handle == null ? new Vector3d() : handle.getLinearVelocity(new Vector3d());
            Vec3 against = new Vec3(v.x, v.y, v.z).subtract(air == null ? Vec3.ZERO : air.wind());
            serverSpeed = against.length();
            double most = 0;
            for (double t : CraftAero.temperatures(craft).values()) most = Math.max(most, t);
            serverHottest = Math.max(serverHottest, most);
            serverAblator = CraftAero.ablatorUsed(craft);
            serverBurned = CraftAero.burned - burnedBefore;
        }
    }
    private static void report(ServerPlayer player) {
        measure(player);
        if (STEEP) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: re-entry: the server has the capsule at %.0f blocks a second against the air", serverSpeed));
    }

    private static int printUntil;

    private static void watchCrossing(Minecraft game) {
        if (game.level == null || game.player == null) return;
        Vec3 here = game.player.position();
        boolean jumped = Math.abs(here.x) > 18_000_000 || Math.abs(here.z) > 18_000_000
                || lastPlace != null && game.level.dimension() == lastWorld && here.distanceTo(lastPlace) > 500;
        if (jumped && JUMPS.size() < 3) JUMPS.add(String.format(Locale.ROOT, "tick %d (%s): the player's game put them at %s, %.0f blocks from the tick before, in %s",
                ticks, crossedAt == 0 ? "before the crossing" : (ticks - crossedAt) + " ticks across", here,
                lastPlace == null ? Double.NaN : here.distanceTo(lastPlace), game.level.dimension().location()));
        lastPlace = here;
        lastWorld = game.level.dimension();
        String line = traceLine(game);
        if (jumped) {
            TRACE.forEach(System.out::println);
            TRACE.clear();
            printUntil = ticks + 40;
        }
        if (ticks <= printUntil || crossedAt > 0 && ticks <= crossedAt + 60) {
            System.out.println(line);
            return;
        }
        TRACE.addLast(line);
        while (TRACE.size() > 30) TRACE.removeFirst();
    }

    private static String traceLine(Minecraft game) {
        var player = game.player;
        UUID frozen = ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel();
        UUID aboard = SableCrew.craftAboard(player);
        var sub = clientCraft(game);
        String drawn = "unknown to the game";
        if (sub != null) {
            var p = sub.logicalPose().position();
            var l = sub.lastPose().position();
            int held;
            synchronized (sub.getInterpolator().buffer) { held = sub.getInterpolator().buffer.size(); }
            var state = ((ClientSubLevelContainer) SubLevelContainer.getContainer(game.level)).getInterpolation();
            drawn = String.format(Locale.ROOT, "at %.1f %.1f %.1f (last %.1f %.1f %.1f, %.0f from the player), %d places held, finalized %s, pointer %.2f",
                    p.x(), p.y(), p.z(), l.x(), l.y(), l.z(), player.position().distanceTo(new Vec3(p.x(), p.y(), p.z())), held, sub.isFinalized(),
                    state == null ? Double.NaN : state.getTickPointer());
        }
        var here = SubLevelContainer.getContainer(game.level);
        return String.format(Locale.ROOT, "COSMOS_SMOKE: re-entry trace %d: %s (%d crafts in the game), player %.1f %.1f %.1f going %.0f a second, held to %s, aboard %s; the capsule %s",
                ticks, game.level.dimension().location().getPath(), here == null ? 0 : here.getAllSubLevels().size(), player.getX(), player.getY(), player.getZ(),
                player.getDeltaMovement().length() * 20, frozen == null ? "-" : frozen.toString().substring(0, 8), aboard == null ? "-" : aboard.toString().substring(0, 8), drawn);
    }

    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: re-entry step " + step); }
    private ReentrySmoke() {}
}
