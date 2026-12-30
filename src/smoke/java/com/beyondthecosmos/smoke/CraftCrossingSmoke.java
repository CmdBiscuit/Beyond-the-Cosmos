package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.space.HeldWorlds;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.sable.CabinEyes;
import com.beyondthecosmos.space.sable.CraftCrossing;
import com.beyondthecosmos.space.sable.CraftTracking;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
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
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.joml.Vector3d;

/** A Create Aeronautics craft crossing into space and back with its crew. */
final class CraftCrossingSmoke {
    private static int step, ticks;
    private static UUID network, craft;
    private static BlockPos floor;
    private static LocalPlayer player;
    private static int switchesBefore;
    private static Vec3 spot, arrivedAt;
    private static ResourceKey<Level> from;
    private static long lastTickAt, longestTickAroundCrossing;
    private static int ticksToCraft, onEarthSince, waitedForControls, unseated, traced;
    private static final List<Double> movesAfter = new ArrayList<>();
    private static final List<String> standingStill = new ArrayList<>();
    private static Vec3 lastAfter;
    private static final boolean SEATED = "craftcross-seated".equals(System.getProperty("beyondthecosmos.smoke.only"));
    private static final BlockPos SEAT = new BlockPos(1, 1, 0), OTHER_SEAT = new BlockPos(1, 1, 2);
    private static volatile BlockPos seatAt;

    static boolean tick(Minecraft game) throws Exception {
        ticks++;
        CosmosClientSmoke.done();
        long now = System.nanoTime();
        long sinceLast = lastTickAt == 0 ? 0 : now - lastTickAt;
        lastTickAt = now;
        switch (step) {
            case 0 -> {
                CosmosClientSmoke.require(ModList.get().isLoaded("sable") && ModList.get().isLoaded("dimensional_sable"),
                        "The craft crossing test needs Create Aeronautics and Dimensional Sable: -PwithAeronautics");
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    for (var level : p.server.getAllLevels()) {
                        var crafts = SubLevelContainer.getContainer(level);
                        if (crafts != null) for (var left : List.copyOf(crafts.getAllSubLevels()))
                            crafts.removeSubLevel(left, SubLevelRemovalReason.REMOVED);
                    }
                    var earth = p.server.overworld();
                    earth.getChunk(4230 >> 4, -1294 >> 4);
                    p.teleportTo(earth, 4230.5, earth.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 4230, -1294) + 3, -1293.5, Set.of(), 0, 0);
                });
                if (onEarthSince == 0 && ticks > 1 && CosmosClientSmoke.ready(Level.OVERWORLD)) onEarthSince = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got to Earth");
                if (onEarthSince == 0) return false;
                if (ticks == onEarthSince + 20) CosmosClientSmoke.server(CraftCrossingSmoke::build);
                if (ticks == onEarthSince + 40 && network != null) CosmosClientSmoke.server(p -> {
                    var panel = RocketNetworks.panel(p.level(), network);
                    CosmosClientSmoke.require(panel != null && SableCompanion.INSTANCE.getContaining(panel) != null, "The rocket must be a craft");
                    craft = SableCompanion.INSTANCE.getContaining(panel).getUniqueId();
                    if (SEATED) sitDown(p, seatAt = panel.getBlockPos().offset(SEAT.getX() - 1, SEAT.getY() - 1, SEAT.getZ() - 1));
                });
                if (ticks > onEarthSince + 40 && craft != null && (!SEATED || game.player.isPassenger())) next();
                CosmosClientSmoke.require(ticks < onEarthSince + 240, "The rocket never became a craft");
            }
            case 1 -> {
                if (ticks == 2) CosmosClientSmoke.server(CraftCrossingSmoke::lift);
                if (ticks == 5 && !SEATED) CosmosClientSmoke.server(CraftCrossingSmoke::settle);
                if (ticks % 40 == 0) {
                    var crafts = SubLevelContainer.getContainer(game.level);
                    var on = crafts == null ? null : crafts.getSubLevel(craft);
                    System.out.println("COSMOS_SMOKE: craft crossing: hovering, player at " + game.player.position() + " in " + game.level.dimension().location()
                            + ", craft " + (on == null ? "not in the game" : "at " + on.logicalPose().position()) + ", tracking " + SableCompanion.INSTANCE.getTrackingSubLevel(game.player)
                            + ", held " + HeldWorlds.held(CelestialBodies.SPACE));
                }
                if (ticks > 10 && HeldWorlds.held(CelestialBodies.SPACE) != null && aboard(game) && ticks > 60) {
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    CosmosClientSmoke.capture("craft-crossing-00-under-the-edge.png");
                    next();
                }
                CosmosClientSmoke.require(ticks < 400, "Hovering under the edge, the player's game must hold space ready and the player stand on the craft: held "
                        + (HeldWorlds.held(CelestialBodies.SPACE) != null) + ", aboard " + aboard(game));
            }
            case 2 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> RocketNetworks.panel(p.level(), network).setControls(0, false));
                if (ticks == 4) CosmosClientSmoke.server(p -> RocketControl.use(p, RocketNetworks.panel(p.level(), network)));
                if (ticks < 8 || ticks == 8 && RocketControlClient.panel() == null) {
                    if (ticks == 8) ticks = 7;
                    CosmosClientSmoke.require(ticks < 7 || RocketControlClient.panel() != null || ++waitedForControls < 200, "The player never got the rocket's controls");
                    return false;
                }
                if (ticks == 8) {
                    CosmosClientSmoke.require(RocketControlClient.throttle() == 0 && !RocketControlClient.ignition(),
                            "At the controls, the engine must be off: throttle " + RocketControlClient.throttle() + ", ignition " + RocketControlClient.ignition());
                    player = game.player;
                    switchesBefore = HeldWorlds.switches;
                    from = game.level.dimension();
                    longestTickAroundCrossing = 0;
                    CosmosClientSmoke.server(p -> throwUp(p, 15));
                }
                if (ticks > 8) {
                    if (game.level.dimension().equals(from)) {
                        if (spot() != null) spot = spot();
                        if (ticks % 20 == 0) {
                            var crafts = SubLevelContainer.getContainer(game.level);
                            var on = crafts == null ? null : crafts.getSubLevel(craft);
                            System.out.println("COSMOS_SMOKE: craft crossing: climbing, player at " + game.player.position() + (game.player.isPassenger() ? " seated" : "")
                                    + ", craft " + (on == null ? "not in the game" : "at " + on.logicalPose().position()));
                        }
                        CosmosClientSmoke.require(ticks < 200, "The craft never crossed into space");
                    } else if (crossed(game, sinceLast)) next();
                }
            }
            case 3 -> {
                watchArrival(game);
                if (ticks == 20) CosmosClientSmoke.capture("craft-crossing-01-in-space.png");
                if (ticks == 35) {
                    Vec3 here = spot();
                    double drift = here == null ? Double.NaN : here.distanceTo(arrivedAt);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft crossing: in space 35 ticks, the player %.2f blocks from where they arrived on the craft", drift));
                    CosmosClientSmoke.require(drift < 0.5, "In space the craft's deck must hold the player on their spot: " + drift + " blocks off");
                }
                if (ticks == 40) {
                    switchesBefore = HeldWorlds.switches;
                    from = game.level.dimension();
                    player = game.player;
                    longestTickAroundCrossing = 0;
                    ticksToCraft = 0;
                    CosmosClientSmoke.server(CraftCrossingSmoke::pushDown);
                }
                if (ticks > 40) {
                    if (game.level.dimension().equals(from)) {
                        if (spot() != null) spot = spot();
                        CosmosClientSmoke.require(ticks < 240, "The craft never came back down into Earth");
                    } else if (crossed(game, sinceLast)) next();
                }
            }
            case 4 -> {
                watchArrival(game);
                if (ticks == 10) CosmosClientSmoke.capture("craft-crossing-02-back-over-earth.png");
                if (ticks == 20) CosmosClientSmoke.server(CraftCrossingSmoke::removeCraft);
                if (ticks > 30) {
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    CosmosClientSmoke.require(standingStill.isEmpty(), "Across, the craft must go on moving in the crew's game, not stand still: "
                            + String.join(", ", standingStill));
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean crossed(Minecraft game, long sinceLast) {
        longestTickAroundCrossing = Math.max(longestTickAroundCrossing, sinceLast);
        if (traced++ < 16) {
            int tick = traced - 1;
            System.out.println("COSMOS_SMOKE: craft crossing: tick " + tick + " after the switch (player's game): at the controls " + (RocketControlClient.panel() != null)
                    + ", seated " + game.player.isPassenger() + ", Sable holding them " + (((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel() != null)
                    + (tick == 0 ? "; the crew's spot read " + CraftCrossing.spotRead : ""));
            CosmosClientSmoke.server(p -> {
                var panel = RocketNetworks.panel(p.level(), network);
                System.out.println("COSMOS_SMOKE: craft crossing: tick " + tick + " after the switch (server): the panel " + (panel == null ? "not found" : panel.getBlockPos() + ", its pilot " + panel.pilot()
                        + ", within reach " + RocketControl.inReach(p, panel)) + ", the player at " + p.position() + (p.isPassenger() ? " seated" : ""));
            });
        }
        CosmosClientSmoke.require(HeldWorlds.switches > switchesBefore, "The crew must cross with no change of world (into the world held ready)");
        CosmosClientSmoke.require(game.player == player, "The crew must cross as the same player");
        var there = SubLevelContainer.getContainer(game.level) == null ? null : SubLevelContainer.getContainer(game.level).getSubLevel(craft);
        if (!(there instanceof ClientSubLevel arrived) || !arrived.isFinalized() || ((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel() != null) {
            ticksToCraft++;
            CosmosClientSmoke.require(ticksToCraft < 40, "The craft never reached the crew's game in " + game.level.dimension().location());
            return false;
        }
        if (SEATED && !game.player.isPassenger()) {
            CosmosClientSmoke.require(++unseated < 60, "The seated pilot was never sat back in the seat in " + game.level.dimension().location());
            return false;
        }
        if (SEATED) {
            System.out.println("COSMOS_SMOKE: craft crossing: seated again " + unseated + " ticks after the craft reached the crew's game");
            unseated = 0;
        }
        Vec3 now = CabinEyes.feet(game.player, arrived.logicalPose(), game.player.position());
        double shift = spot == null ? Double.NaN : now.distanceTo(spot);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft crossing into %s: the craft was in the crew's game %d ticks after the switch;"
                        + " the player %.2f blocks from their spot on it; longest tick round it %.1f ms; the server took %.1f ms, after waiting %d ticks"
                        + " for the ground across; at the controls %s",
                game.level.dimension().location(), ticksToCraft, shift, longestTickAroundCrossing / 1e6,
                CraftCrossing.lastCrossingNanos / 1e6, CraftCrossing.lastCrossingWait,
                RocketControlClient.panel() != null));
        CosmosClientSmoke.require(ticksToCraft <= 2, "The craft must be in the crew's game as they cross: " + ticksToCraft + " ticks after");
        if (SEATED) CosmosClientSmoke.require(game.player.getVehicle() != null && game.player.getVehicle().blockPosition().equals(seatAt),
                "The seated pilot must be back in their own seat at " + seatAt + ": " + (game.player.getVehicle() == null ? "in none" : game.player.getVehicle().blockPosition()));
        else CosmosClientSmoke.require(shift < 1.0, "The crew must keep their spot on the craft: " + shift + " blocks off");
        CosmosClientSmoke.require(RocketControlClient.panel() != null, "The pilot must still be at the controls");
        ticksToCraft = 0;
        traced = 0;
        arrivedAt = now;
        movesAfter.clear();
        var at = arrived.logicalPose().position();
        lastAfter = new Vec3(at.x(), at.y(), at.z());
        System.out.println("COSMOS_SMOKE: craft crossing: tick 0 across; " + pointer(game, arrived));
        CosmosClientSmoke.server(p -> {
            var panel = RocketNetworks.panel(p.level(), network);
            CosmosClientSmoke.require(panel != null && p.getUUID().equals(panel.pilot()), "Across, the panel must still have its pilot");
        });
        return true;
    }

    private static void watchArrival(Minecraft game) {
        if (ticks > 9) return;
        var crafts = SubLevelContainer.getContainer(game.level);
        var on = crafts == null ? null : crafts.getSubLevel(craft);
        if (on != null) {
            var at = on.logicalPose().position();
            Vec3 here = new Vec3(at.x(), at.y(), at.z());
            if (lastAfter != null) movesAfter.add(here.distanceTo(lastAfter));
            lastAfter = here;
            if (on instanceof ClientSubLevel client) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft crossing: tick %d across,"
                    + " moved %.3f; %s", ticks, movesAfter.isEmpty() ? 0 : movesAfter.getLast(), pointer(game, client)));
        }
        if (ticks < 9 || movesAfter.size() < 4) return;
        List<Double> sorted = new ArrayList<>(movesAfter);
        sorted.sort(null);
        double usual = sorted.get(sorted.size() / 2);
        long still = movesAfter.stream().filter(move -> move < usual * 0.25).count();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft crossing: in %s the craft stood still in the crew's game %d of its first %d ticks"
                + " (each tick it moved %.2f blocks: %s)", game.level.dimension().location(), still, movesAfter.size(), usual,
                movesAfter.stream().map(move -> String.format(Locale.ROOT, "%.2f", move)).toList()));
        if (still > 2) standingStill.add(still + " ticks in " + game.level.dimension().location());
    }

    private static String pointer(Minecraft game, ClientSubLevel on) {
        if (!(SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer container)) return "no crafts";
        var state = container.getInterpolation();
        StringBuilder held = new StringBuilder();
        synchronized (on.getInterpolator().buffer) {
            for (var snapshot : on.getInterpolator().buffer) held.append(' ').append(snapshot.gameTick());
        }
        double newest = Double.NaN;
        try {
            var field = state.getClass().getDeclaredField("mostRecentTick");
            field.setAccessible(true);
            newest = field.getDouble(state);
        } catch (ReflectiveOperationException ignored) {}
        return String.format(Locale.ROOT, "newest %.0f, pointer %.2f; the craft at ticks%s", newest, state.getTickPointer(), held);
    }

    private static Vec3 spot() {
        var game = Minecraft.getInstance();
        var crafts = SubLevelContainer.getContainer(game.level);
        var on = crafts == null ? null : crafts.getSubLevel(craft);
        return on == null ? null : CabinEyes.feet(game.player, on.logicalPose(), game.player.position());
    }

    private static boolean aboard(Minecraft game) {
        var on = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(game.player);
        return on != null && on.getUniqueId().equals(craft);
    }

    private static void sitDown(ServerPlayer player, BlockPos at) {
        try {
            Class.forName("com.simibubi.create.content.contraptions.actors.seat.SeatBlock")
                    .getMethod("sitDown", Level.class, BlockPos.class, Entity.class).invoke(null, player.level(), at, player);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("COSMOS_SMOKE: could not sit the player in the seat", e);
        }
    }
    private static void next() { step++; ticks = 0; }

    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        int x = 4230, z = -1294;
        level.getChunk(x >> 4, z >> 4);
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        for (int dx = -2; dx <= 4; dx++) for (int dz = -2; dz <= 4; dz++) {
            level.setBlockAndUpdate(new BlockPos(x + dx, ground, z + dz), Blocks.SMOOTH_STONE.defaultBlockState());
            for (int dy = 1; dy <= 6; dy++) level.setBlockAndUpdate(new BlockPos(x + dx, ground + dy, z + dz), Blocks.AIR.defaultBlockState());
        }
        floor = new BlockPos(x, ground + 2, z);
        for (int dx = 0; dx < 3; dx++) for (int dz = 0; dz < 3; dz++) level.setBlockAndUpdate(floor.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
        if (SEATED) {
            var seat = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:white_seat"));
            CosmosClientSmoke.require(seat != Blocks.AIR, "The seated craft crossing test needs Create's seat");
            level.setBlockAndUpdate(floor.offset(SEAT), seat.defaultBlockState());
            level.setBlockAndUpdate(floor.offset(OTHER_SEAT), seat.defaultBlockState());
        }
        BlockPos thrusterAt = floor.offset(1, -1, 1), panelAt = floor.offset(1, 1, 1);
        level.setBlockAndUpdate(thrusterAt, RocketryContent.BASIC_THRUSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING, Direction.DOWN));
        level.setBlockAndUpdate(panelAt, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.NORTH));
        var linker = new ItemStack(RocketryContent.THRUSTER_LINKER.get());
        for (BlockPos at : new BlockPos[] {panelAt, thrusterAt})
            linker.getItem().useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND, linker, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
        var panel = (ControlPanelBlockEntity) level.getBlockEntity(panelAt);
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                floor.getX(), floor.getY() - 1, floor.getZ(), floor.getX() + 2, floor.getY() + 1, floor.getZ() + 2));
        CosmosClientSmoke.look(player, new Vec3(floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 0.3), Vec3.atCenterOf(panelAt).add(0, 0.2, 0));
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        network = panel.network();
    }

    private static ServerSubLevel craft(ServerLevel level) {
        var crafts = SubLevelContainer.getContainer(level);
        return crafts == null ? null : (ServerSubLevel) crafts.getSubLevel(craft);
    }

    private static void lift(ServerPlayer player) {
        var level = player.serverLevel();
        var rocket = craft(level);
        CosmosClientSmoke.require(rocket != null, "The rocket must be on Earth");
        var pose = rocket.logicalPose();
        Vector3d to = new Vector3d(pose.position().x(), CelestialBodies.EARTH.exitAltitude() - 40, pose.position().z());
        Vec3 shift = new Vec3(to.x - pose.position().x(), to.y - pose.position().y(), to.z - pose.position().z());
        System.out.println("COSMOS_SMOKE: craft crossing: lifting the craft from " + pose.position() + " by " + shift + ", the player from " + player.position()
                + " in " + level.dimension().location());
        if (!SEATED) {
            lifted = pose.transformPositionInverse(new Vector3d(player.getX(), player.getY(), player.getZ()));
            CraftTracking.leaving(player, level, true);
            ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
            var moved = new Pose3d(pose);
            moved.position().set(to);
            Vector3d at = moved.transformPosition(new Vector3d(lifted));
            player.connection.teleport(at.x, at.y + 0.05, at.z, player.getYRot(), player.getXRot());
        }
        var handle = RigidBodyHandle.of(rocket);
        handle.teleport(to, pose.orientation());
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate(), handle.getAngularVelocity(new Vector3d()).negate());
        float hover = (float) (11 * rocket.getMassTracker().getMass() / ThrusterBlock.BASIC_THRUST);
        RocketNetworks.panel(level, network).setControls(hover, true);
    }
    private static Vector3d lifted;

    private static void settle(ServerPlayer player) {
        var rocket = craft(player.serverLevel());
        CosmosClientSmoke.require(rocket != null, "The rocket must hover under the edge");
        CraftTracking.send(player, rocket);
        ((PlayerFreezeExtension) player).sable$freezeTo(rocket.getUniqueId(), lifted);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(rocket.getUniqueId(), lifted)));
    }

    private static void throwUp(ServerPlayer player, double across) {
        var level = player.serverLevel();
        var rocket = craft(level);
        CosmosClientSmoke.require(rocket != null, "The rocket must hover under the edge");
        RocketNetworks.panel(level, network).setControls(0, false);
        double below = CelestialBodies.EARTH.exitAltitude() - rocket.logicalPose().position().y();
        double speed = Math.sqrt(2 * 11 * Math.max(0, below) + across * across);
        var handle = RigidBodyHandle.of(rocket);
        Vector3d v = handle.getLinearVelocity(new Vector3d());
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(new Vector3d(-v.x, speed - v.y, -v.z), handle.getAngularVelocity(new Vector3d()).negate());
        System.out.println("COSMOS_SMOKE: craft crossing: thrown up from Y " + rocket.logicalPose().position().y() + " at " + speed + " (was moving " + v + ")");
    }

    private static final double DOWN_SPEED = 60;
    private static void pushDown(ServerPlayer player) {
        var level = player.serverLevel();
        var rocket = craft(level);
        String where = "nowhere";
        for (var world : player.server.getAllLevels()) if (craft(world) != null) where = world.dimension().location() + " at " + craft(world).logicalPose().position();
        CosmosClientSmoke.require(rocket != null && level.dimension().equals(CelestialBodies.SPACE), "The rocket must be in space with the player: the player is in "
                + level.dimension().location() + " at " + player.position() + ", the rocket " + where);
        var at = rocket.logicalPose().position();
        long time = level.getGameTime();
        var body = CelestialBodies.EARTH;
        var below = body.surfacePosition(SpaceFrame.toTrue(at.x(), at.y(), at.z(), time), 0, 0, time);
        Vec3 down = body.frameAt(below.x, below.z, time).up().scale(-1);
        var handle = RigidBodyHandle.of(rocket);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        Vec3 local = new Vec3(at.x(), at.y(), at.z());
        var slot = SpaceFrame.at(local);
        Vec3 want = slot.localVelocity(body.pointVelocity(slot.toTrue(local, time), time).scale(20).add(down.scale(DOWN_SPEED)), time);
        Vector3d now = handle.getLinearVelocity(new Vector3d());
        System.out.println("COSMOS_SMOKE: craft crossing: sent down from " + local + " at " + DOWN_SPEED + " against Earth (was moving " + now + ")");
        handle.addLinearAndAngularVelocity(new Vector3d(want.x - now.x, want.y - now.y, want.z - now.z), new Vector3d());
    }

    private static void removeCraft(ServerPlayer player) {
        for (var level : player.server.getAllLevels()) {
            var rocket = craft(level);
            if (rocket != null) SubLevelContainer.getContainer(level).removeSubLevel(rocket, SubLevelRemovalReason.REMOVED);
        }
    }

    private CraftCrossingSmoke() {}
}
