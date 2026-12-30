package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.rocketry.ParachuteRenderer;
import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.rocketry.RocketHud;
import com.beyondthecosmos.client.rocketry.sable.SableCraftView;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.ParachuteBlock;
import com.beyondthecosmos.rocketry.ParachuteBlockEntity;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.space.sable.CraftTracking;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Parachutes in a real game. */
final class ParachuteSmoke {
    private static int step, ticks, drogueShot, mainShot, landedShot;
    private static BlockPos floor;
    private static volatile UUID craft, network;
    private static volatile BlockPos panelAt;
    private static Vector3d spot;
    private static volatile int ground;
    private static ArmorStand camera;
    private static String[] wordsWithDrogue, wordsAtEnd;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        switch (step) {
            case 0 -> {
                if (ticks == 1 && !CosmosClientSmoke.worldChecked()) { ticks = 0; return false; }
                CosmosClientSmoke.require(ModList.get().isLoaded("sable"), "The parachute test needs Sable (its crafts)");
                if (!onGround) {
                    if (ticks == 10) CosmosClientSmoke.server(ParachuteSmoke::standOne);
                    if (ticks == 130) CosmosClientSmoke.capture("parachute-0-on-the-ground.png");
                    if (ticks >= 140 && !CosmosClientSmoke.capturing()) {
                        int light = ParachuteRenderer.lastLight(), sky = LightTexture.sky(light);
                        System.out.println("COSMOS_SMOKE: parachute: limp on the ground, " + ParachuteRenderer.drawn() + " drawn, by a sky light of " + sky + " and a block light of "
                                + LightTexture.block(light));
                        CosmosClientSmoke.require(ParachuteRenderer.drawn() > 20, "The chute on the ground must be drawn: " + ParachuteRenderer.drawn());
                        CosmosClientSmoke.require(sky >= 12, "A chute limp on the ground under the open sky must be lit by it, not black: sky light " + sky);
                        CosmosClientSmoke.server(player -> { for (int dy = 0; dy <= 4; dy++) player.serverLevel().removeBlock(standing.below(dy), false); });
                        onGround = true;
                        ticks = 1;
                    }
                    return false;
                }
                if (ticks == 10) CosmosClientSmoke.server(ParachuteSmoke::build);
                if (ticks == 60) CosmosClientSmoke.server(ParachuteSmoke::moveUp);
                if (ticks == 66) CosmosClientSmoke.server(ParachuteSmoke::board);
                if (ticks == 74) CosmosClientSmoke.server(ParachuteSmoke::takeControls);
                if (ticks > 80 && RocketControlClient.panel() != null) next();
                CosmosClientSmoke.require(ticks < 400, "The player never got to the capsule's controls high over the sea");
            }
            case 1 -> {
                if (ticks == 2) CosmosClientSmoke.server(ParachuteSmoke::sendDown);
                RocketControlClient.CHUTES.setDown(ticks >= 6 && ticks <= 7);
                if (ticks == 20) {
                    CosmosClientSmoke.require(OnServer.armedAt > 0, "P must arm the capsule's chutes");
                    next();
                }
            }
            case 2 -> {
                if (OnServer.drogueAt > 0 && drogueShot == 0 && ticks > 24 && !CosmosClientSmoke.capturing()) {
                    drogueShot = ticks;
                    game.options.hideGui = true;
                }
                if (drogueShot > 0) {
                    int since = ticks - drogueShot;
                    if (since <= 6) chase(game, new Vec3(13, 3, 10), new Vec3(0, 6, 0));
                    if (since == 4) CosmosClientSmoke.capture("parachute-1-drogue.png");
                    if (since == 12) {
                        game.setCameraEntity(game.player);
                        game.options.hideGui = false;
                        wordsWithDrogue = RocketHud.chuteWords();
                    }
                    if (since == 16) CosmosClientSmoke.captureWithGui("parachute-2-instruments-drogue.png");
                    if (since >= 24 && !CosmosClientSmoke.capturing()) next();
                }
                CosmosClientSmoke.require(ticks < 200, "The capsule's drogue never opened (server: drogue " + OnServer.drogueAt + ")");
            }
            case 3 -> {
                if (OnServer.mainAt > 0 && mainShot == 0 && !CosmosClientSmoke.capturing()) {
                    mainShot = ticks;
                    game.options.hideGui = true;
                }
                if (mainShot > 0) {
                    int since = ticks - mainShot;
                    if (since <= 26) chase(game, new Vec3(30, 6, 22), new Vec3(0, 9, 0));
                    if (since == 18) CosmosClientSmoke.capture("parachute-3-mains-opening.png");
                    if (since >= 60 && since <= 66) chase(game, new Vec3(30, 4, 22), new Vec3(0, 11, 0));
                    if (since == 64) CosmosClientSmoke.capture("parachute-4-mains-open.png");
                    if (since >= 74 && since <= 80) chase(game, new Vec3(5, -9, 4), new Vec3(0, 15, 0));
                    if (since == 78) CosmosClientSmoke.capture("parachute-5-from-below.png");
                    if (since == 86) {
                        game.setCameraEntity(game.player);
                        game.options.hideGui = false;
                    }
                    if (since == 90) {
                        CosmosClientSmoke.captureWithGui("parachute-6-instruments-mains.png");
                        System.out.println("COSMOS_SMOKE: parachute: the instruments show " + Arrays.toString(RocketHud.chuteWords()) + ", " + ParachuteRenderer.drawn() + " canopies drawn so far");
                    }
                    if (since >= 96 && !CosmosClientSmoke.capturing()) next();
                }
                if (ticks % 40 == 0) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: parachute: %.0f over the sea at %.1f blocks a second; server stages %s",
                        OnServer.gap, OnServer.speed, OnServer.stages));
                CosmosClientSmoke.require(ticks < 1400, "The capsule's mains never opened (server: " + OnServer.stages + ", " + OnServer.gap + " up at " + OnServer.speed + ")");
            }
            case 4 -> {
                if (OnServer.landedAt > 0 && landedShot == 0 && !CosmosClientSmoke.capturing()) {
                    landedShot = ticks;
                    game.options.hideGui = true;
                }
                if (landedShot > 0) {
                    int since = ticks - landedShot;
                    if (since >= 30 && since <= 36) chase(game, new Vec3(16, 5, 13), new Vec3(0, 2, 0));
                    if (since == 34) CosmosClientSmoke.capture("parachute-7-down.png");
                    if (since == 44) {
                        game.setCameraEntity(game.player);
                        game.options.hideGui = false;
                        wordsAtEnd = RocketHud.chuteWords();
                        next();
                    }
                }
                if (ticks % 40 == 0) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: parachute: %.1f over the sea at %.1f blocks a second", OnServer.gap, OnServer.speed));
                CosmosClientSmoke.require(ticks < 2400, "The capsule never came down onto the sea (" + OnServer.gap + " up at " + OnServer.speed + ")");
            }
            case 5 -> {
                if (ticks < 4) return false;
                boolean atControls = RocketControlClient.panel() != null;
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: parachute: sent down at 120; P armed the chutes %d ticks in; the drogue opened at %.1f blocks a second"
                                + " %.0f over the sea, the mains at %.1f %.0f over it (armed while it went as fast as %.1f); %s; down on the sea at %.2f blocks a second;"
                                + " the instruments showed %s with the drogue open and %s at the end; %d canopies drawn; the pilot %s at the controls",
                        OnServer.armedAt, OnServer.drogueSpeed, OnServer.drogueGap, OnServer.mainSpeed, OnServer.mainGap, OnServer.fastestArmedMain,
                        OnServer.torn ? "one TORE" : "none tore", OnServer.touchdown, Arrays.toString(wordsWithDrogue), Arrays.toString(wordsAtEnd),
                        ParachuteRenderer.drawn(), atControls ? "still" : "no longer"));
                CosmosClientSmoke.require(OnServer.drogueAt > 0 && (OnServer.mainAt < 0 || OnServer.drogueAt < OnServer.mainAt), "The drogue must open before the mains");
                CosmosClientSmoke.require(OnServer.drogueSpeed > 80, "The drogue must have opened going fast (safe to 212): " + OnServer.drogueSpeed);
                CosmosClientSmoke.require(OnServer.mainSpeed <= 55 && OnServer.mainGap <= 152, "The mains must open only slow enough and near enough the sea: "
                        + OnServer.mainSpeed + " blocks a second, " + OnServer.mainGap + " up");
                CosmosClientSmoke.require(!OnServer.torn, "No chute may tear opened in turn");
                CosmosClientSmoke.require(ParachuteRenderer.drawn() > 20, "The canopies must have been drawn: " + ParachuteRenderer.drawn());
                CosmosClientSmoke.require(wordsWithDrogue != null && wordsWithDrogue[0].equals("OPEN") && wordsWithDrogue[1].equals("ARMED"),
                        "With the drogue open the instruments must show DRG OPEN and MAIN ARMED: " + Arrays.toString(wordsWithDrogue));
                CosmosClientSmoke.require(wordsAtEnd != null && wordsAtEnd[0].equals("OPEN") && wordsAtEnd[1].equals("OPEN"),
                        "Down, the instruments must show both open: " + Arrays.toString(wordsAtEnd));
                CosmosClientSmoke.require(OnServer.touchdown < 8, "Under its mains the capsule must come down slower than 8 blocks a second: " + OnServer.touchdown);
                CosmosClientSmoke.require(atControls, "The pilot must have stayed at the controls all the way down");
                RocketControlClient.LEAVE.setDown(true);
                next();
            }
            case 6 -> {
                RocketControlClient.LEAVE.setDown(false);
                OnServer.watching = false;
                if (camera != null) game.setCameraEntity(game.player);
                camera = null;
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static void chase(Minecraft game, Vec3 eye, Vec3 at) {
        if (panelAt == null || game.level == null) return;
        Vec3 centre = SableCraftView.position(game.level, panelAt);
        Vec3 from = centre.add(eye), target = centre.add(at);
        if (camera == null || camera.level() != game.level) {
            camera = new ArmorStand(EntityType.ARMOR_STAND, game.level);
            camera.setInvisible(true);
            camera.setNoGravity(true);
        }
        Vec3 d = target.subtract(from).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(d.y));
        camera.moveTo(from.x, from.y - camera.getEyeHeight(), from.z, yaw, pitch);
        camera.xo = camera.xOld = camera.getX();
        camera.yo = camera.yOld = camera.getY();
        camera.zo = camera.zOld = camera.getZ();
        camera.yRotO = yaw;
        camera.xRotO = pitch;
        camera.setYHeadRot(yaw);
        game.setCameraEntity(camera);
    }
    private static void next() {
        step++;
        ticks = 0;
        System.out.println("COSMOS_SMOKE: parachute step " + step);
    }

    private static boolean onGround;
    private static BlockPos standing;
    private static void standOne(ServerPlayer player) {
        var level = player.serverLevel();
        int x = 4236, z = -1270;
        level.getChunk(x >> 4, z >> 4);
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        for (int dx = -8; dx <= 12; dx++) for (int dz = -8; dz <= 8; dz++) for (int dy = -8; dy <= 12; dy++)
            level.setBlock(new BlockPos(x + dx, top + dy, z + dz), dy <= 0 ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        for (int dy = 1; dy <= 4; dy++) level.setBlockAndUpdate(new BlockPos(x, top + dy, z), Blocks.SMOOTH_STONE.defaultBlockState());
        standing = new BlockPos(x, top + 5, z);
        level.setBlockAndUpdate(standing, RocketryContent.MAIN_CHUTE.get().defaultBlockState().setValue(ParachuteBlock.FACING, Direction.UP).setValue(ParachuteBlock.STAGE, ParachuteBlock.Stage.OPEN));
        CosmosClientSmoke.look(player, new Vec3(x + 10.5, top + 1, z + 0.5), new Vec3(x + 0.5, top + 3, z + 0.5));
    }
    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        int x = 4236, z = -1294;
        level.getChunk(x >> 4, z >> 4);
        ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        for (int dx = -2; dx <= 4; dx++) for (int dz = -2; dz <= 4; dz++) {
            level.setBlockAndUpdate(new BlockPos(x + dx, ground, z + dz), Blocks.SMOOTH_STONE.defaultBlockState());
            for (int dy = 1; dy <= 8; dy++) level.setBlockAndUpdate(new BlockPos(x + dx, ground + dy, z + dz), Blocks.AIR.defaultBlockState());
        }
        floor = new BlockPos(x, ground + 2, z);
        for (int dx = 0; dx < 3; dx++) for (int dz = 0; dz < 3; dz++) {
            level.setBlockAndUpdate(floor.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(floor.offset(dx, 3, dz), Blocks.OAK_PLANKS.defaultBlockState());
            if (dx == 1 && dz == 1) continue;
            level.setBlockAndUpdate(floor.offset(dx, 1, dz), Blocks.GLASS.defaultBlockState());
            level.setBlockAndUpdate(floor.offset(dx, 2, dz), Blocks.GLASS.defaultBlockState());
        }
        BlockPos panel = floor.offset(1, 1, 0);
        level.setBlockAndUpdate(panel, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(floor.offset(1, 4, 1), RocketryContent.DROGUE_CHUTE.get().defaultBlockState().setValue(ParachuteBlock.FACING, Direction.UP));
        for (int dx : new int[] {0, 2}) {
            BlockPos at = floor.offset(dx, 4, 1);
            level.setBlockAndUpdate(at, RocketryContent.MAIN_CHUTE.get().defaultBlockState().setValue(ParachuteBlock.FACING, Direction.UP));
            if (level.getBlockEntity(at) instanceof ParachuteBlockEntity chute) while (chute.deployHeight() != 150) chute.nextDeployHeight();
        }
        network = ((ControlPanelBlockEntity) level.getBlockEntity(panel)).network();
        CosmosClientSmoke.look(player, new Vec3(floor.getX() + 1.5, floor.getY() + 1, floor.getZ() + 1.6), Vec3.atCenterOf(panel));
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                floor.getX(), floor.getY(), floor.getZ(), floor.getX() + 2, floor.getY() + 4, floor.getZ() + 2));
    }
    private static void moveUp(ServerPlayer player) {
        var level = player.serverLevel();
        ServerSubLevel sub = null;
        for (var any : SubLevelContainer.getContainer(level).getAllSubLevels())
            if (any instanceof ServerSubLevel found && found.logicalPose().position().distance(floor.getX() + 1.5, floor.getY() + 2, floor.getZ() + 1.5) < 5) sub = found;
        CosmosClientSmoke.require(sub != null, "The capsule must have become a craft");
        craft = sub.getUniqueId();
        var pose = sub.logicalPose();
        spot = pose.transformPositionInverse(new Vector3d(floor.getX() + 1.5, floor.getY() + 1.0, floor.getZ() + 1.6));
        CraftTracking.leaving(player, level, true);
        ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        var moved = new Pose3d(pose);
        moved.position().add(0, 650, 0);
        Vector3d at = moved.transformPosition(new Vector3d(spot));
        player.connection.teleport(at.x, at.y + 0.05, at.z, player.getYRot(), player.getXRot());
        player.setDeltaMovement(Vec3.ZERO);
        var handle = RigidBodyHandle.of(sub);
        handle.teleport(new Vector3d(moved.position()), new Quaterniond(pose.orientation()));
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate(), handle.getAngularVelocity(new Vector3d()).negate());
    }
    private static void board(ServerPlayer player) {
        var sub = (ServerSubLevel) SubLevelContainer.getContainer(player.serverLevel()).getSubLevel(craft);
        CosmosClientSmoke.require(sub != null, "The capsule must be high over the sea");
        Vector3d at = sub.logicalPose().transformPosition(new Vector3d(spot));
        player.connection.teleport(at.x, at.y + 0.05, at.z, player.getYRot(), player.getXRot());
        player.setDeltaMovement(Vec3.ZERO);
        CraftTracking.send(player, sub);
        ((PlayerFreezeExtension) player).sable$freezeTo(craft, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft, spot)));
    }
    private static void takeControls(ServerPlayer player) {
        var panel = RocketNetworks.panel(player.level(), network);
        if (panel != null) {
            panelAt = panel.getBlockPos();
            if (!player.getUUID().equals(panel.pilot())) RocketControl.use(player, panel);
        }
        System.out.println("COSMOS_SMOKE: parachute: the controls " + (panel == null ? "not found" : panel.pilot() != null ? "taken" : "out of reach"));
    }
    private static void sendDown(ServerPlayer player) {
        var sub = (ServerSubLevel) SubLevelContainer.getContainer(player.serverLevel()).getSubLevel(craft);
        CosmosClientSmoke.require(sub != null, "The capsule must still be high over the sea");
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate().add(0, -120, 0), handle.getAngularVelocity(new Vector3d()).negate());
        OnServer.start(sub.getLevel().getGameTime());
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class OnServer {
        static volatile boolean watching, torn;
        static volatile long armedAt = -1, drogueAt = -1, mainAt = -1, landedAt = -1;
        static volatile double speed, gap = Double.NaN, drogueSpeed, drogueGap, mainSpeed = Double.NaN, mainGap = Double.NaN, fastestArmedMain, touchdown = Double.NaN;
        static volatile String stages = "";
        private static long from;
        private static final double[] recent = new double[5];
        private static int recentCount;

        static void start(long time) {
            from = time;
            watching = true;
        }

        @SubscribeEvent static void tick(ServerTickEvent.Post event) {
            if (!watching || craft == null) return;
            ServerLevel level = event.getServer().overworld();
            var sub = SubLevelContainer.getContainer(level).getSubLevel(craft) instanceof ServerSubLevel found ? found : null;
            if (sub == null) return;
            long now = level.getGameTime() - from;
            var handle = RigidBodyHandle.of(sub);
            speed = handle == null || !handle.isValid() ? 0 : handle.getLinearVelocity(new Vector3d()).length();
            var box = sub.boundingBox();
            int under = Integer.MIN_VALUE;
            for (int x = (int) Math.floor(box.minX()); x <= (int) Math.floor(box.maxX()); x++)
                for (int z = (int) Math.floor(box.minZ()); z <= (int) Math.floor(box.maxZ()); z++)
                    under = Math.max(under, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
            gap = box.minY() - under;
            StringBuilder seen = new StringBuilder();
            var bounds = sub.getPlot().getBoundingBox();
            var at = new BlockPos.MutableBlockPos();
            boolean anyArmed = false;
            for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
                if (!(level.getBlockEntity(at.set(x, y, z)) instanceof ParachuteBlockEntity chute)) continue;
                var stage = chute.stage();
                boolean main = chute.kind() == ParachuteBlock.Kind.MAIN;
                seen.append(main ? "M:" : "D:").append(stage.getSerializedName()).append(' ');
                if (stage == ParachuteBlock.Stage.TORN) torn = true;
                if (stage == ParachuteBlock.Stage.ARMED) {
                    anyArmed = true;
                    if (main) fastestArmedMain = Math.max(fastestArmedMain, speed);
                }
                if (stage == ParachuteBlock.Stage.OPEN && !main && drogueAt < 0) { drogueAt = now; drogueSpeed = speed; drogueGap = gap; }
                if (stage == ParachuteBlock.Stage.OPEN && main && mainAt < 0) { mainAt = now; mainSpeed = speed; mainGap = gap; }
            }
            if (anyArmed && armedAt < 0) armedAt = now;
            stages = seen.toString().trim();
            recent[recentCount++ % recent.length] = speed;
            if (landedAt < 0 && gap < 0.6 && mainAt > 0) {
                landedAt = now;
                double most = 0;
                for (double value : recent) most = Math.max(most, value);
                touchdown = most;
            }
        }
    }
    private ParachuteSmoke() {}
}
