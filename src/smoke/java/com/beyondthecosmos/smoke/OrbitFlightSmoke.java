package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.PackSkyLayer;
import com.beyondthecosmos.client.space.SpaceFrameCamera;
import com.beyondthecosmos.client.space.SpaceSunlight;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.fuel.EngineFeed;
import com.beyondthecosmos.fuel.Fuel;
import com.beyondthecosmos.fuel.FuelContent;
import com.beyondthecosmos.fuel.FuelSupply;
import com.beyondthecosmos.fuel.Propellant;
import com.beyondthecosmos.fuel.RocketTankBlockEntity;
import com.beyondthecosmos.fuel.TankGroup;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.Coupling;
import com.beyondthecosmos.rocketry.DecouplerBlock;
import com.beyondthecosmos.rocketry.RcsThrusterBlock;
import com.beyondthecosmos.rocketry.RcsThrusterBlockEntity;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.sable.CabinEyes;
import com.beyondthecosmos.space.sable.CraftAero;
import com.beyondthecosmos.space.sable.CraftCrossing;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import org.joml.Vector3f;

final class OrbitFlightSmoke {
    private static int step, ticks, shotSpace = -1, shotStaged = -1, shotOrbit = -1;
    private static boolean shotLiftoff, spaceShot, stagedShot, orbitShot;
    private static final List<String> FAILURES = new ArrayList<>();
    private static ArmorStand camera;
    private static boolean onDeck;
    private static Vec3 axis = new Vec3(0, 1, 0), sun = new Vec3(1, 0.3, 0.2);

    private static volatile boolean built, filled, fillAsked, assembled, flying, over;
    private static volatile String serverFailure, tanksSeen = "";
    private static volatile BlockPos rocketAt, panelAt;
    private static volatile UUID craftNow;
    private static volatile UUID network;
    private static volatile Vec3 pilotFeet, panelCentre, padCamera;
    private static volatile Set<UUID> before = Set.of();
    private static volatile double height;
    private static volatile long started = -1, liftoff = -1, crossed = -1, staged = -1, outOfAir = -1, cut = -1, circularizing = -1, orbited = -1;
    private static volatile String summary = "";
    private static volatile int crossWait = -1;
    private static final int MOST_CROSS_WAIT = 20;

    private enum Phase { GROUND, CLIMB, COAST, CIRCLE, ORBIT, DONE }
    private static Phase phase = Phase.GROUND;

    private static final double G = 11;
    private static final double TOP = 200, CROSS = 75, GAIN = 2;
    private static final double HIGHEST = 118_000, LOWEST = 108_000;
    private static final double FREE = 1.0E-5, THIN = 1.0E-4;
    private static final long LAUNCH_DAY_TIME = 0;
    private static final int LOWER_HYDROGEN = 44, LOWER_OXYGEN = 22, UPPER_HYDROGEN = 16, UPPER_OXYGEN = 8, MONO = 2;
    private static final int DECOUPLERS = 1 + LOWER_HYDROGEN + LOWER_OXYGEN, UPPER_ENGINES = DECOUPLERS + 1,
            UPPER_TANKS = UPPER_ENGINES + 1, MONO_AT = UPPER_TANKS + UPPER_HYDROGEN + UPPER_OXYGEN, CABIN = MONO_AT + MONO, TOP_LAYER = CABIN + 2;
    private static final double MIDDLE_BACK = CABIN - TOP_LAYER / 2.0, UPPER_MIDDLE_BACK = CABIN - (UPPER_ENGINES + TOP_LAYER) / 2.0;
    private static final int HOLD = 200, LONGEST = 15 * 60 * 20;

    static boolean walking() { return onDeck; }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (game.player == null || game.level == null) return false;
        if (serverFailure != null && step < 4) {
            fail(serverFailure);
            serverFailure = null;
            next("cleaning up after a failure");
            step = 4;
        }
        switch (step) {
            case 0 -> {
                if (ticks == 1 && !CosmosClientSmoke.worldChecked()) { ticks = 0; return false; }
                CosmosClientSmoke.require(ModList.get().isLoaded("sable"), "The orbit flight needs Sable (its crafts)");
                if (ticks == 10) {
                    Fuel.forced = true;
                    CosmosClientSmoke.server(OrbitFlightSmoke::build);
                }
                if (ticks >= 14 && built && !filled && !fillAsked) {
                    fillAsked = true;
                    CosmosClientSmoke.server(OrbitFlightSmoke::fill);
                }
                if (filled && !assembled && ticks % 10 == 0) CosmosClientSmoke.server(OrbitFlightSmoke::assemble);
                if (assembled && !onDeck) {
                    onDeck = true;
                    at(ticks);
                    CosmosClientSmoke.server(player -> board(player, pilotFeet, panelCentre));
                }
                if (onDeck && ticks == mark + 40) next("the rocket on its pad");
                CosmosClientSmoke.require(ticks < 1200, "The rocket was never built, filled and boarded (its tanks: " + tanksSeen + ")");
            }
            case 1 -> {
                groundCamera(game);
                if (ticks == 30) CosmosClientSmoke.capture("orbitflight-1-pad.png");
                if (ticks > 36 && !CosmosClientSmoke.capturing()) {
                    CosmosClientSmoke.server(OrbitFlightSmoke::start);
                    next("lift-off");
                }
            }
            case 2 -> {
                groundCamera(game);
                if (!shotLiftoff && liftoff >= 0 && height >= 30) {
                    shotLiftoff = true;
                    CosmosClientSmoke.capture("orbitflight-2-liftoff.png");
                }
                if (shotLiftoff && !CosmosClientSmoke.capturing()) next("the flight");
                CosmosClientSmoke.require(ticks < 1200, "The rocket never lifted off its pad (" + height + " blocks up)");
            }
            case 3 -> {
                chase(game, staged >= 0 ? 50 : 125, staged >= 0 ? 15 : 25);
                if (crossed >= 0 && shotSpace < 0 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) shotSpace = ticks + 200;
                if (staged >= 0 && shotStaged < 0) shotStaged = ticks + 30;
                if (orbited >= 0 && shotOrbit < 0) shotOrbit = ticks + 60;
                if (!CosmosClientSmoke.capturing()) {
                    if (!spaceShot && shotSpace >= 0 && ticks >= shotSpace) { spaceShot = true; CosmosClientSmoke.capture("orbitflight-4-space.png"); }
                    else if (!stagedShot && shotStaged >= 0 && ticks >= shotStaged) { stagedShot = true; CosmosClientSmoke.capture("orbitflight-3-staged.png"); }
                    else if (!orbitShot && shotOrbit >= 0 && ticks >= shotOrbit) { orbitShot = true; CosmosClientSmoke.capture("orbitflight-5-orbit.png"); }
                }
                if (over && orbitShot && !CosmosClientSmoke.capturing()) {
                    if (crossWait > MOST_CROSS_WAIT) fail("The rocket waited " + crossWait + " ticks at Earth's edge for its space, at most " + MOST_CROSS_WAIT);
                    say("the player in space at most %.1f blocks from their spot on the rocket (%d ticks looked at)", worstGap, gapsSeen);
                    if (gapsSeen < 100) fail("The player's game had the rocket in space for only " + gapsSeen + " ticks");
                    else if (worstGap > MOST_GAP) fail(String.format(Locale.ROOT, "The player was left behind by their rocket in space: %.1f blocks from their spot on it, at most %.1f", worstGap, MOST_GAP));
                    next("in orbit");
                }
                if (over && orbited < 0) { fail("The rocket never reached its orbit: " + summary); next("cleaning up"); }
                CosmosClientSmoke.require(ticks < LONGEST + 2400, "The flight never ended (" + summary + ")");
            }
            case 4 -> {
                if (ticks == 2) CosmosClientSmoke.server(OrbitFlightSmoke::cleanUp);
                if (ticks < 10) break;
                if (camera != null) game.setCameraEntity(game.player);
                camera = null;
                chaseOffset = null;
                craftNow = null;
                onDeck = false;
                Fuel.forced = null;
                say("%s", summary);
                System.out.println("COSMOS_SMOKE: orbit flight: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                CosmosClientSmoke.require(FAILURES.isEmpty(), "Orbit flight: " + String.join("; ", FAILURES));
                return true;
            }
            default -> { return true; }
        }
        return false;
    }
    private static int mark;
    private static void at(int tick) { mark = tick; }

    private static void groundCamera(Minecraft game) {
        chaseOffset = null;
        Vec3 from = padCamera;
        if (from == null) return;
        Vec3 middle = middle(game, MIDDLE_BACK, true);
        look(game, from, from, middle);
    }
    private static void chase(Minecraft game, double distance, double lift) {
        double back = staged >= 0 ? UPPER_MIDDLE_BACK : MIDDLE_BACK;
        chaseBack = back;
        Vec3 now = middle(game, back, true), before = middle(game, back, false);
        double time = game.level.getGameTime();
        Vec3 up = new Vec3(0, 1, 0);
        if (game.level.dimension().equals(CelestialBodies.SPACE)) {
            up = SpaceFrame.toTrue(now, time).subtract(CelestialBodies.EARTH.center(time)).normalize();
            sun = sunWay(game);
        }
        Vec3 side = sun.subtract(axis.scale(sun.dot(axis)));
        if (side.lengthSqr() < 1.0E-4) side = up.cross(axis);
        if (side.lengthSqr() < 1.0E-4) side = new Vec3(1, 0, 0).cross(axis);
        side = side.normalize();
        Vec3 offset = side.scale(distance).add(up.scale(lift));
        chaseOffset = offset;
        look(game, now.add(offset), before.add(offset), now);
        traceCrew(game);
    }
    private static volatile Vec3 chaseOffset;
    private static volatile double chaseBack;

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class OnFrame {
        @SubscribeEvent static void frame(RenderFrameEvent.Pre event) {
            var game = Minecraft.getInstance();
            ArmorStand eye = camera;
            Vec3 offset = chaseOffset;
            BlockPos at = panelAt;
            if (eye == null || offset == null || at == null || game.player == null || game.getCameraEntity() != eye) return;
            ClientSubLevel craft = rocket(game);
            if (craft == null) return;
            float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            var m = craft.renderPose(partial).transformPosition(new Vector3d(at.getX() + 0.5, at.getY() - chaseBack, at.getZ() + 1.5));
            Vec3 middle = new Vec3(m.x, m.y, m.z), from = middle.add(offset);
            place(eye, from, from, middle);
        }
        @SubscribeEvent(priority = EventPriority.LOWEST)
        static void angles(ViewportEvent.ComputeCameraAngles event) {
            var game = Minecraft.getInstance();
            ArmorStand eye = camera;
            if (eye == null || game.level == null || game.getCameraEntity() != eye || !game.level.dimension().equals(CelestialBodies.SPACE)) return;
            float yaw = eye.getYRot(), pitch = eye.getXRot();
            event.setYaw(yaw);
            event.setPitch(pitch);
            event.setRoll(SpaceFrameCamera.rollAt(eye.getEyePosition(), game.level.getGameTime() + event.getPartialTick(), yaw, pitch));
        }
    }
    private static Vec3 middle(Minecraft game, double back, boolean newest) {
        ClientSubLevel craft = rocket(game);
        BlockPos at = panelAt;
        if (craft != null && at != null) {
            var pose = newest ? craft.logicalPose() : craft.lastPose();
            var up = pose.orientation().transform(new Vector3d(0, 1, 0));
            if (newest) axis = new Vec3(up.x, up.y, up.z).normalize();
            var m = pose.transformPosition(new Vector3d(at.getX() + 0.5, at.getY() - back, at.getZ() + 1.5));
            return new Vec3(m.x, m.y, m.z);
        }
        var player = game.player;
        return (newest ? player.position() : new Vec3(player.xo, player.yo, player.zo)).subtract(axis.scale(back));
    }
    @Nullable private static ClientSubLevel rocket(Minecraft game) {
        UUID id = craftNow;
        var crafts = id == null || game.level == null ? null : SubLevelContainer.getContainer(game.level);
        return crafts != null && crafts.getSubLevel(id) instanceof ClientSubLevel on ? on : null;
    }
    private static int sinceCrossing = -1;
    private static double worstGap;
    private static int gapsSeen;
    private static final int SETTLE = 20;
    private static final double MOST_GAP = 1.5;
    private static void traceCrew(Minecraft game) {
        if (crossed < 0) return;
        sinceCrossing++;
        var player = game.player;
        UUID id = craftNow;
        ClientSubLevel craft = rocket(game);
        BlockPos at = panelAt;
        double gap = Double.NaN;
        String speed = "-";
        if (craft != null && at != null) {
            var spot = CabinEyes.place(player, craft.logicalPose(), new Vector3d(at.getX() + 0.5, at.getY(), at.getZ() + 1.5));
            gap = player.position().distanceTo(new Vec3(spot.x, spot.y, spot.z));
            var a = craft.logicalPose().position();
            var b = craft.lastPose().position();
            speed = String.format(Locale.ROOT, "%.0f", new Vec3(a.x() - b.x(), a.y() - b.y(), a.z() - b.z()).length() * 20);
        }
        if (sinceCrossing >= SETTLE && !over && game.level.dimension().equals(CelestialBodies.SPACE) && !Double.isNaN(gap)) {
            worstGap = Math.max(worstGap, gap);
            gapsSeen++;
        }
        if (!(sinceCrossing < 6 || sinceCrossing < 200 && sinceCrossing % 20 == 0 || sinceCrossing % 400 == 0)) return;
        if (sinceCrossing == 0) say("the crew's spot at the crossing: %s; the panel at %s", CraftCrossing.spotRead, at);
        var byPlot = at == null ? null : SableCompanion.INSTANCE.getContainingClient(at);
        UUID frozen = ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel();
        Vec3 held = SableCrew.heldSpot();
        String spot = held == null || at == null ? "-" : String.format(Locale.ROOT, "%.2f %.2f %.2f off the panel's spot; %s under, %s at the feet, %s at the head",
                held.x - (at.getX() + 0.5), held.y - at.getY(), held.z - (at.getZ() + 1.5), blockAt(game, held.add(0, -0.5, 0)), blockAt(game, held.add(0, 0.1, 0)), blockAt(game, held.add(0, 1.6, 0)));
        say("the crew %d ticks after the crossing: the rocket %s in their game, the player %s blocks from their spot on it; it going %s b/s, the player %.0f; the craft at its panel's block: %s; Sable holding them: %s; the deck: %s (holding them to %s, %s); aboard %s; flying %s, seated %s",
                sinceCrossing, craft == null ? "NOT" : "drawn", Double.isNaN(gap) ? "-" : String.format(Locale.ROOT, "%.1f", gap), speed,
                player.position().distanceTo(new Vec3(player.xo, player.yo, player.zo)) * 20,
                byPlot == null ? "none" : byPlot.getUniqueId().equals(id) ? "the rocket" : "ANOTHER craft", which(frozen, id), SableCrew.why,
                which(SableCrew.heldCraft(), id), spot, which(SableCrew.craftAboard(player), id), player.getAbilities().flying, player.isPassenger());
    }
    private static String blockAt(Minecraft game, Vec3 at) {
        var state = game.level.getBlockState(BlockPos.containing(at));
        return state.isAir() ? "air" : BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    }
    private static String which(@Nullable UUID craft, @Nullable UUID rocket) {
        return craft == null ? "none" : craft.equals(rocket) ? "the rocket" : "another craft";
    }
    private static void look(Minecraft game, Vec3 from, Vec3 before, Vec3 target) {
        if (camera == null || camera.level() != game.level) {
            camera = new ArmorStand(EntityType.ARMOR_STAND, game.level);
            camera.setInvisible(true);
            camera.setNoGravity(true);
        }
        place(camera, from, before, target);
        game.setCameraEntity(camera);
    }
    private static void place(ArmorStand eye, Vec3 from, Vec3 before, Vec3 target) {
        Vec3 d = target.subtract(from).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(d.y, -1, 1)));
        double height = eye.getEyeHeight();
        eye.moveTo(from.x, from.y - height, from.z, yaw, pitch);
        eye.xo = eye.xOld = before.x;
        eye.yo = eye.yOld = before.y - height;
        eye.zo = eye.zOld = before.z;
        eye.yRotO = yaw;
        eye.xRotO = pitch;
        eye.setYHeadRot(yaw);
    }
    private static Vec3 sunWay(Minecraft game) {
        if (SpaceSunlight.on()) {
            var s = SpaceSunlight.sun();
            return new Vec3(s.x, s.y, s.z);
        }
        double time = game.level.getGameTime();
        Vec3 eye = SpaceFrame.toTrue(game.player.position(), time);
        return CosmosClientSmoke.nightSunAt(PackSkyLayer.edition(), time, game.level.getDayTime(), eye);
    }

    private static void build(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        level.setDayTime(LAUNCH_DAY_TIME);
        player.server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(true, player.server);
        level.setWeatherParameters(6000, 0, false, false);
        before = ids(player.server);
        BlockPos r = player.blockPosition().offset(11, 0, -1);
        rocketAt = r;
        for (int x = -7; x <= 9; x++) for (int z = -7; z <= 9; z++) {
            for (int y = 0; y <= TOP_LAYER + 8; y++) level.setBlock(r.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(r.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        BlockPos panel = r.offset(1, CABIN, 0);
        level.setBlockAndUpdate(panel, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.SOUTH));
        network = ((ControlPanelBlockEntity) level.getBlockEntity(panel)).network();
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            if (!(x == 1 && z == 1) && !(x == 1 && z == 0)) level.setBlockAndUpdate(r.offset(x, CABIN, z), Blocks.GLASS.defaultBlockState());
            if (!(x == 1 && z == 1)) level.setBlockAndUpdate(r.offset(x, CABIN + 1, z), Blocks.GLASS.defaultBlockState());
            level.setBlockAndUpdate(r.offset(x, TOP_LAYER, z), Blocks.GLASS.defaultBlockState());
        }
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            thruster(level, r.offset(x, 0, z));
            level.setBlockAndUpdate(r.offset(x, DECOUPLERS, z), RocketryContent.STACK_DECOUPLER.get().defaultBlockState().setValue(DecouplerBlock.FACING, Direction.UP));
        }
        for (BlockPos side : new BlockPos[] {r.offset(1, 0, -1), r.offset(1, 0, 3), r.offset(-1, 0, 1), r.offset(3, 0, 1)}) thruster(level, side);
        tanks(level, r, 1, LOWER_HYDROGEN, Propellant.HYDROGEN);
        tanks(level, r, 1 + LOWER_HYDROGEN, LOWER_OXYGEN, Propellant.OXYGEN);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            if (x != 1 && z != 1) thruster(level, r.offset(x, UPPER_ENGINES, z));
            else level.setBlockAndUpdate(r.offset(x, UPPER_ENGINES, z), Blocks.OAK_PLANKS.defaultBlockState());
        }
        tanks(level, r, UPPER_TANKS, UPPER_HYDROGEN, Propellant.HYDROGEN);
        tanks(level, r, UPPER_TANKS + UPPER_HYDROGEN, UPPER_OXYGEN, Propellant.OXYGEN);
        tanks(level, r, MONO_AT, MONO, Propellant.MONOPROPELLANT);
        for (int y : new int[] {1, 2, UPPER_TANKS, UPPER_TANKS + 1, CABIN - 3, CABIN - 2, CABIN - 1}) {
            rcs(level, r.offset(1, y, -1), Direction.NORTH);
            rcs(level, r.offset(1, y, 3), Direction.SOUTH);
            rcs(level, r.offset(-1, y, 1), Direction.WEST);
            rcs(level, r.offset(3, y, 1), Direction.EAST);
        }
        pilotFeet = new Vec3(r.getX() + 1.5, r.getY() + CABIN, r.getZ() + 1.5);
        panelCentre = Vec3.atCenterOf(panel);
        int cx = r.getX() - 45, cz = r.getZ() + 80;
        double ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, cx, cz);
        padCamera = new Vec3(cx + 0.5, Math.max(r.getY() + 35, ground + 4), cz + 0.5);
        say("the rocket built at %s (its network %s), %d blocks high; day time %d, the day clock running", r.toShortString(), network, TOP_LAYER + 1, LAUNCH_DAY_TIME);
        built = true;
    }
    private static void thruster(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, RocketryContent.HEAVY_THRUSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING, Direction.DOWN));
        ((ThrusterBlockEntity) level.getBlockEntity(pos)).pair(network);
    }
    private static void rcs(ServerLevel level, BlockPos pos, Direction facing) {
        level.setBlockAndUpdate(pos, RocketryContent.RCS_THRUSTER.get().defaultBlockState().setValue(RcsThrusterBlock.FACING, facing));
        ((RcsThrusterBlockEntity) level.getBlockEntity(pos)).pair(network);
    }
    private static void tanks(ServerLevel level, BlockPos r, int y, int high, Propellant kind) {
        var state = FuelContent.tankFor(kind).defaultBlockState();
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) for (int k = 0; k < high; k++) level.setBlock(r.offset(x, y + k, z), state, Block.UPDATE_ALL);
    }
    private static final int[][] GROUPS = {{1, TankGroup.MOST_HIGH}, {1 + TankGroup.MOST_HIGH, LOWER_HYDROGEN - TankGroup.MOST_HIGH}, {1 + LOWER_HYDROGEN, LOWER_OXYGEN},
            {UPPER_TANKS, UPPER_HYDROGEN}, {UPPER_TANKS + UPPER_HYDROGEN, UPPER_OXYGEN}, {MONO_AT, MONO}};
    private static void fill(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        StringBuilder seen = new StringBuilder();
        boolean all = true;
        for (int[] group : GROUPS) {
            if (!(level.getBlockEntity(rocketAt.offset(0, group[0], 0)) instanceof RocketTankBlockEntity block)) { serverFailure = "No tank block at height " + group[0]; return; }
            String shape = block.group().shape();
            seen.append(seen.isEmpty() ? "" : ", ").append(shape);
            if (!shape.equals("3×3×" + group[1])) all = false;
        }
        tanksSeen = seen.toString();
        if (!all) { fillAsked = false; return; }
        seen.setLength(0);
        for (int[] group : GROUPS) {
            var tank = ((RocketTankBlockEntity) level.getBlockEntity(rocketAt.offset(0, group[0], 0))).group();
            tank.fill(tank.capacity(), true);
            seen.append(seen.isEmpty() ? "" : ", ").append(tank.propellant().name().toLowerCase(Locale.ROOT)).append(' ').append(tank.shape()).append(' ').append(tank.amount());
        }
        tanksSeen = seen.toString();
        say("the tanks filled: %s", tanksSeen);
        filled = true;
    }
    private static void assemble(ServerPlayer player) {
        if (assembled) return;
        ServerLevel level = player.serverLevel();
        Set<UUID> was = ids(player.server);
        BlockPos from = rocketAt.offset(-1, 0, -1), to = rocketAt.offset(3, TOP_LAYER, 3);
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ()));
        for (var craft : crafts(level))
            if (!was.contains(craft.getUniqueId())) {
                var mass = craft.getMassTracker();
                say("the rocket made craft %s, its mass %.1f", craft.getUniqueId(), mass == null ? Double.NaN : mass.getMass());
                assembled = true;
                return;
            }
    }
    private static void board(ServerPlayer player, Vec3 feet, Vec3 target) {
        var panel = RocketNetworks.panel(player.level(), network);
        if (panel == null || !(SableCompanion.INSTANCE.getContaining(panel) instanceof ServerSubLevel craft)) { serverFailure = "The rocket to board was not there"; return; }
        Vec3 d = target.subtract(feet.add(0, player.getEyeHeight(), 0)).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(d.y));
        player.connection.teleport(feet.x, feet.y, feet.z, yaw, pitch);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        var spot = craft.logicalPose().transformPositionInverse(new Vector3d(feet.x, feet.y, feet.z));
        ((PlayerFreezeExtension) player).sable$freezeTo(craft.getUniqueId(), spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft.getUniqueId(), spot)));
    }
    private static void start(ServerPlayer player) {
        started = player.server.getTickCount();
        phase = Phase.GROUND;
        flying = true;
        say("ignition");
    }
    private static void cleanUp(ServerPlayer player) {
        flying = false;
        int removed = 0;
        for (ServerLevel level : List.of(player.server.overworld(), player.server.getLevel(CelestialBodies.SPACE))) {
            if (level == null) continue;
            var container = SubLevelContainer.getContainer(level);
            for (var craft : crafts(level))
                if (!before.contains(craft.getUniqueId())) {
                    container.removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
                    removed++;
                }
        }
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, player.server);
        say("cleaned up: %d crafts removed, the day clock stopped again", removed);
    }
    private static List<ServerSubLevel> crafts(ServerLevel level) {
        List<ServerSubLevel> all = new ArrayList<>();
        var container = SubLevelContainer.getContainer(level);
        if (container != null) for (var sub : container.getAllSubLevels()) if (sub instanceof ServerSubLevel craft && !craft.isRemoved()) all.add(craft);
        return all;
    }
    private static Set<UUID> ids(MinecraftServer server) {
        Set<UUID> all = new HashSet<>();
        for (ServerLevel level : List.of(server.overworld(), server.getLevel(CelestialBodies.SPACE))) if (level != null) for (var craft : crafts(level)) all.add(craft.getUniqueId());
        return all;
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class OnServer {
        @SubscribeEvent static void tick(ServerTickEvent.Post event) {
            if (!flying) return;
            try {
                fly(event.getServer());
            } catch (RuntimeException e) {
                serverFailure = "The autopilot failed: " + e;
                flying = false;
                BeyondTheCosmos.LOGGER.error("Orbit flight autopilot", e);
            }
        }
    }

    private static int lost;
    private static double startY = Double.NaN, groundSpeed, deltaV, mostDrag, mostFlux, hottest, mostDragAt, mostHeatAt;
    private static long stagedAt = -1, holdFrom = -1, lastSecond;
    private static Vec3 velocityThen;
    private static final Vector3d EXPECTED = new Vector3d();
    private static int counted;
    private static boolean wasInSpace;

    private static void fly(MinecraftServer server) {
        long now = server.getTickCount();
        ServerLevel space = server.getLevel(CelestialBodies.SPACE), ground = server.overworld();
        ServerLevel level = null;
        ControlPanelBlockEntity panel = null;
        for (ServerLevel each : new ServerLevel[] {space, ground}) {
            var found = each == null ? null : RocketNetworks.panel(each, network);
            if (found != null && !found.isRemoved()) { level = each; panel = found; break; }
        }
        ServerSubLevel craft = panel == null ? null : SableCompanion.INSTANCE.getContaining(panel) instanceof ServerSubLevel on && !on.isRemoved() ? on : null;
        if (craft == null) {
            if (++lost > 200) stop("The rocket's control panel was lost for ten seconds");
            return;
        }
        lost = 0;
        panelAt = panel.getBlockPos();
        craftNow = craft.getUniqueId();
        var mass = craft.getMassTracker();
        if (mass == null || mass.isInvalid()) return;
        double m = mass.getMass();
        var pose = craft.logicalPose();
        Vector3d centre = pose.transformPosition(new Vector3d(mass.getCenterOfMass()));
        var handle = RigidBodyHandle.of(craft);
        Vector3d v = handle != null && handle.isValid() ? handle.getLinearVelocity(new Vector3d()) : new Vector3d(craft.latestLinearVelocity);
        Vector3f noseOwn = panel.nose();
        Vector3d nose = pose.orientation().transform(new Vector3d(noseOwn.x, noseOwn.y, noseOwn.z));
        double thrust = 0, most = 0, flow = 0;
        for (ThrusterBlockEntity engine : RocketNetworks.thrustersOn(level, network)) {
            if (SableCompanion.INSTANCE.getContaining(engine) != craft) continue;
            thrust += engine.thrust();
            if (!engine.feed().waiting() && !engine.feed().dry()) {
                most += engine.maxThrust();
                flow += engine.maxThrust() / EngineFeed.exhaustSpeed(engine.getBlockState().getBlock()) * Fuel.use();
            }
        }
        double full = most / m, exhaust = flow > 0 ? most / flow : EngineFeed.HEAVY_EXHAUST;
        deltaV += thrust / m / 20;
        boolean inSpace = level == space;
        long since = liftoff < 0 ? 0 : now - liftoff;
        if (liftoff >= 0 && since > LONGEST) { stop("No orbit " + LONGEST / 20 + " s after lift-off"); return; }
        if (panel.dryEngines() > 0 && stagedAt < 0 && phase != Phase.ORBIT && phase != Phase.DONE) {
            var said = Coupling.stage(panel);
            stagedAt = now;
            staged = now;
            say("T+%.1f s: staged (%s): %d engines out, the mass %.1f, %.0f blocks a second used so far", since / 20.0, said.getString(), panel.dryEngines(), m, deltaV);
        }
        Vec3 velocity, gravity, place;
        double density, h;
        if (!inSpace) {
            if (crossed >= 0) { stop("Fell back into Earth's world after crossing into space"); return; }
            double y = pose.position().y();
            if (Double.isNaN(startY)) startY = y;
            double exit = CelestialBodies.EARTH.exitAltitude();
            double braking = Math.sqrt(CROSS * CROSS + 2 * G * Math.max(0, exit - y));
            double want = Math.min(TOP, braking), ahead = braking < TOP ? -G : 0;
            float throttle = full > 0 ? (float) Mth.clamp((G + ahead + GAIN * (want - v.y)) / full, 0, 1) : 1;
            panel.setRcs(true, 0);
            panel.setHold(true, ControlPanelBlockEntity.HOLD_MANEUVER, new Vector3d(0, 1, 0));
            panel.setControls(throttle, true);
            if (liftoff < 0 && y > startY + 1) { liftoff = now; say("lift-off %.1f s after ignition", (now - started) / 20.0); }
            height = y - startY;
            groundSpeed = v.length();
            velocity = new Vec3(v.x, v.y, v.z);
            gravity = new Vec3(0, -G, 0);
            place = new Vec3(centre.x, centre.y, centre.z);
            density = Atmosphere.groundDensity(Atmosphere.EARTH, y);
            h = y;
        } else {
            double time = level.getGameTime();
            Vec3 local = new Vec3(centre.x, centre.y, centre.z);
            var slot = SpaceFrame.at(local);
            Vec3 at = slot.toTrue(local, time), truly = slot.trueVelocity(new Vec3(v.x, v.y, v.z), time);
            var ruler = Gravity.ruler(at, time);
            Vec3 r = at.subtract(ruler.center()), u = truly.subtract(ruler.velocity().scale(20));
            double mu = ruler.mu(), rr = r.length();
            h = CelestialBodies.EARTH.distanceToSurface(at, time);
            double ground0 = rr - h;
            Vec3 up = r.scale(1 / rr);
            double vr = u.dot(up);
            Vec3 across = u.subtract(up.scale(vr));
            double hm = r.cross(u).length(), energy = u.lengthSqr() / 2 - mu / rr;
            double e = Math.sqrt(Math.max(0, 1 + 2 * energy * hm * hm / (mu * mu)));
            double highest = energy < 0 ? -mu / (2 * energy) * (1 + e) - ground0 : Double.POSITIVE_INFINITY;
            double lowest = hm * hm / mu / (1 + e) - ground0;
            density = Atmosphere.spaceDensity(Atmosphere.EARTH, h);
            Vec3 wind = CelestialBodies.EARTH.pointVelocity(at, time).scale(20), airflow = truly.subtract(wind);
            if (!wasInSpace) {
                wasInSpace = true;
                crossed = now;
                phase = Phase.CLIMB;
                crossWait = CraftCrossing.lastCrossingWait;
                say("T+%.1f s: crossed into space %.0f blocks over the ground: %.1f blocks a second in Earth's world, %.1f in space (%.1f up, %.1f across, Earth's turning %.1f of it); the air %.2e; it waited %d ticks at the edge for its space",
                        since / 20.0, h, groundSpeed, u.length(), vr, across.length(), wind.length(), density, crossWait);
            }
            if (outOfAir < 0 && density < THIN) outOfAir = now;
            Vec3 east = across.length() > 50 ? across.normalize() : wind;
            east = east.subtract(up.scale(east.dot(up)));
            east = east.lengthSqr() < 1.0E-12 ? up.cross(new Vec3(0, 1, 0)).normalize() : east.normalize();
            Vec3 aim;
            float throttle;
            double a = -mu / (2 * energy), n = energy < 0 ? Math.sqrt(mu / (a * a * a)) : 0, toHighest = Double.POSITIVE_INFINITY;
            if (energy < 0 && e > 1.0E-6) {
                double big = Math.acos(Mth.clamp((1 - rr / a) / e, -1, 1));
                if (vr < 0) big = 2 * Math.PI - big;
                double mean = big - e * Math.sin(big);
                toHighest = (Math.PI - mean) / n;
                if (toHighest < 0) toHighest += 2 * Math.PI / n;
            }
            double ra = highest + ground0, circle = Double.isFinite(ra) ? Math.sqrt(mu / ra) - hm / ra : Double.NaN;
            double burn = full > 0 ? exhaust / full * (1 - Math.exp(-circle / exhaust)) : Double.POSITIVE_INFINITY;
            Vec3 round = east.scale(Math.sqrt(mu / rr)).subtract(u);
            Vec3 roundWay = round.lengthSqr() > 1 ? round.normalize() : east;
            switch (phase) {
                case CLIMB -> {
                    aim = density > FREE && airflow.lengthSqr() > 1 ? airflow.normalize() : u.normalize();
                    throttle = highest < HIGHEST ? 1 : 0;
                    if (highest >= HIGHEST && density <= FREE) {
                        phase = Phase.COAST;
                        cut = now;
                        say("T+%.1f s: cut at %.0f up, %.0f blocks a second (%.0f up): the orbit %.0f by %.0f over the ground; %.0f s to its highest",
                                since / 20.0, h, u.length(), vr, highest, lowest, toHighest);
                    }
                }
                case COAST -> {
                    aim = roundWay;
                    throttle = 0;
                    if (vr > 0 && highest < HIGHEST - 3000) { phase = Phase.CLIMB; say("T+%.1f s: the orbit sank to %.0f: climbing again", since / 20.0, highest); }
                    else if (toHighest <= burn / 2) {
                        phase = Phase.CIRCLE;
                        circularizing = now;
                        say("T+%.1f s: the burn at the top begun at %.0f up, %.0f s from the highest point, %.1f blocks a second needed (%.0f s)", since / 20.0, h, toHighest, circle, burn);
                    }
                }
                case CIRCLE -> {
                    aim = roundWay;
                    throttle = 1;
                    if (lowest >= LOWEST) {
                        phase = Phase.ORBIT;
                        orbited = now;
                        holdFrom = now;
                        say("T+%.1f s: IN ORBIT: %.0f by %.0f over the ground, %.0f blocks a second; %.0f blocks a second used in all", since / 20.0, highest, lowest, u.length(), deltaV);
                    }
                }
                default -> {
                    aim = u.normalize();
                    throttle = 0;
                    if (phase == Phase.ORBIT && now - holdFrom >= HOLD) {
                        phase = Phase.DONE;
                        finish(server, panel, craft, m, highest, lowest, h, u.length());
                    }
                }
            }
            panel.setRcs(true, 0);
            panel.setHold(true, ControlPanelBlockEntity.HOLD_MANEUVER, new Vector3d(aim.x, aim.y, aim.z));
            panel.setControls(throttle, phase != Phase.ORBIT && phase != Phase.DONE);
            if (phase != Phase.ORBIT && phase != Phase.DONE && stagedAt >= 0 && panel.dryEngines() > 0 && now - stagedAt > 60)
                stop(String.format(Locale.ROOT, "Out of fuel short of orbit: %.0f by %.0f over the ground at %.0f up, %.0f blocks a second used", highest, lowest, h, deltaV));
            if (phase == Phase.CLIMB && vr < 0 && highest < LOWEST && now - crossed > 100)
                stop(String.format(Locale.ROOT, "Falling back to Earth at %.0f up (%.0f blocks a second down)", h, -vr));
            height = h;
            velocity = u;
            gravity = up.scale(-mu / (rr * rr));
            place = at;
            if (now - lastSecond >= 20) {
                double off = Math.toDegrees(Math.acos(Mth.clamp(nose.x * aim.x + nose.y * aim.y + nose.z * aim.z, -1, 1)));
                say("T+%5.1f s %s: %7.0f up, %6.0f b/s (%5.0f up, %5.0f across), the orbit %8.0f by %8.0f; mass %.1f, throttle %.2f (%.1f b/s2 full), nose %.1f deg off its aim; air %.2e",
                        since / 20.0, phase, h, u.length(), vr, across.length(), highest, lowest, m, panel.throttle(), full, off, density);
            }
        }
        EXPECTED.add(nose.x * thrust / m + gravity.x, nose.y * thrust / m + gravity.y, nose.z * thrust / m + gravity.z);
        counted++;
        if (now - lastSecond >= 20) {
            if (velocityThen != null && inSpace == wasInSpaceThen && counted > 0) {
                Vec3 had = velocity.subtract(velocityThen).scale(20.0 / counted);
                Vec3 expected = new Vec3(EXPECTED.x / counted, EXPECTED.y / counted, EXPECTED.z / counted);
                Vec3 way = velocity.lengthSqr() > 1 ? velocity.normalize() : new Vec3(0, 1, 0);
                double drag = expected.subtract(had).dot(way);
                double flux = CraftAero.flux(craft.getUniqueId()), hot = 0;
                for (double kelvin : CraftAero.temperatures(craft.getUniqueId()).values()) hot = Math.max(hot, kelvin);
                if (drag > mostDrag) { mostDrag = drag; mostDragAt = h; }
                if (hot > hottest) { hottest = hot; mostHeatAt = h; }
                mostFlux = Math.max(mostFlux, flux);
                if (!inSpace) say("T+%5.1f s ground: %6.0f up, %6.1f b/s up, throttle %.2f (%.1f b/s2 full), mass %.1f; drag %.2f b/s2 (air %.3f); heat %.0f K/s, hottest block %.0f K",
                        since / 20.0, height, velocity.y, panel.throttle(), full, m, drag, density, flux, hot);
                else if (drag > 0.05 || hot > 0) say("        drag %.2f b/s2, heat %.0f K/s, hottest block %.0f K", drag, flux, hot);
            }
            velocityThen = velocity;
            wasInSpaceThen = inSpace;
            EXPECTED.zero();
            counted = 0;
            lastSecond = now;
        }
    }
    private static boolean wasInSpaceThen;

    private static void finish(MinecraftServer server, ControlPanelBlockEntity panel, ServerSubLevel craft, double m, double highest, double lowest, double h, double speed) {
        long hydrogen = 0, oxygen = 0, mono = 0;
        var seen = Collections.newSetFromMap(new IdentityHashMap<FuelSupply, Boolean>());
        for (ThrusterBlockEntity engine : RocketNetworks.thrustersOn(panel.getLevel(), network)) {
            if (SableCompanion.INSTANCE.getContaining(engine) != craft) continue;
            var found = engine.feed().found();
            if (found != null && seen.add(found.supply())) { hydrogen += found.supply().amount(Propellant.HYDROGEN); oxygen += found.supply().amount(Propellant.OXYGEN); }
        }
        var monoSeen = Collections.newSetFromMap(new IdentityHashMap<FuelSupply, Boolean>());
        for (RcsThrusterBlockEntity rcs : RocketNetworks.rcsOn(panel.getLevel(), network)) {
            if (SableCompanion.INSTANCE.getContaining(rcs) != craft) continue;
            var found = rcs.feed().found();
            if (found != null && monoSeen.add(found.supply())) mono += found.supply().amount(Propellant.MONOPROPELLANT);
        }
        summary = String.format(Locale.ROOT, "lift-off %.1f s after ignition; crossed into space at T+%.1f s; staged at T+%.1f s; out of the air (%.0e) at T+%.1f s; "
                        + "engines cut at T+%.1f s; the burn at the top from T+%.1f s; IN ORBIT at T+%.1f s (%.1f minutes), %.0f by %.0f over the ground, %.0f blocks a second; "
                        + "%.0f blocks a second of push used; left: %d mB hydrogen, %d mB oxygen, %d mB monopropellant, mass %.1f; the most drag %.2f b/s2 (at %.0f up), "
                        + "the most heat %.0f K/s, the hottest block %.0f K (at %.0f up)",
                (liftoff - started) / 20.0, t(crossed), t(staged), THIN, t(outOfAir), t(cut), t(circularizing), t(orbited), t(orbited) / 60, highest, lowest, speed, deltaV,
                hydrogen, oxygen, mono, m, mostDrag, mostDragAt, mostFlux, hottest, mostHeatAt);
        say("%s", summary);
        over = true;
        flying = false;
    }
    private static double t(long when) { return when < 0 || liftoff < 0 ? Double.NaN : (when - liftoff) / 20.0; }
    private static void stop(String why) {
        summary = why + String.format(Locale.ROOT, " (lift-off %s, crossed T+%.1f s, staged T+%.1f s, cut T+%.1f s; the most drag %.2f b/s2, the hottest block %.0f K)",
                liftoff < 0 ? "never" : "done", t(crossed), t(staged), t(cut), mostDrag, hottest);
        serverFailure = summary;
        over = true;
        flying = false;
    }

    private static void say(String format, Object... values) { System.out.println("COSMOS_SMOKE: orbit flight: " + String.format(Locale.ROOT, format, values)); }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: orbit flight FAILURE: " + what);
    }
    private static void next(String what) {
        step++;
        ticks = 0;
        System.out.println("COSMOS_SMOKE: orbit flight step " + step + ": " + what);
    }
    private OrbitFlightSmoke() {}
}
