package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.fuel.Fuel;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.Coupling;
import com.beyondthecosmos.rocketry.DecouplerBlock;
import com.beyondthecosmos.rocketry.DecouplerBlockEntity;
import com.beyondthecosmos.rocketry.DockingPortBlock;
import com.beyondthecosmos.rocketry.DockingPortBlockEntity;
import com.beyondthecosmos.rocketry.RcsThrusterBlock;
import com.beyondthecosmos.rocketry.RcsThrusterBlockEntity;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.rocketry.sable.SableCoupling;
import com.beyondthecosmos.rocketry.sable.SableDocking;
import com.beyondthecosmos.smoke.TestSteps;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.sable.CraftGravity;
import com.beyondthecosmos.space.sable.CraftTruePlace;
import com.mojang.authlib.GameProfile;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

/** Coupling on real crafts in space. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CouplingGameTests {
    private static final String BATCH = "coupling";

    private static void planks(ServerLevel level, BlockPos at, int y) {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) level.setBlockAndUpdate(at.offset(x, y, z), Blocks.OAK_PLANKS.defaultBlockState());
    }
    private static ControlPanelBlockEntity panel(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, RocketryContent.CONTROL_PANEL.get().defaultBlockState());
        return (ControlPanelBlockEntity) level.getBlockEntity(pos);
    }
    private static void thruster(ServerLevel level, BlockPos pos, UUID network) {
        level.setBlockAndUpdate(pos, RocketryContent.BASIC_THRUSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING, Direction.DOWN));
        ((ThrusterBlockEntity) level.getBlockEntity(pos)).pair(network);
    }
    private static void decoupler(ServerLevel level, BlockPos pos, DecouplerBlock.Kind kind, Direction facing) {
        var block = kind == DecouplerBlock.Kind.STACK ? RocketryContent.STACK_DECOUPLER.get() : RocketryContent.RADIAL_DECOUPLER.get();
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(DecouplerBlock.FACING, facing));
    }
    private static ServerSubLevel assemble(ServerLevel level, BlockPos from, BlockPos to) {
        var crafts = SubLevelContainer.getContainer(level);
        var before = new HashSet<>(crafts.getAllSubLevels());
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ()));
        for (var made : crafts.getAllSubLevels())
            if (!before.contains(made) && made instanceof ServerSubLevel craft) {
                CraftGravity.exempt(craft, true);
                return craft;
            }
        throw new GameTestAssertException("Sable did not make the rocket a craft");
    }
    private static void force(ServerLevel level, BlockPos at, boolean loaded) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, loaded);
    }
    private static ServerPlayer someone(ServerLevel level, String name) {
        return FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
    }

    private static final double OWN = 256;
    private static List<ServerSubLevel> since(ServerLevel level, Set<?> before, BlockPos... near) {
        List<ServerSubLevel> made = new ArrayList<>();
        for (var sub : SubLevelContainer.getContainer(level).getAllSubLevels())
            if (!before.contains(sub) && sub instanceof ServerSubLevel craft && !craft.isRemoved()) {
                var at = craft.logicalPose().position();
                for (BlockPos spot : near)
                    if (at.distanceSquared(spot.getX() + 0.5, spot.getY() + 0.5, spot.getZ() + 0.5) < OWN * OWN) {
                        made.add(craft);
                        break;
                    }
            }
        return made;
    }
    @Nullable private static ServerSubLevel find(ServerLevel level, UUID id) {
        return SubLevelContainer.getContainer(level).getSubLevel(id) instanceof ServerSubLevel craft && !craft.isRemoved() ? craft : null;
    }
    private static void remove(@Nullable ServerSubLevel craft) {
        if (craft != null && !craft.isRemoved()) SubLevelContainer.getContainer(craft.getLevel()).removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
    }
    private static boolean on(BlockEntity part, ServerSubLevel craft) {
        return SableCompanion.INSTANCE.getContaining(part) == craft;
    }
    private static List<ThrusterBlockEntity> thrustersOn(ServerLevel level, UUID network, ServerSubLevel craft) {
        List<ThrusterBlockEntity> found = new ArrayList<>();
        for (var thruster : RocketNetworks.thrustersOn(level, network)) if (on(thruster, craft)) found.add(thruster);
        return found;
    }
    private static boolean lit(ServerLevel level, UUID network, int count) {
        int firing = 0;
        for (var thruster : RocketNetworks.thrustersOn(level, network)) if (thruster.power() > 0.05f) firing++;
        return firing >= count;
    }
    private static List<DecouplerBlockEntity> decouplersOn(ServerSubLevel craft) {
        List<DecouplerBlockEntity> found = new ArrayList<>();
        for (var decoupler : Coupling.decouplers(craft.getLevel())) if (on(decoupler, craft)) found.add(decoupler);
        return found;
    }
    private static ControlPanelBlockEntity panelOf(ServerLevel level, UUID network) {
        var panel = RocketNetworks.panel(level, network);
        if (panel == null) throw new GameTestAssertException("The rocket's control panel was lost");
        return panel;
    }
    private static Vector3d velocity(ServerSubLevel craft) { return RigidBodyHandle.of(craft).getLinearVelocity(new Vector3d()); }
    private static Vector3d way(ServerSubLevel craft, Direction side) {
        return craft.logicalPose().orientation().transform(new Vector3d(side.getStepX(), side.getStepY(), side.getStepZ()));
    }
    private static Vector3d centre(ServerSubLevel craft) { return new Vector3d(craft.logicalPose().position()); }
    private static double mass(ServerSubLevel craft) {
        var mass = craft.getMassTracker();
        return mass == null || mass.isInvalid() ? Double.NaN : mass.getMass();
    }
    private static void watch(String when, ServerSubLevel kept, List<ServerSubLevel> pieces) {
        var number = NumberFormat.getNumberInstance(Locale.ROOT);
        number.setMaximumFractionDigits(3);
        StringBuilder text = new StringBuilder("COSMOS_TEST: coupling: " + when + ": kept going " + velocity(kept).toString(number) + " spin "
                + spin(kept).toString(number) + " at " + centre(kept).toString(number) + " mass " + mass(kept));
        for (var piece : pieces)
            text.append("; piece going ").append(velocity(piece).toString(number)).append(" spin ").append(spin(piece).toString(number))
                    .append(" at ").append(centre(piece).toString(number)).append(" mass ").append(mass(piece));
        System.out.println(text);
    }
    private static String engines(ServerLevel level, UUID network, ServerSubLevel craft) {
        var box = craft.getPlot().getBoundingBox();
        var known = RocketNetworks.thrustersOn(level, network);
        List<String> found = new ArrayList<>();
        for (BlockPos each : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (!(level.getBlockState(each).getBlock() instanceof ThrusterBlock)) continue;
            found.add(level.getBlockEntity(each) instanceof ThrusterBlockEntity thruster
                    ? String.format(Locale.ROOT, "power %.2f, known %s, on it %s, ticking %s", thruster.power(), known.contains(thruster), on(thruster, craft), level.shouldTickBlocksAt(each))
                    : "no block entity");
        }
        return found.toString();
    }
    private static String enginesNow(ServerLevel level, UUID network, @Nullable ServerSubLevel craft) {
        var panel = RocketNetworks.panel(level, network);
        return "its engines " + (craft == null ? "(no craft)" : engines(level, network, craft) + (craft.isRemoved() ? " (craft removed)" : ""))
                + "; its panel " + (panel == null ? "not known to its network" : String.format(Locale.ROOT, "at throttle %.2f, ignition %s", panel.throttle(), panel.ignition()))
                + "; fuel " + (Fuel.enabled() ? "needed" : "not needed");
    }
    private static String key(Component message) { return message.getContents() instanceof TranslatableContents t ? t.getKey() : message.getString(); }
    private static List<Object> args(Component message) { return message.getContents() instanceof TranslatableContents t ? Arrays.asList(t.getArgs()) : List.of(); }
    private static String told(Component message) { return key(message) + " " + args(message); }
    private static String stages(int[] plan) {
        StringBuilder text = new StringBuilder();
        for (int stage : plan) text.append(text.isEmpty() ? "" : ", ").append(stage & 0xFFFF).append(" stack + ").append(stage >>> 16).append(" radial");
        return "[" + text + "]";
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void space_drops_the_spent_stage_its_engine_cuts_out_and_its_crew_goes_with_it(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 32);
        force(space, at, true);
        UUID[] network = new UUID[1], id = new UUID[1];
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Set<Object> before = new HashSet<>();
        List<ServerSubLevel> dropped = new ArrayList<>();
        ServerPlayer pilot = someone(space, "coupling-pilot"), rider = someone(space, "coupling-rider");
        double[] apart = new double[1];
        new TestSteps(helper, 580, () -> {
            remove(craft[0]);
            for (var each : dropped) remove(each);
            DeckSpot.forget(pilot.getUUID());
            DeckSpot.forget(rider.getUUID());
            force(space, at, false);
        })
                .then("the rocket built", 20, () -> {
                    planks(space, at, 0);
                    space.setBlockAndUpdate(at.offset(1, 0, 3), Blocks.OAK_PLANKS.defaultBlockState());
                    for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) decoupler(space, at.offset(x, 1, z), DecouplerBlock.Kind.STACK, Direction.UP);
                    planks(space, at, 2);
                    var panel = panel(space, at.offset(1, 3, 1));
                    network[0] = panel.network();
                    thruster(space, at.offset(1, -1, 1), network[0]);
                    thruster(space, at.offset(-1, 2, 1), network[0]);
                    thruster(space, at.offset(3, 2, 1), network[0]);
                    panel.setControls(0.1f, true);
                    craft[0] = assemble(space, at.offset(-1, -1, 0), at.offset(3, 3, 3));
                    id[0] = craft[0].getUniqueId();
                    before.addAll(SubLevelContainer.getContainer(space).getAllSubLevels());
                })
                .then("its engines lit; Space", 5, () -> lit(space, network[0], 3), () -> enginesNow(space, network[0], craft[0]), () -> {
                    var panel = panelOf(space, network[0]);
                    BlockPos p = panel.getBlockPos();
                    BlockPos off = p.subtract(at.offset(1, 3, 1)), ledge = at.offset(1, 0, 3).offset(off);
                    var stages = SableCoupling.stages(panel);
                    panel.restage();
                    System.out.println("COSMOS_TEST: coupling: a two-stage rocket of mass " + mass(craft[0]) + ": stages " + stages(panel.stages()));
                    helper.assertTrue(stages.size() == 1 && stages.getFirst().size() == 9, "The rocket must have one stage of its nine stack decouplers: " + stages.size());
                    helper.assertTrue(Arrays.equals(panel.stages(), new int[] {9}), "The instruments must show one stage of nine stack decouplers: " + stages(panel.stages()));
                    DeckSpot.told(pilot, new DeckSpot(id[0], p.getX() + 0.5, p.getY(), p.getZ() + 1.5));
                    DeckSpot.told(rider, new DeckSpot(id[0], ledge.getX() + 0.5, ledge.getY() + 1, ledge.getZ() + 0.5));
                    Vector3d feet = craft[0].logicalPose().transformPosition(new Vector3d(p.getX() + 0.5, p.getY(), p.getZ() + 1.5));
                    pilot.setPos(feet.x, feet.y, feet.z);
                    panel.setPilot(pilot.getUUID());
                    RocketControl.stage(pilot, p);
                    dropped.addAll(since(space, before, at));
                    watch("Space, at once", craft[0], dropped);
                    helper.assertTrue(dropped.size() == 1, "Space must drop the lower stage as one craft of its own: " + dropped.size() + " made");
                    var stage = dropped.getFirst();
                    Vector3d riderSpot = DeckSpot.spot(rider, stage.getUniqueId());
                    System.out.println("COSMOS_TEST: coupling: Space dropped a stage of mass " + mass(stage) + " (the rocket left " + mass(craft[0])
                            + "); the rider's deck now on " + DeckSpot.craft(rider) + " (the stage " + stage.getUniqueId() + ") at " + riderSpot + ", the pilot's on " + DeckSpot.craft(pilot));
                    helper.assertTrue(find(space, id[0]) == craft[0] && on(panel, craft[0]), "The upper stage, with the panel, must keep the craft");
                    helper.assertTrue(stage.getUniqueId().equals(DeckSpot.craft(rider)) && riderSpot != null
                                    && space.getBlockState(BlockPos.containing(riderSpot.x, riderSpot.y - 0.5, riderSpot.z)).is(Blocks.OAK_PLANKS),
                            "The one on the ledge must be held on the dropped stage now, on its ledge: " + DeckSpot.craft(rider) + " at " + riderSpot);
                    helper.assertTrue(id[0].equals(DeckSpot.craft(pilot)), "The one at the panel must stay on the rocket: " + DeckSpot.craft(pilot));
                    helper.assertTrue(SableCoupling.keptApart(craft[0], stage), "The stage and the rocket must be kept from bumping each other as they part");
                })
                .then("a tick on", 1, () -> watch("a tick after Space", craft[0], dropped))
                .then("the dropped engine out", 1, () -> {
                    watch("two ticks after Space", craft[0], dropped);
                    var stage = dropped.getFirst();
                    var lowerDecouplers = decouplersOn(stage);
                    helper.assertTrue(lowerDecouplers.size() == 9 && lowerDecouplers.stream().allMatch(DecouplerBlockEntity::fired),
                            "The nine decouplers must have gone with the lower stage, fired: " + lowerDecouplers.size());
                    helper.assertTrue(thrustersOn(space, network[0], stage).size() == 1 && thrustersOn(space, network[0], craft[0]).size() == 2,
                            "The lower stage's engine must have gone with it, the upper's two stayed");
                    float lower = thrustersOn(space, network[0], stage).getFirst().power();
                    float upper = Float.MAX_VALUE;
                    for (var thruster : thrustersOn(space, network[0], craft[0])) upper = Math.min(upper, thruster.power());
                    System.out.println("COSMOS_TEST: coupling: two ticks after Space the dropped stage's engine fires at " + lower + ", the rocket's at " + upper);
                    helper.assertTrue(lower == 0, "The dropped stage's engine must cut out at once: " + lower);
                    helper.assertTrue(upper > 0.05f, "The rocket's own engines must burn on: " + upper);
                    panelOf(space, network[0]).setControls(0, true);
                })
                .then("parted", 6, () -> {
                    watch("eight ticks after Space", craft[0], dropped);
                    var stage = dropped.getFirst();
                    Vector3d relative = velocity(stage).sub(velocity(craft[0])), up = way(craft[0], Direction.UP);
                    double along = relative.dot(up);
                    double sideways = new Vector3d(relative).sub(new Vector3d(up).mul(along)).length();
                    apart[0] = centre(stage).distance(centre(craft[0]));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: coupling: the dropped stage moves %.2f blocks a second along the rocket's up from it (%.2f sideways); %.2f apart",
                            along, sideways, apart[0]));
                    helper.assertTrue(along < -1.6 && along > -2.8, "The stage must part from the rocket at about the stack decouplers' 2 blocks a second, down: " + along);
                    helper.assertTrue(sideways < 0.5, "It must part straight down along the rocket: " + sideways + " sideways");
                })
                .then("drifting apart; none left", 20, () -> !SableCoupling.keptApart(craft[0], dropped.getFirst()), () -> {
                    double now = centre(dropped.getFirst()).distance(centre(craft[0]));
                    var panel = panelOf(space, network[0]);
                    Component next = Coupling.stage(panel);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: coupling: a second on, %.2f apart (%.2f before); Space again: %s", now, apart[0], key(next)));
                    helper.assertTrue(now > apart[0] + 1.2, "The stage must drift on away from the rocket: " + apart[0] + " then " + now);
                    helper.assertTrue(!SableCoupling.keptApart(craft[0], dropped.getFirst()), "Clear of each other, the stage and the rocket must be free to bump again");
                    helper.assertTrue(SableCoupling.stages(panel).isEmpty() && key(next).equals("message.beyondthecosmos.stage_none"), "No stage must be left: " + key(next));
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void radial_decouplers_drop_both_boosters_whole_and_the_core_burns_on(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 33);
        force(space, at, true);
        UUID[] network = new UUID[1], id = new UUID[1];
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Set<Object> before = new HashSet<>();
        List<ServerSubLevel> dropped = new ArrayList<>();
        new TestSteps(helper, 380, () -> {
            remove(craft[0]);
            for (var each : dropped) remove(each);
            force(space, at, false);
        })
                .then("the rocket built", 20, () -> {
                    network[0] = boosterRocket(space, at, craft, 0);
                    id[0] = craft[0].getUniqueId();
                    before.addAll(SubLevelContainer.getContainer(space).getAllSubLevels());
                })
                .then("its engines lit; Space", 5, () -> lit(space, network[0], 3), () -> enginesNow(space, network[0], craft[0]), () -> {
                    var panel = panelOf(space, network[0]);
                    int[] plan = SableCoupling.plan(panel);
                    Component said = Coupling.stage(panel);
                    dropped.addAll(since(space, before, at));
                    watch("boosters dropped, at once", craft[0], dropped);
                    System.out.println("COSMOS_TEST: coupling: a core with two boosters, mass " + mass(craft[0]) + ": stages " + stages(plan) + "; Space: "
                            + key(said) + " " + args(said) + "; " + dropped.size() + " crafts made, of mass " + dropped.stream().map(CouplingGameTests::mass).toList());
                    helper.assertTrue(Arrays.equals(plan, new int[] {4 << 16}), "The rocket must have one stage of four radial decouplers: " + stages(plan));
                    helper.assertTrue(key(said).equals("message.beyondthecosmos.stage_dropped_last") && args(said).equals(List.of(2, 10)),
                            "Space must say both boosters dropped, ten blocks, the last stage: " + key(said) + " " + args(said));
                    helper.assertTrue(dropped.size() == 2 && find(space, id[0]) == craft[0] && on(panel, craft[0]), "Both boosters must be crafts of their own, the core keeping the craft");
                    for (var booster : dropped)
                        helper.assertTrue(SableCoupling.keptApart(craft[0], booster), "Each booster and the core must be kept from bumping each other as they part");
                })
                .then("a tick on", 1, () -> {
                    watch("boosters dropped, a tick on", craft[0], dropped);
                    for (var booster : dropped) System.out.println("COSMOS_TEST: coupling: a tick after Space, a booster's engines: " + engines(space, network[0], booster));
                })
                .then("the boosters' engines out", 1, () -> dropped.stream().allMatch(booster -> thrustersOn(space, network[0], booster).size() == 1), () -> {
                    watch("boosters dropped, their engines known", craft[0], dropped);
                    for (var booster : dropped)
                        helper.assertTrue(thrustersOn(space, network[0], booster).size() == 1, "Each booster must have taken its engine");
                    float core = thrustersOn(space, network[0], craft[0]).getFirst().power(), boosters = 0;
                    for (var booster : dropped) boosters = Math.max(boosters, thrustersOn(space, network[0], booster).getFirst().power());
                    System.out.println("COSMOS_TEST: coupling: two ticks after Space the boosters' engines fire at " + boosters + ", the core's at " + core);
                    helper.assertTrue(boosters == 0, "The dropped boosters' engines must cut out at once: " + boosters);
                    helper.assertTrue(core > 0.05f, "The core's engine must burn on: " + core);
                })
                .then("clear of each other", 4, () -> dropped.stream().noneMatch(booster -> SableCoupling.keptApart(craft[0], booster)),
                        () -> "still kept from bumping each other", () -> watch("boosters dropped, clear of the core", craft[0], dropped))
                .then("parted", 2, () -> {
                    watch("boosters dropped, parted", craft[0], dropped);
                    double[] parting = partingOf(craft[0], dropped);
                    List<String> speeds = new ArrayList<>();
                    for (int k = 0; k < dropped.size(); k++) speeds.add(String.format(Locale.ROOT, "%.2f", parting[k]));
                    double sideways = parting[dropped.size()];
                    System.out.println("COSMOS_TEST: coupling: the boosters come away at " + speeds + " blocks a second; the core goes " + sideways + " sideways");
                    for (int k = 0; k < dropped.size(); k++)
                        helper.assertTrue(parting[k] > 2.8 && parting[k] < 4.2, "Each booster must come away sideways at about the radial decouplers' 3.5 blocks a second: " + parting[k]);
                    helper.assertTrue(sideways < 0.4, "Pushed equally either side, the core must go on straight: " + sideways + " sideways");
                })
                .start();
    }

    private static UUID boosterRocket(ServerLevel space, BlockPos at, ServerSubLevel[] craft, int k) {
        for (int y = 0; y < 4; y++) for (int x = -2; x <= 2; x += 2) space.setBlockAndUpdate(at.offset(x, y, 0), Blocks.OAK_PLANKS.defaultBlockState());
        var panel = panel(space, at.offset(0, 4, 0));
        UUID network = panel.network();
        for (int x = -2; x <= 2; x += 2) thruster(space, at.offset(x, -1, 0), network);
        for (int y = 1; y <= 3; y += 2) {
            decoupler(space, at.offset(1, y, 0), DecouplerBlock.Kind.RADIAL, Direction.EAST);
            decoupler(space, at.offset(-1, y, 0), DecouplerBlock.Kind.RADIAL, Direction.WEST);
        }
        panel.setControls(0.1f, true);
        craft[k] = assemble(space, at.offset(-2, -1, 0), at.offset(2, 4, 0));
        return network;
    }
    private static double[] partingOf(ServerSubLevel core, List<ServerSubLevel> boosters) {
        Vector3d going = velocity(core), east = way(core, Direction.EAST), up = way(core, Direction.UP);
        double[] parting = new double[boosters.size() + 1];
        for (int k = 0; k < boosters.size(); k++) {
            Vector3d relative = velocity(boosters.get(k)).sub(going);
            double side = new Vector3d(centre(boosters.get(k))).sub(centre(core)).dot(east) > 0 ? 1 : -1;
            parting[k] = relative.dot(east) * side;
        }
        parting[boosters.size()] = new Vector3d(going).sub(new Vector3d(up).mul(going.dot(up))).length();
        return parting;
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void eight_rockets_far_out_all_drop_their_boosters_cleanly(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        int count = 8;
        BlockPos[] at = new BlockPos[count];
        for (int k = 0; k < count; k++) at[k] = AeronauticsGameTests.quiet(space, 50 + k);
        for (BlockPos spot : at) force(space, spot, true);
        UUID[] network = new UUID[count];
        ServerSubLevel[] craft = new ServerSubLevel[count];
        Set<Object> before = new HashSet<>();
        List<List<ServerSubLevel>> dropped = new ArrayList<>();
        var steps = new TestSteps(helper, 380, () -> {
            for (var each : craft) remove(each);
            for (var each : dropped) for (var booster : each) remove(booster);
            for (BlockPos spot : at) force(space, spot, false);
        })
                .then("eight rockets built", 20, () -> {
                    for (int k = 0; k < count; k++) network[k] = boosterRocket(space, at[k], craft, k);
                    before.addAll(SubLevelContainer.getContainer(space).getAllSubLevels());
                });
        for (int k = 0; k < count; k++) {
            int rocket = k;
            steps.then(rocket == 0 ? "their engines lit; Space at the first" : "Space at rocket " + rocket, rocket == 0 ? 5 : 1, () -> {
                if (rocket > 0) return true;
                for (UUID each : network) if (!lit(space, each, 3)) return false;
                return true;
            }, () -> {
                List<String> unlit = new ArrayList<>();
                for (int r = 0; r < count; r++) if (!lit(space, network[r], 3)) unlit.add("rocket " + r + ": " + enginesNow(space, network[r], craft[r]));
                return String.join("; ", unlit);
            }, () -> {
                Coupling.stage(panelOf(space, network[rocket]));
                var boosters = since(space, before, at[rocket]);
                dropped.add(boosters);
                watch("rocket " + rocket + ", boosters dropped", craft[rocket], boosters);
                helper.assertTrue(boosters.size() == 2, "Each rocket must drop its two boosters: rocket " + rocket + " made " + boosters.size());
                for (var booster : boosters)
                    helper.assertTrue(SableCoupling.keptApart(craft[rocket], booster), "Each booster and its core must be kept from bumping each other as they part: rocket " + rocket);
            });
        }
        steps
                .then("all clear of their cores", 4, () -> {
                    for (int k = 0; k < count; k++) for (var booster : dropped.get(k)) if (SableCoupling.keptApart(craft[k], booster)) return false;
                    return true;
                }, () -> {
                    List<String> held = new ArrayList<>();
                    for (int k = 0; k < count; k++) for (var booster : dropped.get(k)) if (SableCoupling.keptApart(craft[k], booster)) held.add("rocket " + k);
                    return "still kept from bumping: " + String.join(", ", held);
                }, () -> {})
                .then("parted", 2, () -> {
                    List<String> wrong = new ArrayList<>(), seen = new ArrayList<>();
                    for (int k = 0; k < count; k++) {
                        watch("rocket " + k + ", parted", craft[k], dropped.get(k));
                        double[] parting = partingOf(craft[k], dropped.get(k));
                        seen.add(String.format(Locale.ROOT, "%.2f/%.2f (%.2f)", parting[0], parting[1], parting[2]));
                        for (int b = 0; b < 2; b++)
                            if (!(parting[b] > 2.8 && parting[b] < 4.2)) wrong.add("rocket " + k + "'s booster " + b + " came away at " + parting[b]);
                        if (!(parting[2] < 0.4)) wrong.add("rocket " + k + "'s core went " + parting[2] + " sideways");
                    }
                    System.out.println("COSMOS_TEST: coupling: eight rockets far out: the boosters come away at " + seen + " blocks a second (the cores sideways)");
                    helper.assertTrue(wrong.isEmpty(), "Every booster must come away at about 3.5 blocks a second, every core go on straight: " + String.join("; ", wrong));
                })
                .start();
    }

    private static double along(ServerSubLevel rocket, ServerSubLevel stage) {
        return centre(stage).sub(centre(rocket)).dot(way(rocket, Direction.UP));
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void a_stage_the_rocket_is_slowed_onto_is_bumped_not_passed_through(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 49);
        force(space, at, true);
        UUID[] network = new UUID[1];
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Set<Object> before = new HashSet<>();
        List<ServerSubLevel> dropped = new ArrayList<>();
        double[] start = new double[1], deepest = {Double.NEGATIVE_INFINITY}, farthest = {Double.POSITIVE_INFINITY};
        int[] ticks = new int[1], letBe = {-1}, closedBefore = new int[1];
        new TestSteps(helper, 280, () -> {
            remove(craft[0]);
            for (var each : dropped) remove(each);
            force(space, at, false);
        })
                .then("the rocket built", 20, () -> {
                    planks(space, at, 0);
                    for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) decoupler(space, at.offset(x, 1, z), DecouplerBlock.Kind.STACK, Direction.UP);
                    planks(space, at, 2);
                    network[0] = panel(space, at.offset(1, 3, 1)).network();
                    craft[0] = assemble(space, at, at.offset(2, 3, 2));
                    before.addAll(SubLevelContainer.getContainer(space).getAllSubLevels());
                })
                .then("the lower stage dropped", 5, () -> {
                    var decouplers = decouplersOn(craft[0]);
                    helper.assertTrue(decouplers.size() == 9, "The rocket must hold its nine stack decouplers: " + decouplers.size());
                    closedBefore[0] = SableCoupling.closedIn;
                    SableCoupling.fire(craft[0], decouplers, panelOf(space, network[0]).getBlockPos());
                    dropped.addAll(since(space, before, at));
                    helper.assertTrue(dropped.size() == 1, "The lower stage must drop as one craft of its own: " + dropped.size() + " made");
                    helper.assertTrue(SableCoupling.keptApart(craft[0], dropped.getFirst()), "The stage and the rocket must be kept from bumping as they part");
                    start[0] = along(craft[0], dropped.getFirst());
                    watch("the stage dropped", craft[0], dropped);
                })
                .then("the rocket slowed onto it for two seconds", 1, () -> {
                    var stage = dropped.getFirst();
                    if (craft[0].isRemoved() || stage.isRemoved()) return true;
                    double now = along(craft[0], stage) - start[0];
                    deepest[0] = Math.max(deepest[0], now);
                    farthest[0] = Math.min(farthest[0], now);
                    if (letBe[0] < 0 && !SableCoupling.keptApart(craft[0], stage)) letBe[0] = ticks[0];
                    RigidBodyHandle.of(craft[0]).addLinearAndAngularVelocity(way(craft[0], Direction.UP).mul(-1.0), new Vector3d());
                    return ++ticks[0] >= 40;
                }, () -> {
                    var stage = dropped.getFirst();
                    watch("two seconds on", craft[0], dropped);
                    double closing = velocity(stage).sub(velocity(craft[0])).dot(way(craft[0], Direction.UP));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: coupling: a stage the rocket was slowed onto: it came away %.2f blocks, then at most %.2f into the rocket "
                                    + "past where it came away; let bump %d ticks after the drop (%d let go for closing); two seconds on, %.2f blocks a second along the rocket's up from it",
                            -farthest[0], deepest[0], letBe[0], SableCoupling.closedIn - closedBefore[0], closing));
                    helper.assertTrue(farthest[0] < -0.02, "The stage must first come away from the rocket: " + farthest[0]);
                    helper.assertTrue(letBe[0] >= 0 && letBe[0] <= 10, "Once they came back together the stage and the rocket must be let bump (within half a second): "
                            + (letBe[0] < 0 ? "still kept apart" : letBe[0] + " ticks"));
                    helper.assertTrue(deepest[0] < 0.5, "The rocket must bump the stage, not pass through it: the stage came " + deepest[0] + " blocks into it");
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 500)
    public static void stages_go_boosters_first_then_bottom_up(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 34), other = AeronauticsGameTests.quiet(space, 35);
        force(space, at, true);
        force(space, other, true);
        UUID[] network = new UUID[2], id = new UUID[2];
        ServerSubLevel[] craft = new ServerSubLevel[2];
        Set<Object> before = new HashSet<>();
        List<ServerSubLevel> dropped = new ArrayList<>();
        List<String> said = new ArrayList<>();
        new TestSteps(helper, 480, () -> {
            for (var each : craft) remove(each);
            for (var each : dropped) remove(each);
            force(space, at, false);
            force(space, other, false);
        })
                .then("the rockets built", 20, () -> {
                    for (int k = 0; k < 2; k++) {
                        BlockPos base = k == 0 ? at : other;
                        planks(space, base, 3);
                        decoupler(space, base.offset(1, 4, 1), DecouplerBlock.Kind.STACK, Direction.UP);
                        planks(space, base, 5);
                        planks(space, base, 6);
                        decoupler(space, base.offset(1, 7, 1), DecouplerBlock.Kind.STACK, Direction.UP);
                        planks(space, base, 8);
                        var panel = panel(space, base.offset(1, 9, 1));
                        network[k] = panel.network();
                        thruster(space, base.offset(1, 2, 1), network[k]);
                        int on = k == 0 ? 3 : 6, from = k == 0 ? 2 : 4;
                        decoupler(space, base.offset(3, on, 1), DecouplerBlock.Kind.RADIAL, Direction.EAST);
                        decoupler(space, base.offset(-1, on, 1), DecouplerBlock.Kind.RADIAL, Direction.WEST);
                        for (int y = from; y < from + 4; y++) {
                            space.setBlockAndUpdate(base.offset(4, y, 1), Blocks.OAK_PLANKS.defaultBlockState());
                            space.setBlockAndUpdate(base.offset(-2, y, 1), Blocks.OAK_PLANKS.defaultBlockState());
                        }
                        craft[k] = assemble(space, base.offset(-2, 2, 0), base.offset(4, 9, 2));
                        id[k] = craft[k].getUniqueId();
                    }
                    before.addAll(SubLevelContainer.getContainer(space).getAllSubLevels());
                })
                .then("their stages; the first", 5, () -> {
                    int[] first = SableCoupling.plan(panelOf(space, network[0])), second = SableCoupling.plan(panelOf(space, network[1]));
                    System.out.println("COSMOS_TEST: coupling: stages with the boosters on the bottom stage " + stages(first) + ", on the middle one " + stages(second));
                    helper.assertTrue(Arrays.equals(first, new int[] {2 << 16, 1, 1}),
                            "With the boosters on the bottom stage, they must go first, then the bottom stage, then the middle one: " + stages(first));
                    helper.assertTrue(Arrays.equals(second, new int[] {1, 2 << 16, 1}),
                            "With the boosters on the middle stage, the bottom stage (lower, as far from the panel) must go first: " + stages(second));
                    Component firstOther = Coupling.stage(panelOf(space, network[1]));
                    said.add(told(Coupling.stage(panelOf(space, network[0]))));
                    System.out.println("COSMOS_TEST: coupling: Space at the second rocket: " + told(firstOther));
                    helper.assertTrue(told(firstOther).equals("message.beyondthecosmos.stage_dropped [1, 11, 2]"),
                            "At the second rocket the first press must drop its bottom stage alone (eleven blocks), two stages left: " + told(firstOther));
                })
                .then("the second", 5, () -> said.add(told(Coupling.stage(panelOf(space, network[0])))))
                .then("the third", 5, () -> said.add(told(Coupling.stage(panelOf(space, network[0])))))
                .then("none left", 5, () -> {
                    said.add(told(Coupling.stage(panelOf(space, network[0]))));
                    dropped.addAll(since(space, before, at, other));
                    System.out.println("COSMOS_TEST: coupling: Space four times at the first rocket: " + said + "; " + dropped.size() + " crafts made in all");
                    helper.assertTrue(said.get(0).equals("message.beyondthecosmos.stage_dropped [2, 8, 2]"),
                            "The first press must drop both boosters (eight blocks), two stages left: " + said.get(0));
                    helper.assertTrue(said.get(1).equals("message.beyondthecosmos.stage_dropped [1, 13, 1]"),
                            "The second must drop the bottom stage (its engine and its decouplers with it: thirteen blocks), one left: " + said.get(1));
                    helper.assertTrue(said.get(2).equals("message.beyondthecosmos.stage_dropped_last [1, 19]"),
                            "The third must drop the middle stage (nineteen blocks), the last: " + said.get(2));
                    helper.assertTrue(said.get(3).equals("message.beyondthecosmos.stage_none []"), "Then none must be left: " + said.get(3));
                    helper.assertTrue(dropped.size() == 5, "The first rocket's boosters and two stages, and the second's bottom stage, must be crafts of their own: " + dropped.size());
                    helper.assertTrue(find(space, id[0]) == craft[0] && on(panelOf(space, network[0]), craft[0]), "The top stage must have kept the craft");
                    int left = 0;
                    var box = craft[0].getPlot().getBoundingBox();
                    for (BlockPos each : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
                        if (!space.getBlockState(each).isAir()) left++;
                    helper.assertTrue(left == 10, "Only the top stage must be left: its nine planks and the panel, not " + left + " blocks");
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void a_redstone_pulse_fires_one_decoupler_and_gunpowder_arms_it_again(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 36);
        force(space, at, true);
        UUID[] network = new UUID[1], id = new UUID[1];
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Set<Object> before = new HashSet<>();
        List<ServerSubLevel> dropped = new ArrayList<>();
        new TestSteps(helper, 380, () -> {
            remove(craft[0]);
            for (var each : dropped) remove(each);
            force(space, at, false);
        })
                .then("the craft built", 20, () -> {
                    planks(space, at, 0);
                    decoupler(space, at.offset(1, 1, 1), DecouplerBlock.Kind.STACK, Direction.UP);
                    planks(space, at, 2);
                    network[0] = panel(space, at.offset(1, 3, 1)).network();
                    craft[0] = assemble(space, at, at.offset(2, 3, 2));
                    id[0] = craft[0].getUniqueId();
                    before.addAll(SubLevelContainer.getContainer(space).getAllSubLevels());
                })
                .then("a pulse", 5, () -> {
                    var decoupler = decouplersOn(craft[0]).getFirst();
                    Component told = Coupling.describe(decoupler);
                    space.setBlockAndUpdate(decoupler.getBlockPos().below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                    dropped.addAll(since(space, before, at));
                    watch("a pulse, at once", craft[0], dropped);
                    System.out.println("COSMOS_TEST: coupling: the decoupler said " + key(told) + " " + args(told) + "; a block of redstone under it made " + dropped.size() + " crafts");
                    helper.assertTrue(key(told).equals("message.beyondthecosmos.decoupler_stage") && args(told).equals(List.of(1, 1)),
                            "Armed, the decoupler must say it drops with stage 1 of 1: " + key(told) + " " + args(told));
                    helper.assertTrue(dropped.size() == 1 && find(space, id[0]) == craft[0] && on(panelOf(space, network[0]), craft[0]),
                            "The pulse must drop the lower stage as a craft of its own, the panel's part keeping the craft: " + dropped.size());
                    var stage = dropped.getFirst();
                    var box = stage.getPlot().getBoundingBox();
                    boolean redstone = false;
                    for (BlockPos each : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
                        redstone |= space.getBlockState(each).is(Blocks.REDSTONE_BLOCK);
                    helper.assertTrue(redstone, "The redstone under the decoupler must have gone with the lower stage");
                })
                .then("a tick on", 1, () -> watch("a pulse, a tick on", craft[0], dropped))
                .then("parted; armed again", 5, () -> {
                    watch("a pulse, six ticks on", craft[0], dropped);
                    var stage = dropped.getFirst();
                    double along = velocity(stage).sub(velocity(craft[0])).dot(way(craft[0], Direction.UP));
                    var decoupler = decouplersOn(stage).getFirst();
                    Component fired = Coupling.describe(decoupler);
                    ServerPlayer someone = someone(space, "coupling-armourer");
                    ItemStack gunpowder = new ItemStack(Items.GUNPOWDER, 3);
                    someone.setItemInHand(InteractionHand.MAIN_HAND, gunpowder);
                    BlockPos pos = decoupler.getBlockPos();
                    space.getBlockState(pos).useItemOn(gunpowder, space, someone, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
                    var armed = (DecouplerBlockEntity) space.getBlockEntity(pos);
                    Component told = Coupling.describe(armed);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: coupling: the stage parts at %.2f blocks a second; its decoupler said %s, then, gunpowder used (%d left), %s",
                            along, key(fired), gunpowder.getCount(), key(told)));
                    helper.assertTrue(along < -1.6 && along > -2.4, "The stage must part at about the stack decoupler's 2 blocks a second, down: " + along);
                    helper.assertTrue(key(fired).equals("message.beyondthecosmos.decoupler_fired"), "Fired, the decoupler must say so: " + key(fired));
                    helper.assertTrue(!armed.fired() && gunpowder.getCount() == 2, "Gunpowder must arm it again, one used: " + armed.fired() + ", " + gunpowder.getCount() + " left");
                    helper.assertTrue(key(told).equals("message.beyondthecosmos.decoupler_no_panel"), "Armed on a craft with no control panel, it must say so: " + key(told));
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 500)
    public static void many_stages_far_out_part_without_a_second_push(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos middle = AeronauticsGameTests.quiet(space, 58);
        force(space, middle, true);
        int count = 72;
        BlockPos[] at = new BlockPos[count];
        for (int k = 0; k < count; k++) at[k] = middle.offset(12 * (k % 6) - 30, 40 * (k / 36), 12 * (k / 6 % 6) - 30);
        ServerSubLevel[] craft = new ServerSubLevel[count], stage = new ServerSubLevel[count];
        int[] pulsed = new int[count], freed = new int[count], tick = {0};
        boolean[] told = new boolean[count];
        for (int t = 1; t <= 480; t++) helper.runAfterDelay(t, () -> {
            tick[0]++;
            for (int k = 0; k < count; k++) {
                if (stage[k] == null || stage[k].isRemoved() || craft[k].isRemoved()) continue;
                if (pulsed[k] == 0) pulsed[k] = tick[0];
                if (freed[k] == 0 && !SableCoupling.keptApart(craft[k], stage[k])) freed[k] = tick[0];
                double along = velocity(stage[k]).sub(velocity(craft[k])).dot(way(craft[k], Direction.UP));
                if (told[k] || along < -1.98 && along > -2.02 && spin(craft[k]).length() < 0.02 && spin(stage[k]).length() < 0.02) continue;
                told[k] = true;
                watch(String.format(Locale.ROOT, "craft %d pushed again %d ticks on, let touch %s, %d let go closing", k, tick[0] - pulsed[k],
                        freed[k] == 0 ? "not yet" : (freed[k] - pulsed[k]) + " ticks on", SableCoupling.closedIn), craft[k], List.of(stage[k]));
            }
        });
        var steps = new TestSteps(helper, 480, () -> {
            for (var each : craft) remove(each);
            for (var each : stage) remove(each);
            force(space, middle, false);
        });
        for (int from = 0; from < count; from += 12) {
            int first = from;
            steps.then("crafts from " + first + " built", first == 0 ? 20 : 1, () -> {
                for (int k = first; k < first + 12; k++) {
                    planks(space, at[k], 0);
                    decoupler(space, at[k].offset(1, 1, 1), DecouplerBlock.Kind.STACK, Direction.UP);
                    planks(space, at[k], 2);
                    panel(space, at[k].offset(1, 3, 1));
                    craft[k] = assemble(space, at[k], at[k].offset(2, 3, 2));
                }
            });
        }
        for (int from = 0; from < count; from++) {
            int k = from;
            steps.then("the pulse at craft " + k, k == 0 ? 5 : 1, () -> {
                Set<Object> before = new HashSet<>(SubLevelContainer.getContainer(space).getAllSubLevels());
                space.setBlockAndUpdate(decouplersOn(craft[k]).getFirst().getBlockPos().below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                var made = since(space, before, middle);
                helper.assertTrue(made.size() == 1, "Each pulse must drop one stage: craft " + k + " made " + made.size());
                stage[k] = made.getFirst();
            });
        }
        steps.then("all let touch again", 4, () -> {
            for (int k = 0; k < count; k++) if (SableCoupling.keptApart(craft[k], stage[k])) return false;
            return true;
        }, () -> {}).then("parted", 4, () -> {
            List<String> wrong = new ArrayList<>();
            for (int k = 0; k < count; k++) {
                double along = velocity(stage[k]).sub(velocity(craft[k])).dot(way(craft[k], Direction.UP));
                if (along < -1.9 && along > -2.1 && spin(craft[k]).length() < 0.05) continue;
                wrong.add(String.format(Locale.ROOT, "craft %d %.2f", k, along));
                watch("craft " + k + " of many", craft[k], List.of(stage[k]));
            }
            System.out.println("COSMOS_TEST: coupling: of " + count + " stages far out " + wrong.size() + " got a second push: " + wrong);
            helper.assertTrue(wrong.isEmpty(), "Every stage must part at 2 blocks a second, no turn given: " + String.join("; ", wrong));
        }).start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void a_decoupler_whose_sides_other_blocks_join_parts_nothing(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 37);
        force(space, at, true);
        UUID[] network = new UUID[1];
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Set<Object> before = new HashSet<>();
        List<ServerSubLevel> dropped = new ArrayList<>();
        new TestSteps(helper, 280, () -> {
            remove(craft[0]);
            for (var each : dropped) remove(each);
            force(space, at, false);
        })
                .then("the craft built", 20, () -> {
                    planks(space, at, 0);
                    decoupler(space, at.offset(1, 1, 1), DecouplerBlock.Kind.STACK, Direction.UP);
                    space.setBlockAndUpdate(at.offset(0, 1, 0), Blocks.OAK_PLANKS.defaultBlockState());
                    planks(space, at, 2);
                    network[0] = panel(space, at.offset(1, 3, 1)).network();
                    craft[0] = assemble(space, at, at.offset(2, 3, 2));
                    before.addAll(SubLevelContainer.getContainer(space).getAllSubLevels());
                })
                .then("no stage; a pulse", 5, () -> {
                    var panel = panelOf(space, network[0]);
                    var decoupler = decouplersOn(craft[0]).getFirst();
                    var stages = SableCoupling.stages(panel);
                    Component told = Coupling.describe(decoupler), next = Coupling.stage(panel);
                    space.setBlockAndUpdate(decoupler.getBlockPos().below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                    dropped.addAll(since(space, before, at));
                    var after =(DecouplerBlockEntity) space.getBlockEntity(decoupler.getBlockPos());
                    System.out.println("COSMOS_TEST: coupling: a decoupler joined round by a plank: " + stages.size() + " stages; it said " + key(told) + ", Space " + key(next)
                            + "; a pulse made " + dropped.size() + " crafts, the decoupler fired " + (after != null && after.fired()));
                    helper.assertTrue(stages.isEmpty() && key(next).equals("message.beyondthecosmos.stage_none"), "No stage must count it: " + stages.size() + ", " + key(next));
                    helper.assertTrue(key(told).equals("message.beyondthecosmos.decoupler_no_stage"), "It must say it holds nothing to drop: " + key(told));
                    helper.assertTrue(dropped.isEmpty(), "Fired, it must part nothing: " + dropped.size() + " crafts made");
                    helper.assertTrue(after != null && after.fired(), "The pulse must have fired it all the same (spent)");
                })
                .start();
    }

    private static void port(ServerLevel level, BlockPos pos, Direction facing) {
        level.setBlockAndUpdate(pos, RocketryContent.DOCKING_PORT.get().defaultBlockState().setValue(DockingPortBlock.FACING, facing));
    }
    private static void rcs(ServerLevel level, BlockPos pos, Direction facing, UUID network) {
        level.setBlockAndUpdate(pos, RocketryContent.RCS_THRUSTER.get().defaultBlockState().setValue(RcsThrusterBlock.FACING, facing));
        ((RcsThrusterBlockEntity) level.getBlockEntity(pos)).pair(network);
    }
    private static DockingPortBlockEntity portOn(ServerSubLevel craft) {
        for (var port : Coupling.ports(craft.getLevel())) if (on(port, craft)) return port;
        throw new GameTestAssertException("The craft's docking port was lost");
    }
    private static void send(ServerSubLevel craft, Vector3d velocity) {
        var handle = RigidBodyHandle.of(craft);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(velocity, new Vector3d());
    }
    private static Vector3d spin(ServerSubLevel craft) { return RigidBodyHandle.of(craft).getAngularVelocity(new Vector3d()); }
    private static boolean docked(DockingPortBlockEntity a, DockingPortBlockEntity b) {
        return a.id().equals(b.partner()) && b.id().equals(a.partner()) && SableDocking.holdsJoint(a.id().compareTo(b.id()) < 0 ? a : b);
    }
    private static double gap(DockingPortBlockEntity a, DockingPortBlockEntity b) { return SableDocking.face(a).distance(SableDocking.face(b)); }
    private static boolean lampsLit(DockingPortBlockEntity port) { return port.getBlockState().getValue(DockingPortBlock.DOCKED); }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 500)
    public static void two_ports_brought_together_slowly_dock_and_the_pilot_flies_both(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 38);
        force(space, at, true);
        UUID[] network = new UUID[2];
        ServerSubLevel[] craft = new ServerSubLevel[2];
        ServerPlayer pilot = someone(space, "docking-pilot");
        new TestSteps(helper, 480, () -> {
            remove(craft[0]);
            remove(craft[1]);
            RocketControl.TEST_PILOTS.remove(pilot.getUUID());
            force(space, at, false);
        })
                .then("two crafts built a block apart", 20, () -> {
                    planks(space, at, 0);
                    network[0] = panel(space, at.offset(1, 1, 1)).network();
                    thruster(space, at.offset(1, -1, 1), network[0]);
                    port(space, at.offset(3, 0, 1), Direction.EAST);
                    port(space, at.offset(5, 0, 1), Direction.WEST);
                    planks(space, at.offset(6, 0, 0), 0);
                    network[1] = panel(space, at.offset(7, 1, 1)).network();
                    thruster(space, at.offset(7, -1, 1), network[1]);
                    craft[0] = assemble(space, at.offset(0, -1, 0), at.offset(3, 1, 2));
                    craft[1] = assemble(space, at.offset(5, -1, 0), at.offset(8, 1, 2));
                })
                .then("the second sent toward the first", 3, () -> {
                    var a = portOn(craft[0]);
                    var b = portOn(craft[1]);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: docking: two crafts of mass %.1f and %.1f, their rings %.2f apart; docked %s, %s",
                            mass(craft[0]), mass(craft[1]), gap(a, b), a.docked(), b.docked()));
                    helper.assertTrue(!a.docked() && !b.docked(), "A block apart, the ports must not be docked");
                    send(craft[1], new Vector3d(-1, 0, 0));
                })
                .then("docked", 1, () -> docked(portOn(craft[0]), portOn(craft[1])), () -> {
                    var a = portOn(craft[0]);
                    var b = portOn(craft[1]);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: docking: docked, the rings %.2f apart, closing at %.2f blocks a second; lamps %s, %s",
                            gap(a, b), velocity(craft[1]).sub(velocity(craft[0])).length(), lampsLit(a), lampsLit(b)));
                    helper.assertTrue(SableDocking.group(craft[0]).contains(craft[1]) && SableDocking.docked(craft[1], craft[0]), "Docked, the two crafts must go together");
                    helper.assertTrue(lampsLit(a) && lampsLit(b), "Both ports' lamps must show them docked");
                })
                .then("held ring to ring", 20, () -> {
                    double gap = gap(portOn(craft[0]), portOn(craft[1]));
                    double relative = velocity(craft[1]).sub(velocity(craft[0])).length();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: docking: a second on, the rings %.3f apart, one going %.3f blocks a second against the other",
                            gap, relative));
                    helper.assertTrue(gap < 0.15, "The joint must hold the rings together: " + gap + " apart");
                    helper.assertTrue(relative < 0.15, "The two crafts must go as one: " + relative + " blocks a second apart");
                })
                .then("someone at the first craft's panel", 1, () -> {
                    var a = panelOf(space, network[0]);
                    var b = panelOf(space, network[1]);
                    RocketControl.TEST_PILOTS.add(pilot.getUUID());
                    a.setPilot(pilot.getUUID());
                    a.setControls(0.3f, true);
                    b.setControls(0, false);
                    helper.assertTrue(Coupling.flying(b) == a && Coupling.flownBy(a).contains(b), "The second craft's panel must be flown from the first's, someone being at it");
                })
                .then("both crafts' engines lit", 2, () -> lit(space, network[0], 1) && lit(space, network[1], 1),
                        () -> "the first: " + enginesNow(space, network[0], craft[0]) + "; the second: " + enginesNow(space, network[1], craft[1]), () -> {
                    float first = thrustersOn(space, network[0], craft[0]).getFirst().power(), second = thrustersOn(space, network[1], craft[1]).getFirst().power();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: docking: the first panel's throttle lights the first craft's engine (%.2f) and the second's (%.2f)", first, second));
                })
                .then("climbing as one", 20, () -> {
                    double gap = gap(portOn(craft[0]), portOn(craft[1]));
                    Vector3d up = way(craft[0], Direction.UP);
                    double first = velocity(craft[0]).dot(up), second = velocity(craft[1]).dot(up);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: docking: a second of thrust on, climbing at %.2f and %.2f blocks a second, the rings %.3f apart",
                            first, second, gap));
                    helper.assertTrue(first > 0.3 && second > 0.3 && Math.abs(first - second) < 0.3, "The two crafts must climb together: " + first + ", " + second);
                    helper.assertTrue(gap < 0.3, "Still ring to ring: " + gap + " apart");
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 500)
    public static void docking_far_out_comes_in_and_parts_without_bumping(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        int count = 4;
        BlockPos[] at = new BlockPos[count];
        for (int k = 0; k < count; k++) at[k] = new BlockPos(-25_960_000, 100, -25_960_000 + 3_000 * k);
        for (BlockPos spot : at) force(space, spot, true);
        ServerSubLevel[] first = new ServerSubLevel[count], second = new ServerSubLevel[count];
        double[] slowest = new double[count];
        int[] dockedAt = new int[count];
        int[] tick = new int[1];
        Arrays.fill(slowest, Double.POSITIVE_INFINITY);
        new TestSteps(helper, 460, () -> {
            for (var each : first) remove(each);
            for (var each : second) remove(each);
            for (BlockPos spot : at) force(space, spot, false);
        })
                .then("four pairs built far out", 20, () -> {
                    for (int k = 0; k < count; k++) {
                        for (BlockPos each : BlockPos.betweenClosed(at[k].offset(-3, -3, -3), at[k].offset(17, 3, 5))) space.setBlock(each, Blocks.AIR.defaultBlockState(), 2);
                        planks(space, at[k], 0);
                        port(space, at[k].offset(3, 0, 1), Direction.EAST);
                        port(space, at[k].offset(11, 0, 1), Direction.WEST);
                        planks(space, at[k].offset(12, 0, 0), 0);
                        first[k] = assemble(space, at[k], at[k].offset(3, 0, 2));
                        second[k] = assemble(space, at[k].offset(11, 0, 0), at[k].offset(14, 0, 2));
                    }
                })
                .then("each pair set at its part of the step", 2, () -> {
                    for (int k = 0; k < count; k++) {
                        double x = first[k].logicalPose().position().x();
                        double by = 2 * Math.floor(x / 2) + 0.25 + 0.5 * k - x;
                        for (ServerSubLevel craft : new ServerSubLevel[] {first[k], second[k]}) {
                            var pose = craft.logicalPose();
                            RigidBodyHandle.of(craft).teleport(new Vector3d(pose.position()).add(by, 0, 0), pose.orientation());
                            CraftTruePlace.retake(craft);
                        }
                    }
                })
                .then("the second of each sent in", 3, () -> {
                    for (int k = 0; k < count; k++) {
                        var a = portOn(first[k]);
                        var b = portOn(second[k]);
                        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: docking far out: pair %d, the first at x %.3f, its rings %.2f apart; docked %s, kept from bumping %s",
                                k, first[k].logicalPose().position().x(), gap(a, b), a.docked() || b.docked(), SableCoupling.keptApart(first[k], second[k])));
                        helper.assertTrue(!a.docked() && !b.docked(), "Seven blocks apart, the ports must not be docked: pair " + k);
                        send(second[k], new Vector3d(-1, 0, 0));
                    }
                })
                .then("every pair docked", 1, () -> {
                    tick[0]++;
                    boolean all = true;
                    for (int k = 0; k < count; k++) {
                        if (dockedAt[k] > 0) continue;
                        if (docked(portOn(first[k]), portOn(second[k]))) {
                            dockedAt[k] = tick[0];
                            continue;
                        }
                        all = false;
                        if (tick[0] > 1) slowest[k] = Math.min(slowest[k], velocity(first[k]).sub(velocity(second[k])).x);
                    }
                    return all;
                }, () -> {
                    List<String> left = new ArrayList<>();
                    for (int k = 0; k < count; k++)
                        if (dockedAt[k] == 0) left.add(String.format(Locale.ROOT, "pair %d: rings %.2f apart, closing at %.2f blocks a second (%.2f at the slowest)", k,
                                gap(portOn(first[k]), portOn(second[k])), velocity(first[k]).sub(velocity(second[k])).x, slowest[k]));
                    return String.join("; ", left);
                }, () -> {})
                .then("held ring to ring", 20, () -> {
                    List<String> wrong = new ArrayList<>(), seen = new ArrayList<>();
                    for (int k = 0; k < count; k++) {
                        double gap = gap(portOn(first[k]), portOn(second[k]));
                        double relative = velocity(second[k]).sub(velocity(first[k])).length();
                        seen.add(String.format(Locale.ROOT, "pair %d docked %d ticks after it was sent, closing at %.2f at the slowest; a second on %.3f apart, %.3f blocks a second",
                                k, dockedAt[k], slowest[k], gap, relative));
                        if (!(slowest[k] > 0.8)) wrong.add("pair " + k + " slowed to " + slowest[k] + " blocks a second coming in (bumped)");
                        if (!(gap < 0.15 && relative < 0.15)) wrong.add("pair " + k + " held " + gap + " apart, " + relative + " blocks a second");
                    }
                    System.out.println("COSMOS_TEST: docking far out: " + String.join("; ", seen));
                    helper.assertTrue(wrong.isEmpty(), "Far out every pair must come in without bumping and hold ring to ring: " + String.join("; ", wrong));
                    for (int k = 0; k < count; k++) SableDocking.undock(portOn(first[k]));
                })
                .then("parted", 40, () -> {
                    List<String> wrong = new ArrayList<>(), seen = new ArrayList<>();
                    for (int k = 0; k < count; k++) {
                        var a = portOn(first[k]);
                        var b = portOn(second[k]);
                        double gap = gap(a, b), along = velocity(first[k]).sub(velocity(second[k])).x;
                        seen.add(String.format(Locale.ROOT, "pair %d %.2f apart, parting at %.2f", k, gap, -along));
                        if (a.docked() || b.docked() || !(gap > 0.7) || !(-along > 0.35 && -along < 0.65))
                            wrong.add(String.format(Locale.ROOT, "pair %d: docked %s, %.2f apart, parting at %.2f", k, a.docked() || b.docked(), gap, -along));
                    }
                    System.out.println("COSMOS_TEST: docking far out: let go, two seconds on: " + String.join("; ", seen));
                    helper.assertTrue(wrong.isEmpty(), "Let go far out, every pair must part at half a block a second: " + String.join("; ", wrong));
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void a_redstone_pulse_undocks_and_the_crafts_part_without_docking_again(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 39);
        force(space, at, true);
        ServerSubLevel[] craft = new ServerSubLevel[2];
        double[] apart = new double[1];
        new TestSteps(helper, 380, () -> {
            remove(craft[0]);
            remove(craft[1]);
            force(space, at, false);
        })
                .then("two crafts built ring to ring", 20, () -> {
                    planks(space, at, 0);
                    port(space, at.offset(3, 0, 1), Direction.EAST);
                    port(space, at.offset(4, 0, 1), Direction.WEST);
                    planks(space, at.offset(5, 0, 0), 0);
                    craft[0] = assemble(space, at, at.offset(3, 0, 2));
                    craft[1] = assemble(space, at.offset(4, 0, 0), at.offset(7, 0, 2));
                })
                .then("docked at once", 2, () -> docked(portOn(craft[0]), portOn(craft[1])), () -> {
                    var b = portOn(craft[1]);
                    space.setBlockAndUpdate(b.getBlockPos().above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                    var a = portOn(craft[0]);
                    System.out.println("COSMOS_TEST: docking: built ring to ring they docked; redstone by the second port: docked " + a.docked() + ", " + b.docked()
                            + ", joint " + SableDocking.holdsJoint(a) + "/" + SableDocking.holdsJoint(b) + ", lamps " + lampsLit(a) + ", " + lampsLit(b));
                    helper.assertTrue(!a.docked() && !b.docked() && !SableDocking.holdsJoint(a) && !SableDocking.holdsJoint(b), "The pulse must undock both ports, the joint gone");
                    helper.assertTrue(!lampsLit(a) && !lampsLit(b), "Undocked, the lamps must go out");
                    helper.assertTrue(b.id().equals(a.partedFrom()) && a.id().equals(b.partedFrom()), "Each port must keep from taking hold of the other till they have been apart");
                    helper.assertTrue(key(Coupling.describe(a)).equals("message.beyondthecosmos.port_resting"), "Just undocked, a port must say it is resting: " + key(Coupling.describe(a)));
                    watch("undocked, at once", craft[0], List.of(craft[1]));
                })
                .then("a tick on", 1, () -> watch("undocked, a tick on", craft[0], List.of(craft[1])))
                .then("two ticks on", 1, () -> watch("undocked, two ticks on", craft[0], List.of(craft[1])))
                .then("parting", 4, () -> {
                    watch("undocked, six ticks on", craft[0], List.of(craft[1]));
                    double along = velocity(craft[1]).sub(velocity(craft[0])).dot(way(craft[0], Direction.EAST));
                    apart[0] = gap(portOn(craft[0]), portOn(craft[1]));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: docking: undocked, the crafts part at %.2f blocks a second; the rings %.2f apart", along, apart[0]));
                    helper.assertTrue(along > 0.3 && along < 0.7, "The crafts must part at about half a block a second: " + along);
                })
                .then("a second on", 20, () -> watch("undocked, a second on", craft[0], List.of(craft[1])))
                .then("still apart past the rest", 60, () -> {
                    watch("undocked, four seconds on", craft[0], List.of(craft[1]));
                    var a = portOn(craft[0]);
                    var b = portOn(craft[1]);
                    double now = gap(a, b);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: docking: four seconds on, docked %s, the rings %.2f apart (%.2f before); free again: %s",
                            a.docked() || b.docked(), now, apart[0], key(Coupling.describe(a))));
                    helper.assertTrue(!a.docked() && !b.docked() && now > apart[0] + 1.0, "The crafts must drift apart, not dock again: " + now);
                    helper.assertTrue(a.partedFrom() == null && b.partedFrom() == null && key(Coupling.describe(a)).equals("message.beyondthecosmos.port_free"),
                            "Well apart, the ports must be free to dock with each other again");
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void a_port_built_in_the_world_holds_a_docked_craft_till_let_go(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 40);
        force(space, at, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        BlockPos berth = at.offset(3, 0, 1);
        new TestSteps(helper, 380, () -> {
            remove(craft[0]);
            space.setBlockAndUpdate(berth, Blocks.AIR.defaultBlockState());
            force(space, at, false);
        })
                .then("a berth, a craft at it", 20, () -> {
                    port(space, berth, Direction.EAST);
                    port(space, at.offset(4, 0, 1), Direction.WEST);
                    planks(space, at.offset(5, 0, 0), 0);
                    craft[0] = assemble(space, at.offset(4, 0, 0), at.offset(7, 0, 2));
                })
                .then("docked", 2, () -> space.getBlockEntity(berth) instanceof DockingPortBlockEntity world && docked(world, portOn(craft[0])), () -> {
                    System.out.println("COSMOS_TEST: docking: a craft docked at a berth built in space");
                    send(craft[0], new Vector3d(0, 0, 1));
                })
                .then("held there", 20, () -> {
                    var world = (DockingPortBlockEntity) space.getBlockEntity(berth);
                    double gap = gap(world, portOn(craft[0])), speed = velocity(craft[0]).length();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: docking: sent sideways, the craft is held %.3f from the berth, going %.3f blocks a second", gap, speed));
                    helper.assertTrue(gap < 0.3 && speed < 0.3, "The berth must hold the craft where it is: " + gap + " off, going " + speed);
                    ServerPlayer someone = someone(space, "docking-hand");
                    space.getBlockState(berth).useWithoutItem(space, someone, new BlockHitResult(Vec3.atCenterOf(berth), Direction.EAST, berth, false));
                    helper.assertTrue(!world.docked() && !portOn(craft[0]).docked(), "An empty-handed right-click must undock the craft");
                })
                .then("let go", 6, () -> {
                    double away = velocity(craft[0]).dot(new Vector3d(1, 0, 0));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: docking: let go, the craft comes away at %.2f blocks a second", away));
                    helper.assertTrue(away > 0.3 && away < 0.7, "The craft alone must come away, at about half a block a second: " + away);
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void rcs_turns_docked_crafts_as_one(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 41);
        force(space, at, true);
        UUID[] network = new UUID[2];
        ServerSubLevel[] craft = new ServerSubLevel[2];
        ServerPlayer pilot = someone(space, "docking-rcs-pilot");
        boolean[] fired = new boolean[1];
        new TestSteps(helper, 380, () -> {
            remove(craft[0]);
            remove(craft[1]);
            RocketControl.TEST_PILOTS.remove(pilot.getUUID());
            force(space, at, false);
        })
                .then("two crafts with RCS built ring to ring", 20, () -> {
                    planks(space, at, 0);
                    network[0] = panel(space, at.offset(1, 1, 1)).network();
                    rcs(space, at.offset(1, 0, -1), Direction.NORTH, network[0]);
                    rcs(space, at.offset(1, 0, 3), Direction.SOUTH, network[0]);
                    port(space, at.offset(3, 0, 1), Direction.EAST);
                    port(space, at.offset(4, 0, 1), Direction.WEST);
                    planks(space, at.offset(5, 0, 0), 0);
                    network[1] = panel(space, at.offset(6, 1, 1)).network();
                    rcs(space, at.offset(6, 0, -1), Direction.NORTH, network[1]);
                    rcs(space, at.offset(6, 0, 3), Direction.SOUTH, network[1]);
                    craft[0] = assemble(space, at.offset(0, 0, -1), at.offset(3, 1, 3));
                    craft[1] = assemble(space, at.offset(4, 0, -1), at.offset(7, 1, 3));
                })
                .then("docked; a turn", 2, () -> docked(portOn(craft[0]), portOn(craft[1])), () -> {
                    var a = panelOf(space, network[0]);
                    RocketControl.TEST_PILOTS.add(pilot.getUUID());
                    a.setPilot(pilot.getUUID());
                    a.setHold(false, ControlPanelBlockEntity.HOLD_STEADY, null);
                    a.setRcs(true, ControlPanelBlockEntity.axes(0, 1, 0, 0, 0, 0));
                    panelOf(space, network[1]).setRcs(false, 0);
                })
                .then("the second craft's RCS fires", 1, () -> {
                    for (var block : RocketNetworks.rcsOn(space, network[1]))
                        for (int k = 0; k < 4; k++) if (block.firing(k) > 0.05f) fired[0] = true;
                    return fired[0];
                }, () -> System.out.println("COSMOS_TEST: docking: the first panel's turn fires the second craft's RCS too"))
                .then("turning as one", 20, () -> {
                    Vector3d first = spin(craft[0]), second = spin(craft[1]);
                    double gap = gap(portOn(craft[0]), portOn(craft[1]));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: docking: a second of turning: spins %s and %s (radians a second), the rings %.3f apart",
                            first.toString(NumberFormat.getNumberInstance(Locale.ROOT)), second.toString(NumberFormat.getNumberInstance(Locale.ROOT)), gap));
                    helper.assertTrue(Math.abs(first.y) > 0.05 && first.distance(second) < 0.05, "The pair must turn as one about the up: " + first + ", " + second);
                    helper.assertTrue(gap < 0.3, "Still ring to ring: " + gap + " apart");
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void a_craft_built_where_one_was_just_taken_away_keeps_what_its_blocks_hold(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos first = AeronauticsGameTests.quiet(space, 45), second = AeronauticsGameTests.quiet(space, 46);
        force(space, first, true);
        force(space, second, true);
        ServerSubLevel[] craft = new ServerSubLevel[2];
        UUID[] network = new UUID[1];
        boolean[] same = new boolean[1];
        new TestSteps(helper, 180, () -> {
            remove(craft[0]);
            remove(craft[1]);
            force(space, first, false);
            force(space, second, false);
        })
                .then("a craft with a panel built, and the blocks of another", 20, () -> {
                    space.setBlockAndUpdate(first, Blocks.OAK_PLANKS.defaultBlockState());
                    panel(space, first.above()).network();
                    craft[0] = assemble(space, first, first.above());
                    space.setBlockAndUpdate(second, Blocks.OAK_PLANKS.defaultBlockState());
                    network[0] = panel(space, second.above()).network();
                })
                .then("taken away, and the other built the same tick", 2, () -> {
                    var plot = craft[0].getPlot();
                    space.getBlockState(plot.getCenterBlock());
                    var place = plot.plotPos;
                    remove(craft[0]);
                    craft[1] = assemble(space, second, second.above());
                    same[0] = craft[1] != null && craft[1].getPlot().plotPos.equals(place);
                })
                .then("its panel loaded", 2, () -> {
                    var panel = RocketNetworks.panel(space, network[0]);
                    System.out.println("COSMOS_TEST: coupling: a craft built in the tick another was taken away" + (same[0] ? ", in its place among the crafts' blocks" : " (elsewhere among the crafts' blocks)")
                            + ": its panel " + (panel == null ? "came up blank (its network lost)" : "kept its network"));
                    helper.assertTrue(panel != null && network[0].equals(panel.network()) && on(panel, craft[1]),
                            "The new craft's panel must keep its network: " + (same[0] ? "built in the place the craft taken away had" : "built elsewhere"));
                })
                .start();
    }

    private CouplingGameTests() {}
}
