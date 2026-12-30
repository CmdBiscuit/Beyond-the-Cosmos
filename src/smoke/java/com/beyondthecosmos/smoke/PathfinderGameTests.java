package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.Shelf;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.spacecraft.CraftTravel;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.beyondthecosmos.spacecraft.PathfinderHull;
import com.beyondthecosmos.spacecraft.PathfinderReady;
import com.beyondthecosmos.spacecraft.SpacecraftContent;
import com.beyondthecosmos.world.CosmosContent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaterniond;

@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PathfinderGameTests {
    @GameTest(template = "empty")
    public static void the_ship_and_the_map_are_put_away_but_saves_still_load(GameTestHelper helper) {
        helper.assertTrue(Shelf.pathfinderShelved() && Shelf.solarSystemMapShelved(),
                "By default the Pathfinder and the solar system map must be put away");
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(
                ResourceLocation.fromNamespaceAndPath(BeyondTheCosmos.MOD_ID, "cosmos"));
        var level = helper.getLevel();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), true, level.registryAccess()));
        boolean ship = tab.getDisplayItems().stream().anyMatch(stack -> stack.is(SpacecraftContent.PATHFINDER_ITEM.get()));
        boolean moon = tab.getDisplayItems().stream().anyMatch(stack -> stack.is(CosmosContent.MOON_REGOLITH_ITEM.get()));
        helper.assertTrue(moon && !ship, "The creative tab must keep the worlds' blocks and leave the put-away ship out: ship " + ship + ", moon " + moon);
        var craft = SpacecraftContent.PATHFINDER.get().create(level);
        helper.assertTrue(craft != null, "The put-away ship must stay registered, so ships already in a world still load");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void placement_consumes_one_and_rejects_obstructions(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var center = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 30, 2)));
        player.moveTo(center.add(10, 0, 0));
        player.setYRot(0);
        var stack = new ItemStack(SpacecraftContent.PATHFINDER_ITEM.get(), 2);
        var hit = new BlockHitResult(center, Direction.UP, BlockPos.containing(center).below(), false);
        var context = new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack, hit);
        helper.assertTrue(stack.getItem().useOn(context).consumesAction(), "Clear placement must succeed");
        var ships = level.getEntitiesOfClass(PathfinderEntity.class, new AABB(center, center).inflate(3));
        helper.assertTrue(ships.size() == 1 && stack.getCount() == 1, "Placement must create one full-size craft and consume one item");
        helper.assertTrue(!stack.getItem().useOn(context).consumesAction() && stack.getCount() == 1,
                "An overlapping craft must not be placed or consume another item");
        var blocked = center.add(10, 0, 0);
        level.setBlockAndUpdate(BlockPos.containing(blocked.add(0, 1, 0)), Blocks.STONE.defaultBlockState());
        var blockedContext = new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(blocked, Direction.UP, BlockPos.containing(blocked).below(), false));
        helper.assertTrue(!stack.getItem().useOn(blockedContext).consumesAction() && stack.getCount() == 1,
                "Terrain inside the model's bounds must reject placement");
        ships.getFirst().discard();
        level.removeBlock(BlockPos.containing(blocked.add(0, 1, 0)), false);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void rotated_bounds_save_reload_and_stationary_model(GameTestHelper helper) {
        var craft = SpacecraftContent.PATHFINDER.get().create(helper.getLevel());
        Vec3 start = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 40, 2)));
        for (int yaw : new int[] {0, 90, 180, 270}) {
            craft.moveTo(start, yaw, 0);
            var bounds = craft.getBoundingBox();
            helper.assertTrue(Math.abs(bounds.getXsize() - (yaw % 180 == 0 ? PathfinderEntity.WIDTH : PathfinderEntity.LENGTH)) < 1e-6
                    && Math.abs(bounds.getZsize() - (yaw % 180 == 0 ? PathfinderEntity.LENGTH : PathfinderEntity.WIDTH)) < 1e-6
                    && bounds.getYsize() == PathfinderEntity.HEIGHT, "Rotated bounds must fit the Lyra's model: " + bounds);
            var nose = craft.modelToWorld(new Vec3(0, 0, -1)).subtract(start);
            helper.assertTrue(nose.distanceTo(craft.getViewVector(1)) < 1e-5, "Model nose and Minecraft yaw must agree");
        }
        craft.setCustomName(Component.literal("Saved Pathfinder"));
        CompoundTag saved = new CompoundTag();
        helper.assertTrue(craft.save(saved), "Registered craft must serialize");
        var loaded = (PathfinderEntity) EntityType.loadEntityRecursive(saved, helper.getLevel(), entity -> entity);
        helper.assertTrue(loaded != null && loaded.position().distanceTo(start) < 1e-6
                && loaded.getYRot() == craft.getYRot() && loaded.isNoGravity()
                && loaded.getName().getString().equals("Saved Pathfinder"), "Craft must retain pose and name after reload");
        helper.getLevel().addFreshEntity(loaded);
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(loaded.position().distanceTo(start) < 1e-6 && loaded.getPassengers().isEmpty(),
                    "The visual foundation must stay stationary without a flight controller");
            loaded.discard();
            helper.succeed();
        });
    }
    @GameTest(template = "empty")
    public static void a_move_from_the_pilots_game_never_turns_the_craft_on_the_server(GameTestHelper helper) {
        var level = helper.getLevel();
        Vec3 start = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 40, 2)));
        var craft = SpacecraftContent.PATHFINDER.get().create(level);
        craft.moveTo(start, 0, 0);
        level.addFreshEntity(craft);
        var pilot = helper.makeMockPlayer(GameType.CREATIVE);
        pilot.moveTo(start.add(0, 0, 4));
        craft.interact(pilot, InteractionHand.MAIN_HAND);
        helper.assertTrue(craft.getControllingPassenger() == pilot, "The stand-in must board as the pilot");
        craft.setAttitude(PathfinderEntity.level(90));
        Vec3 nose = craft.nose();
        craft.absMoveTo(start.x, start.y + 0.5, start.z, 180, 0);
        pilot.stopRiding();
        Vec3 after = craft.nose();
        helper.assertTrue(craft.position().distanceTo(start.add(0, 0.5, 0)) < 1e-6, "The move itself must be taken: " + craft.position());
        helper.assertTrue(after.distanceTo(nose) < 1e-6 && Math.abs(Mth.wrapDegrees(craft.getYRot() - 90)) < 1e-3,
                "The move must not turn the craft: nose " + nose + " -> " + after + ", yaw " + craft.getYRot());
        craft.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void two_seats_board_in_order_and_dismount_safely(GameTestHelper helper) {
        var level = helper.getLevel();
        Vec3 start = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 50, 2)));
        var craft = SpacecraftContent.PATHFINDER.get().create(level);
        craft.moveTo(start, 90, 0);
        level.addFreshEntity(craft);
        var pilot = helper.makeMockPlayer(GameType.CREATIVE);
        var second = helper.makeMockPlayer(GameType.CREATIVE);
        var third = helper.makeMockPlayer(GameType.CREATIVE);
        for (var p : new Player[] {pilot, second, third}) p.moveTo(start.add(0, 0, 4));
        helper.assertTrue(craft.interact(pilot, InteractionHand.MAIN_HAND).consumesAction() && pilot.getVehicle() == craft, "First rider must board");
        helper.assertTrue(craft.interact(second, InteractionHand.MAIN_HAND).consumesAction() && second.getVehicle() == craft, "Second rider must board");
        helper.assertTrue(!craft.interact(third, InteractionHand.MAIN_HAND).consumesAction() && third.getVehicle() == null, "A third rider must be refused");
        helper.assertTrue(craft.getControllingPassenger() == pilot, "The first rider must be the pilot");
        for (int i = 0; i < 2; i++) {
            var rider = craft.getPassengers().get(i);
            craft.positionRider(rider);
            Vec3 cushion = craft.modelToWorld(PathfinderEntity.seat(i));
            helper.assertTrue(Math.abs(rider.getX() - cushion.x) < 1e-6 && Math.abs(rider.getZ() - cushion.z) < 1e-6
                    && Math.abs(rider.getY() + rider.getVehicleAttachmentPoint(craft).y - cushion.y) < 1e-6, "Riders must sit on their seat cushions");
        }
        Vec3 exit = craft.getDismountLocationForPassenger(pilot);
        var box = pilot.getDimensions(Pose.STANDING).makeBoundingBox(exit);
        Vec3 local = craft.worldToModel(exit);
        helper.assertTrue(level.noCollision(pilot, box) && !PathfinderHull.blocks(craft, exit, 0.3, 1.8)
                && local.distanceTo(PathfinderEntity.BOARDING) < 1e-6, "Leaving a seat must stand the rider on the port walkway: " + local);
        level.setBlockAndUpdate(BlockPos.containing(craft.modelToWorld(PathfinderEntity.BOARDING.add(0, 0.5, 0))), Blocks.STONE.defaultBlockState());
        Vec3 blockedExit = craft.getDismountLocationForPassenger(pilot);
        helper.assertTrue(level.noCollision(pilot, pilot.getDimensions(Pose.STANDING).makeBoundingBox(blockedExit))
                && !PathfinderHull.blocks(craft, blockedExit, 0.3, 1.8) && blockedExit.distanceTo(exit) > 1, "A blocked walkway must fall back to another safe exit");
        var deck = PathfinderHull.resolve(craft, craft.modelToWorld(PathfinderEntity.BOARDING.subtract(0, 0.25, 0)), 0.3, 1.8, 0.6);
        helper.assertTrue(deck.supported() && Math.abs(craft.worldToModel(deck.feet()).y - PathfinderHull.WING) < 1e-6, "The wing must hold a walking player");
        var wall = PathfinderHull.resolve(craft, craft.modelToWorld(new Vec3(-1.6, PathfinderHull.WING, 0.3)), 0.3, 1.8, 0.6);
        helper.assertTrue(craft.worldToModel(wall.feet()).x <= -1.8 + 1e-6, "The cockpit's side must stop a walking player");
        helper.assertTrue(PathfinderHull.blocks(craft, craft.modelToWorld(new Vec3(0, 2.4, -0.5)), 0.3, 1.8), "The closed canopy must be solid");
        pilot.stopRiding();
        helper.assertTrue(craft.seatOf(second) == 1 && craft.getControllingPassenger() == null, "The second rider must keep the second seat when the pilot leaves");
        helper.assertTrue(craft.interact(third, InteractionHand.MAIN_HAND).consumesAction() && craft.getControllingPassenger() == third,
                "A player boarding the empty pilot seat must take the controls");
        craft.ejectPassengers();
        craft.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void pilot_takes_off_flies_turns_and_lands(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pad = helper.absolutePos(new BlockPos(2, 60, 2));
        for (int x = -6; x <= 24; x++) for (int z = -6; z <= 44; z++) {
            level.setBlockAndUpdate(pad.offset(x, -1, z), Blocks.STONE.defaultBlockState());
            for (int y = 0; y < 30; y++) if (!level.getBlockState(pad.offset(x, y, z)).isAir()) level.removeBlock(pad.offset(x, y, z), false);
        }
        Vec3 start = Vec3.atBottomCenterOf(pad);
        var craft = SpacecraftContent.PATHFINDER.get().create(level);
        craft.moveTo(start, 0, 0);
        level.addFreshEntity(craft);
        var pilot = helper.makeMockPlayer(GameType.CREATIVE);
        pilot.moveTo(start.add(0, 0, 4));
        craft.interact(pilot, InteractionHand.MAIN_HAND);
        helper.assertTrue(craft.receiveInput(pilot, 0, 0, 1, false), "The pilot's input must be accepted");
        helper.assertTrue(!craft.receiveInput(helper.makeMockPlayer(GameType.CREATIVE), 1, 0, 0, false), "Input from anyone else must be refused");
        Vec3[] mark = new Vec3[1];
        float[] heading = new float[1];
        helper.runAtTickTime(helper.getTick() + 25, () -> {
            helper.assertTrue(craft.getY() > start.y + 3, "Climb input must take off");
            mark[0] = craft.position();
            craft.receiveInput(pilot, 1, 0, 0, false);
        });
        helper.runAtTickTime(helper.getTick() + 40, () -> {
            Vec3 moved = craft.position().subtract(mark[0]);
            helper.assertTrue(moved.dot(Vec3.directionFromRotation(0, 0)) > 2 && Math.abs(moved.x) < 0.2, "Forward thrust must fly along the nose: " + moved);
            heading[0] = craft.getYRot();
            craft.receiveInput(pilot, 0, 1, 0, false);
        });
        helper.runAtTickTime(helper.getTick() + 55, () -> {
            helper.assertTrue(craft.getYRot() < heading[0] - 20, "Turn input (A) must turn the craft left: " + heading[0] + " -> " + craft.getYRot());
            craft.receiveInput(pilot, 0, 0, -1, true);
        });
        helper.runAtTickTime(helper.getTick() + 200, () -> {
            helper.assertTrue(Math.abs(craft.getY() - start.y) < 1e-6 && craft.verticalCollision, "Descending must land the craft on the pad: y " + craft.getY() + " pad " + start.y);
            craft.ejectPassengers();
            craft.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void craft_and_crew_travel_together_and_return(GameTestHelper helper) {
        travelRoundTrip(helper, new Vec3(1000.5, CelestialBodies.EARTH.exitAltitude(), -700.5), true);
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void craft_and_crew_travel_from_a_side_face(GameTestHelper helper) {
        travelRoundTrip(helper, new Vec3(98304 + 1000.5, CelestialBodies.EARTH.exitAltitude(), -700.5), true);
    }

    private static void travelRoundTrip(GameTestHelper helper, Vec3 origin, boolean checkHeading) {
        var earth = helper.getLevel();
        var body = CelestialBodies.EARTH;
        var craft = SpacecraftContent.PATHFINDER.get().create(earth);
        craft.moveTo(origin.subtract(0, 40, 0), 35, 0);
        earth.addFreshEntity(craft);
        var crew = new ArrayList<Entity>();
        for (int i = 0; i < 2; i++) {
            var stand = EntityType.ARMOR_STAND.create(earth);
            stand.moveTo(origin);
            earth.addFreshEntity(stand);
            helper.assertTrue(stand.startRiding(craft, true), "Crew must board");
            crew.add(stand);
        }
        var space = earth.getServer().getLevel(CelestialBodies.SPACE);
        long[] moment = {-1}, lead = {40};
        whenReady(helper, () -> {
            long now = earth.getGameTime();
            if (moment[0] < now) {
                if (moment[0] >= 0) lead[0] = Math.min(2 * lead[0], 320);
                moment[0] = now + lead[0];
            }
            Vec3 arrival = body.spacePosition(origin, moment[0]);
            if ((moment[0] - now) % 10 == 0) {
                SpaceTravel.prewarm(space, arrival);
                SpaceTravel.prewarm(earth, origin);
            }
            return now == moment[0] && space.isPositionEntityTicking(BlockPos.containing(arrival))
                    && earth.isPositionEntityTicking(BlockPos.containing(origin));
        }, 600, () -> "space arrival for tick " + moment[0] + " (now " + earth.getGameTime() + ") live "
                        + space.isPositionEntityTicking(BlockPos.containing(body.spacePosition(origin, moment[0])))
                        + ", Earth side live " + earth.isPositionEntityTicking(BlockPos.containing(origin)),
                () -> crossAndReturn(helper, earth, body, craft, origin, checkHeading));
    }
    private static void whenReady(GameTestHelper helper, BooleanSupplier ready, int ticks,
                                  Supplier<String> state, Runnable then) {
        if (ready.getAsBoolean()) then.run();
        else if (ticks <= 0) helper.fail("The arrival spot never became ready: " + state.get());
        else helper.runAfterDelay(1, () -> whenReady(helper, ready, ticks - 1, state, then));
    }
    private static void crossAndReturn(GameTestHelper helper, ServerLevel earth, CelestialBody body,
                                       PathfinderEntity craft, Vec3 origin, boolean checkHeading) {
        craft.moveTo(origin, 35, 0);
        craft.setAttitude(PathfinderEntity.level(35));
        Vec3 motion = new Vec3(0.3, 0.6, -0.2);
        craft.setDeltaMovement(motion);
        long time = earth.getGameTime();
        var frame = body.frameAt(origin.x, origin.z, time);
        Vec3 expectedPosition = body.spacePosition(origin, time);
        Vec3 expectedMotion = body.motionToSpace(motion, expectedPosition, frame, time);
        Vec3 expectedNose = frame.toSpace(Vec3.directionFromRotation(0, 35));
        var startAttitude = new Quaterniond(craft.attitude());
        var inSpace = CraftTravel.launch(craft, body);
        var spaceLevel = earth.getServer().getLevel(CelestialBodies.SPACE);
        helper.assertTrue(inSpace != null && inSpace.level().dimension().equals(CelestialBodies.SPACE), "The craft must reach space (arrival "
                + expectedPosition + " live " + spaceLevel.isPositionEntityTicking(BlockPos.containing(expectedPosition)) + ", craft at " + craft.position() + " removed " + craft.isRemoved() + ")");
        helper.assertTrue(inSpace.position().distanceTo(expectedPosition) < 1e-6 && inSpace.getDeltaMovement().distanceTo(expectedMotion) < 1e-9,
                "Space arrival must use the shared position and momentum mappings");
        helper.assertTrue(!checkHeading || inSpace.nose().dot(expectedNose) > 0.999999, "The nose must point the same way in space: " + inSpace.nose() + " vs " + expectedNose);
        helper.assertTrue(inSpace.getPassengers().size() == 2 && inSpace.getPassengers().stream().allMatch(p -> p.level() == inSpace.level()),
                "Both crew members must arrive seated in the same craft");
        var back = CraftTravel.land(inSpace, body);
        helper.assertTrue(back != null && back.level().dimension().equals(earth.dimension()) && Math.abs(back.getX() - origin.x) < 1e-6
                && Math.abs(back.getZ() - origin.z) < 1e-6 && back.getPassengers().size() == 2, "Landing must return craft and crew to the same place");
        helper.assertTrue(back.getDeltaMovement().distanceTo(motion) < 1e-6 && (!checkHeading || (Math.abs(Mth.wrapDegrees(back.getYRot() - 35)) < 1e-3
                && Math.abs(Math.abs(back.attitude().dot(startAttitude)) - 1) < 1e-9)),
                "Landing must restore ground-relative momentum and heading: " + back.getDeltaMovement() + " yaw " + back.getYRot() + " (space " + inSpace.getYRot() + ", " + inSpace.getDeltaMovement() + ")");
        back.getPassengers().forEach(Entity::discard);
        back.ejectPassengers();
        back.discard();
        helper.succeed();
    }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void rolls_upside_down_and_flies_in_its_own_frame(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var craft = SpacecraftContent.PATHFINDER.get().create(space);
        craft.moveTo(new Vec3(Math.floor(3 * CelestialBodies.EARTH.halfSize()) + 0.5, 0, 0.5), 0, 0);
        space.addFreshEntity(craft);
        var pilot = helper.makeMockPlayer(GameType.CREATIVE);
        pilot.moveTo(craft.position());
        craft.interact(pilot, InteractionHand.MAIN_HAND);
        craft.receiveInput(pilot, 0, 0, 0, 0, 1, false);
        for (int i = 0; i < 200 && craft.up().y > -0.85; i++) craft.tick();
        craft.receiveInput(pilot, 0, 0, 0, 0, 0, false);
        for (int i = 0; i < 80; i++) craft.tick();
        helper.assertTrue(craft.up().y < -0.9, "Rolling must be able to turn the craft upside down: up " + craft.up());
        helper.assertTrue(craft.nose().dot(new Vec3(0, 0, 1)) > 0.9999, "A pure roll must keep the nose where it was");
        craft.positionRider(pilot);
        Vec3 eye = craft.worldToModel(pilot.getEyePosition());
        helper.assertTrue(Math.abs(eye.x) < 1.25 && eye.y > 0.9375 && eye.y < 3.0 && eye.z > -1.5 && eye.z < 0.625,
                "The rider's eye must stay inside the cockpit upside down: " + eye);
        Vec3 start = craft.position();
        craft.receiveInput(pilot, 1, 0, 0, 0, 0, false);
        for (int i = 0; i < 20; i++) craft.tick();
        Vec3 moved = craft.position().subtract(start);
        helper.assertTrue(moved.normalize().dot(new Vec3(0, 0, 1)) > 0.999 && moved.length() > 0.001, "Thrust must follow the nose: " + moved);
        craft.receiveInput(pilot, 0, 0, 0, 1, 0, false);
        for (int i = 0; i < 200 && craft.nose().y > -0.85; i++) craft.tick();
        craft.receiveInput(pilot, 0, 0, 0, 0, 0, false);
        for (int i = 0; i < 80; i++) craft.tick();
        helper.assertTrue(craft.nose().y < -0.85, "Nose-up while inverted must point the nose toward the world's floor: " + craft.nose());
        var held = new Quaterniond(craft.attitude());
        for (int i = 0; i < 40; i++) craft.tick();
        helper.assertTrue(Math.abs(Math.abs(craft.attitude().dot(held)) - 1) < 1e-9, "Space must hold the craft's attitude");
        CompoundTag saved = new CompoundTag();
        craft.save(saved);
        var loaded = (PathfinderEntity) EntityType.loadEntityRecursive(saved, space, entity -> entity);
        helper.assertTrue(loaded != null && Math.abs(Math.abs(loaded.attitude().dot(held)) - 1) < 1e-9, "The attitude must be saved");
        craft.ejectPassengers();
        craft.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void turbo_counts_down_engages_far_out_and_stays_off_near_worlds(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var earth = CelestialBodies.EARTH;
        var craft = SpacecraftContent.PATHFINDER.get().create(space);
        double top = earth.halfSize() / Math.cos(CelestialBody.EARTH_TILT);
        craft.moveTo(new Vec3(0.5, 0, 0.5), 0, 0);
        craft.setAttitude(PathfinderEntity.level(0).rotateX(Math.toRadians(90)));
        craft.setPos(new Vec3(0.5, earth.halfSize() * 1.5 + earth.entryClearance() + 1000, 0.5));
        space.addFreshEntity(craft);
        var pilot = helper.makeMockPlayer(GameType.CREATIVE);
        pilot.moveTo(craft.position());
        craft.interact(pilot, InteractionHand.MAIN_HAND);
        helper.assertTrue(craft.nose().y > 0.999, "Test setup: nose must point away from Earth");
        craft.receiveInput(pilot, 1, 0, 0, 0, 0, true);
        for (int i = 0; i < PathfinderEntity.TURBO_COUNTDOWN - 1; i++) craft.tick();
        helper.assertTrue(craft.turbo() == 0 && craft.turboCountdown() == PathfinderEntity.TURBO_COUNTDOWN - 1, "Turbo must count down before engaging");
        double normalTop = craft.getDeltaMovement().length();
        for (int i = 0; i < 2; i++) craft.tick();
        helper.assertTrue(craft.turbo() > 0, "Turbo must engage when the countdown ends");
        craft.receiveInput(pilot, 1, 0, 0, 0, 0, false);
        for (int i = 0; i < 12; i++) craft.tick();
        helper.assertTrue(craft.turbo() == 0 && craft.turboCountdown() == 0, "Releasing Sprint must disengage the turbo");
        Vec3 far = new Vec3(-(Math.sqrt(3) * (earth.halfSize() + earth.entryClearance() + 1500) + 0.5), 0, 0.5);
        craft.setAttitude(PathfinderEntity.level(90));
        craft.receiveInput(pilot, 1, 0, 0, 0, 0, false);
        craft.setDeltaMovement(Vec3.ZERO);
        for (int i = 0; i < 120; i++) { craft.tick(); craft.setPos(far); }
        normalTop = craft.getDeltaMovement().length();
        craft.receiveInput(pilot, 1, 0, 0, 0, 0, true);
        for (int i = 0; i < PathfinderEntity.TURBO_COUNTDOWN + 60; i++) { craft.tick(); craft.setPos(far); }
        double turboSpeed = craft.getDeltaMovement().length();
        helper.assertTrue(craft.turbo() == 1 && turboSpeed > 1.3 * Math.max(normalTop, 1), "Turbo must fly clearly faster far out: " + turboSpeed + " vs " + normalTop);
        double tilt = Math.cos(CelestialBody.EARTH_TILT);
        Vec3 near = new Vec3(0.5, top + (earth.entryClearance() + 200) / tilt, 0.5);
        craft.setPos(near);
        craft.setDeltaMovement(Vec3.ZERO);
        craft.receiveInput(pilot, 1, 0, 0, 0, 0, false);
        craft.tick(); craft.tick();
        craft.receiveInput(pilot, 1, 0, 0, 0, 0, true);
        for (int i = 0; i < PathfinderEntity.TURBO_COUNTDOWN + 20; i++) {
            craft.tick();
            craft.setPos(near);
        }
        helper.assertTrue(craft.turbo() == 0 && craft.turboCountdown() == 0, "Turbo must not start within 300 blocks of a world's shell");
        craft.setAttitude(PathfinderEntity.level(0).rotateX(Math.toRadians(-90)));
        craft.setPos(new Vec3(0.5, top + (earth.entryClearance() + 1000) / tilt, 0.5));
        craft.setDeltaMovement(Vec3.ZERO);
        craft.receiveInput(pilot, 1, 0, 0, 0, 0, false);
        craft.tick();
        craft.receiveInput(pilot, 1, 0, 0, 0, 0, true);
        double fastest = 0;
        for (int i = 0; i < 400 && earth.distanceToSurface(craft.position(), space.getGameTime()) > earth.entryClearance() + 1; i++) {
            craft.tick();
            fastest = Math.max(fastest, craft.getDeltaMovement().length());
        }
        double clearance = earth.distanceToSurface(craft.position(), space.getGameTime());
        double crawl = craft.getDeltaMovement().length() * earth.surfaceScale();
        helper.assertTrue(fastest > 2 && clearance < earth.entryClearance() + 1.5 && crawl < 11,
                "Approaching under turbo must ease in to the boundary: fastest " + fastest + ", clearance " + clearance + ", speed " + crawl + " surface blocks a tick");
        craft.ejectPassengers();
        craft.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void holds_any_attitude_inside_an_atmosphere(GameTestHelper helper) {
        var level = helper.getLevel();
        var craft = SpacecraftContent.PATHFINDER.get().create(level);
        craft.moveTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 50, 2))), 0, 0);
        level.addFreshEntity(craft);
        var tilted = PathfinderEntity.level(0).rotateZ(Math.toRadians(100)).rotateX(Math.toRadians(30));
        craft.setAttitude(tilted);
        helper.assertTrue(craft.up().y < 0, "Test setup must start tilted past sideways");
        for (int i = 0; i < 120; i++) craft.tick();
        helper.assertTrue(Math.abs(craft.attitude().dot(tilted)) > 0.99999,
                "On a world the craft must hold its attitude freely, with no automatic levelling: up " + craft.up());
        craft.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void streaming_requires_received_chunks_for_the_whole_cockpit(GameTestHelper helper) {
        var all = new PathfinderReady(1, 0, 0, -1L, -1L);
        var crossing = new AABB(14.5, 100, 4, 18.5, 103, 9);
        helper.assertTrue(all.allows(1, 0), "The craft origin is permitted in chunk 1,0");
        helper.assertTrue(!all.allowsHull(crossing, (x,z) -> x == 1),
                "A loaded origin must not allow a cockpit corner into an unreceived neighbouring chunk");
        helper.assertTrue(all.allowsHull(crossing, (x,z) -> true), "A fully received hull must be permitted");
        long originBit = 1L << ((1 + PathfinderReady.RADIUS) + PathfinderReady.RADIUS * PathfinderReady.WIDTH);
        var originOnly = new PathfinderReady(1, 0, 0, originBit, 0);
        helper.assertTrue(!originOnly.allowsHull(crossing, (x,z) -> true),
                "Received client data alone must not bypass the server's permission for the hull");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void streaming_handles_negative_corners_and_expired_permissions(GameTestHelper helper) {
        var all = new PathfinderReady(1, 0, 0, -1L, -1L);
        var visited = new HashSet<ChunkPos>();
        helper.assertTrue(all.allowsHull(new AABB(-18, 0, -1, -14, 3, 2),
                (x,z) -> { visited.add(new ChunkPos(x,z)); return true; }),
                "Negative coordinates must cover all four chunks of a corner crossing");
        helper.assertTrue(visited.size() == 4 && visited.contains(new ChunkPos(-2,-1))
                && visited.contains(new ChunkPos(-1,0)), "Chunk coverage must floor negative coordinates");
        helper.assertTrue(all.allowsHull(new AABB(0,0,0,16,3,16), (x,z) -> x == 0 && z == 0),
                "Merely touching the next chunk must not block a fully loaded hull");
        helper.assertTrue(PathfinderReady.isFresh(100, 100)
                && PathfinderReady.isFresh(100, 500_000_099L)
                && !PathfinderReady.isFresh(100, 500_000_100L)
                && !PathfinderReady.isFresh(100, 99),
                "Missing time or expired readiness must never permit blind flight");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void cockpit_corners_need_data_without_extra_server_simulation(GameTestHelper helper) {
        long originBit=1L<<((1+PathfinderReady.RADIUS)+PathfinderReady.RADIUS*PathfinderReady.WIDTH);
        var originOnly=new PathfinderReady(1,0,0,originBit,0);
        var crossing=new AABB(14.5,100,4,18.5,103,9);
        helper.assertTrue(originOnly.allowsMove(1,0,crossing,(x,z)->true),
                "A fully downloaded cockpit must cross while only the actual entity origin needs server simulation");
        helper.assertTrue(!originOnly.allowsMove(1,0,crossing,(x,z)->x==1),
                "Relaxing simulation for corners must never allow unreceived corner data");
        helper.assertTrue(!originOnly.allowsMove(0,0,crossing,(x,z)->true),
                "An unpermitted entity origin must still wait even when every client chunk is present");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void space_craft_remains_trackable_before_chunk_simulation(GameTestHelper helper) {
        var space=helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var craft=SpacecraftContent.PATHFINDER.get().create(space);
        craft.moveTo(450000.5,300,450000.5,0,0);
        helper.assertTrue(!space.isPositionEntityTicking(craft.blockPosition()),"Regression setup must start outside active simulation");
        space.addFreshEntity(craft);
        try {
            helper.assertTrue(space.getEntity(craft.getUUID())==craft,
                    "A space ship must remain trackable while empty chunk simulation catches up");
            var saved=new CompoundTag();
            helper.assertTrue(craft.save(saved) && saved.contains("id"),
                    "Independent tracking must preserve ordinary spacecraft persistence");
        } finally { craft.discard(); }
        helper.assertTrue(space.getEntity(craft.getUUID())==null,"Removed ships must leave tracking normally");
        helper.succeed();
    }

    private PathfinderGameTests() {}
}
