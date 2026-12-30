package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.fuel.EngineFeed;
import com.beyondthecosmos.fuel.Fuel;
import com.beyondthecosmos.fuel.FuelContent;
import com.beyondthecosmos.fuel.FuelSupply;
import com.beyondthecosmos.fuel.Propellant;
import com.beyondthecosmos.fuel.RocketTankBlock;
import com.beyondthecosmos.fuel.RocketTankBlockEntity;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.Coupling;
import com.beyondthecosmos.rocketry.DecouplerBlock;
import com.beyondthecosmos.rocketry.DockingPortBlock;
import com.beyondthecosmos.rocketry.DockingPortBlockEntity;
import com.beyondthecosmos.rocketry.RcsThrusterBlock;
import com.beyondthecosmos.rocketry.RcsThrusterBlockEntity;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.rocketry.sable.SableDocking;
import com.beyondthecosmos.smoke.TestSteps;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.sable.CraftGravity;
import com.mojang.authlib.GameProfile;
import dev.egg.dimensionalsable.SubLevelWarper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

/** Rocket fuel on real crafts. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FuelCraftGameTests {
    private static final String BATCH = "fuel_craft";

    @BeforeBatch(batch = BATCH) public static void fuelNeeded(ServerLevel level) { Fuel.forced = true; }
    @AfterBatch(batch = BATCH) public static void fuelAsSet(ServerLevel level) { Fuel.forced = null; }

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
    private static void port(ServerLevel level, BlockPos pos, Direction facing) {
        level.setBlockAndUpdate(pos, RocketryContent.DOCKING_PORT.get().defaultBlockState().setValue(DockingPortBlock.FACING, facing));
    }
    private static void rcs(ServerLevel level, BlockPos pos, Direction facing, UUID network) {
        level.setBlockAndUpdate(pos, RocketryContent.RCS_THRUSTER.get().defaultBlockState().setValue(RcsThrusterBlock.FACING, facing));
        ((RcsThrusterBlockEntity) level.getBlockEntity(pos)).pair(network);
    }
    private static void tank(ServerLevel level, BlockPos pos, Propellant kind, int amount) {
        level.setBlockAndUpdate(pos, FuelContent.tankFor(kind).defaultBlockState());
        ((RocketTankBlockEntity) level.getBlockEntity(pos)).group().fill(amount, true);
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
        throw new GameTestAssertException("Sable did not make the craft");
    }
    private static void force(ServerLevel level, BlockPos at, boolean loaded) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, loaded);
    }

    private static List<ServerSubLevel> since(ServerLevel level, Set<?> before, BlockPos near) {
        List<ServerSubLevel> made = new ArrayList<>();
        for (var sub : SubLevelContainer.getContainer(level).getAllSubLevels())
            if (!before.contains(sub) && sub instanceof ServerSubLevel craft && !craft.isRemoved()
                    && craft.logicalPose().position().distanceSquared(near.getX() + 0.5, near.getY() + 0.5, near.getZ() + 0.5) < 256 * 256) made.add(craft);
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
    private static int lit(ServerLevel level, UUID network) {
        int firing = 0;
        for (var thruster : RocketNetworks.thrustersOn(level, network)) if (thruster.power() > 0.05f) firing++;
        return firing;
    }
    private static ControlPanelBlockEntity panelOf(ServerLevel level, UUID network) {
        var panel = RocketNetworks.panel(level, network);
        if (panel == null) throw new GameTestAssertException("The control panel was lost");
        return panel;
    }
    private static List<RocketTankBlockEntity> tanksOn(ServerSubLevel craft) {
        var level = craft.getLevel();
        var box = craft.getPlot().getBoundingBox();
        List<RocketTankBlockEntity> found = new ArrayList<>();
        for (BlockPos each : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
            if (level.getBlockEntity(each) instanceof RocketTankBlockEntity tank) found.add(tank);
        return found;
    }
    private static int held(ServerSubLevel craft, Propellant kind) {
        int sum = 0;
        for (var tank : tanksOn(craft)) if (tank.propellant() == kind) sum += tank.amount();
        return sum;
    }
    private static FuelSupply supply(ThrusterBlockEntity engine) { return FuelSupply.find(engine, false, null).supply(); }
    private static String fuel(FuelSupply supply) {
        return String.format(Locale.ROOT, "%d/%d mB hydrogen, %d/%d oxygen", supply.amount(Propellant.HYDROGEN), supply.capacity(Propellant.HYDROGEN),
                supply.amount(Propellant.OXYGEN), supply.capacity(Propellant.OXYGEN));
    }
    private static double mass(ServerSubLevel craft) {
        var mass = craft.getMassTracker();
        return mass == null || mass.isInvalid() ? Double.NaN : mass.getMass();
    }
    private static String key(Component message) { return message.getContents() instanceof TranslatableContents t ? t.getKey() : message.getString(); }
    private static boolean docked(DockingPortBlockEntity a, DockingPortBlockEntity b) {
        return a.id().equals(b.partner()) && b.id().equals(a.partner()) && SableDocking.holdsJoint(a.id().compareTo(b.id()) < 0 ? a : b);
    }
    private static DockingPortBlockEntity portOn(ServerSubLevel craft) {
        for (var port : Coupling.ports(craft.getLevel())) if (on(port, craft)) return port;
        throw new GameTestAssertException("The craft's docking port was lost");
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 700)
    public static void each_stage_burns_its_own_tanks_the_one_above_waits_and_staging_lights_it(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 60);
        force(space, at, true);
        UUID[] network = new UUID[1];
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Set<Object> before = new HashSet<>();
        List<ServerSubLevel> dropped = new ArrayList<>();
        ThrusterBlockEntity[] lower = new ThrusterBlockEntity[1];
        List<ThrusterBlockEntity> upper = new ArrayList<>();
        double[] mass = new double[2];
        int[] upperFuel = new int[1];
        new TestSteps(helper, 680, () -> {
            remove(craft[0]);
            for (var each : dropped) remove(each);
            force(space, at, false);
        })
                .then("the rocket built", 20, () -> {
                    planks(space, at, 0);
                    for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) decoupler(space, at.offset(x, 1, z), DecouplerBlock.Kind.STACK, Direction.UP);
                    planks(space, at, 2);
                    tank(space, at.offset(1, 0, 1), Propellant.HYDROGEN, 1_600);
                    tank(space, at.offset(1, 0, 0), Propellant.OXYGEN, 800);
                    tank(space, at.offset(0, 2, 0), Propellant.HYDROGEN, 8_000);
                    tank(space, at.offset(2, 2, 0), Propellant.OXYGEN, 4_000);
                    var panel = panel(space, at.offset(1, 3, 1));
                    network[0] = panel.network();
                    thruster(space, at.offset(1, -1, 1), network[0]);
                    thruster(space, at.offset(-1, 2, 1), network[0]);
                    thruster(space, at.offset(3, 2, 1), network[0]);
                    panel.setControls(0.5f, true);
                    craft[0] = assemble(space, at.offset(-1, -1, 0), at.offset(3, 3, 2));
                    before.addAll(SubLevelContainer.getContainer(space).getAllSubLevels());
                })
                .then("the lower engine lit, the upper two waiting", 2, () -> lit(space, network[0]) >= 1, () -> {
                    for (var engine : RocketNetworks.thrustersOn(space, network[0])) if (engine.feed().waiting()) upper.add(engine); else lower[0] = engine;
                    helper.assertTrue(upper.size() == 2 && lower[0] != null, "The two upper engines must wait for their stage, the lower one not: " + upper.size() + " waiting");
                    FuelSupply own = supply(lower[0]), above = supply(upper.getFirst());
                    float upperPower = Math.max(upper.get(0).power(), upper.get(1).power());
                    System.out.println("COSMOS_TEST: fuel: the lower engine fires at " + lower[0].power() + " from " + fuel(own) + "; the upper two wait (at " + upperPower + ") with "
                            + fuel(above) + "; the craft's mass " + mass(craft[0]));
                    helper.assertTrue(upperPower == 0, "The waiting engines must not fire: " + upperPower);
                    helper.assertTrue(own.capacity(Propellant.HYDROGEN) == 8_000 && own.capacity(Propellant.OXYGEN) == 8_000 && own.amount(Propellant.HYDROGEN) <= 1_600,
                            "The lower engine must draw from its own stage's tanks only: " + fuel(own));
                    helper.assertTrue(above.amount(Propellant.HYDROGEN) == 8_000 && above.amount(Propellant.OXYGEN) == 4_000 && above.capacity(Propellant.HYDROGEN) == 8_000,
                            "The upper engines' own stage must hold its tanks untouched: " + fuel(above));
                    mass[0] = mass(craft[0]);
                })
                .then("the lower stage dry", 1, () -> lower[0].feed().dry(), () -> {
                    FuelSupply own = supply(lower[0]), above = supply(upper.getFirst());
                    mass[1] = mass(craft[0]);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: fuel: the lower stage burned dry (%s left); the upper stage %s; the craft's mass %.3f, %.3f before",
                            fuel(own), fuel(above), mass[1], mass[0]));
                    helper.assertTrue(own.amount(Propellant.HYDROGEN) == 0 || own.amount(Propellant.OXYGEN) == 0, "Dry, its stage's tanks must be empty: " + fuel(own));
                    helper.assertTrue(above.amount(Propellant.HYDROGEN) == 8_000 && above.amount(Propellant.OXYGEN) == 4_000, "The upper stage's tanks must be untouched: " + fuel(above));
                    helper.assertTrue(mass[1] < mass[0] - 0.3, "The craft must be lighter by what it burned: " + mass[1] + ", " + mass[0] + " before");
                })
                .then("NO FUEL on the panel", 1, () -> panelOf(space, network[0]).dryEngines() == 1, () -> {})
                .then("Space", 1, () -> {
                    Component said = Coupling.stage(panelOf(space, network[0]));
                    dropped.addAll(since(space, before, at));
                    System.out.println("COSMOS_TEST: fuel: Space: " + key(said) + "; " + dropped.size() + " craft made");
                    helper.assertTrue(dropped.size() == 1, "Space must drop the dry stage as a craft of its own: " + dropped.size());
                })
                .then("the upper engines lit", 1, () -> {
                    var kept = thrustersOn(space, network[0], craft[0]);
                    return kept.size() == 2 && kept.stream().allMatch(engine -> engine.power() > 0.05f);
                }, () -> {
                    var stage = dropped.getFirst();
                    var kept = thrustersOn(space, network[0], craft[0]);
                    var stageTanks = tanksOn(stage);
                    var keptTanks = tanksOn(craft[0]);
                    upperFuel[0] = held(craft[0], Propellant.HYDROGEN);
                    System.out.println("COSMOS_TEST: fuel: the upper engines lit (waiting " + kept.get(0).feed().waiting() + ", " + kept.get(1).feed().waiting() + "); the dropped stage took "
                            + stageTanks.size() + " tanks (" + held(stage, Propellant.HYDROGEN) + " mB hydrogen), the rocket kept " + keptTanks.size() + " (" + upperFuel[0] + ")");
                    helper.assertTrue(kept.stream().noneMatch(engine -> engine.feed().waiting()), "With the stage under them dropped, the upper engines must no longer wait");
                    helper.assertTrue(stageTanks.size() == 2 && keptTanks.size() == 2, "Each stage must keep its own tanks: " + stageTanks.size() + " dropped, " + keptTanks.size() + " kept");
                })
                .then("burning their own fuel; NO FUEL gone", 10, () -> panelOf(space, network[0]).dryEngines() == 0, () -> {
                    var stage = dropped.getFirst();
                    int now = held(craft[0], Propellant.HYDROGEN);
                    float droppedPower = 0;
                    boolean droppedDry = false;
                    for (var engine : thrustersOn(space, network[0], stage)) {
                        droppedPower = Math.max(droppedPower, engine.power());
                        droppedDry |= engine.feed().dry();
                    }
                    System.out.println("COSMOS_TEST: fuel: the upper stage's hydrogen " + upperFuel[0] + " then " + now + " mB; the dropped engine at " + droppedPower + ", out of fuel " + droppedDry);
                    helper.assertTrue(now < upperFuel[0], "The upper engines must burn their own stage's fuel: " + upperFuel[0] + ", then " + now);
                    helper.assertTrue(droppedPower == 0 && !droppedDry, "The dropped stage's engine must be cut, no longer counted out of fuel");
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void boosters_light_with_the_core_each_on_its_own_tanks(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 61);
        force(space, at, true);
        UUID[] network = new UUID[1];
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Set<Object> before = new HashSet<>();
        List<ServerSubLevel> dropped = new ArrayList<>();
        new TestSteps(helper, 580, () -> {
            remove(craft[0]);
            for (var each : dropped) remove(each);
            force(space, at, false);
        })
                .then("the rocket built", 20, () -> {
                    for (int x = -2; x <= 2; x += 2) {
                        boolean core = x == 0;
                        tank(space, at.offset(x, 0, 0), Propellant.HYDROGEN, core ? 8_000 : 800);
                        tank(space, at.offset(x, 1, 0), Propellant.OXYGEN, core ? 4_000 : 400);
                        for (int y = 2; y < 4; y++) space.setBlockAndUpdate(at.offset(x, y, 0), Blocks.OAK_PLANKS.defaultBlockState());
                    }
                    var panel = panel(space, at.offset(0, 4, 0));
                    network[0] = panel.network();
                    for (int x = -2; x <= 2; x += 2) thruster(space, at.offset(x, -1, 0), network[0]);
                    for (int y = 1; y <= 3; y += 2) {
                        decoupler(space, at.offset(1, y, 0), DecouplerBlock.Kind.RADIAL, Direction.EAST);
                        decoupler(space, at.offset(-1, y, 0), DecouplerBlock.Kind.RADIAL, Direction.WEST);
                    }
                    panel.setControls(0.5f, true);
                    craft[0] = assemble(space, at.offset(-2, -1, 0), at.offset(2, 4, 0));
                    before.addAll(SubLevelContainer.getContainer(space).getAllSubLevels());
                })
                .then("all three lit", 2, () -> lit(space, network[0]) == 3, () -> {
                    int waiting = 0;
                    for (var engine : RocketNetworks.thrustersOn(space, network[0])) if (engine.feed().waiting()) waiting++;
                    System.out.println("COSMOS_TEST: fuel: the core and both boosters lit, " + waiting + " waiting");
                    helper.assertTrue(waiting == 0, "Boosters on radial decouplers must light with the core: " + waiting + " waiting");
                })
                .then("the boosters dry", 1, () -> {
                    int dry = 0;
                    for (var engine : RocketNetworks.thrustersOn(space, network[0])) if (engine.feed().dry()) dry++;
                    return dry == 2;
                }, () -> {
                    ThrusterBlockEntity core = null;
                    List<String> boosters = new ArrayList<>();
                    for (var engine : RocketNetworks.thrustersOn(space, network[0])) {
                        if (!engine.feed().dry()) core = engine;
                        else boosters.add(fuel(supply(engine)));
                    }
                    helper.assertTrue(core != null, "The core's engine must burn on");
                    FuelSupply coreFuel = supply(core);
                    System.out.println("COSMOS_TEST: fuel: both boosters dry (" + boosters + "); the core fires at " + core.power() + " with " + fuel(coreFuel));
                    helper.assertTrue(core.power() > 0.3f && coreFuel.amount(Propellant.HYDROGEN) > 4_000 && coreFuel.capacity(Propellant.HYDROGEN) == 8_000,
                            "The core must burn on from its own tanks, fuel to spare: " + fuel(coreFuel));
                })
                .then("NO FUEL on the panel", 1, () -> panelOf(space, network[0]).dryEngines() == 2, () -> {
                    Component said = Coupling.stage(panelOf(space, network[0]));
                    dropped.addAll(since(space, before, at));
                    System.out.println("COSMOS_TEST: fuel: Space: " + key(said) + "; " + dropped.size() + " crafts made");
                    helper.assertTrue(dropped.size() == 2, "Space must drop both boosters: " + dropped.size());
                })
                .then("NO FUEL gone", 2, () -> panelOf(space, network[0]).dryEngines() == 0, () -> {
                    float core = thrustersOn(space, network[0], craft[0]).getFirst().power();
                    System.out.println("COSMOS_TEST: fuel: the boosters dropped, no engine out of fuel; the core fires at " + core);
                    helper.assertTrue(core > 0.3f, "The core must burn on: " + core);
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 500)
    public static void docked_crafts_share_fuel_through_their_ports_and_not_once_undocked(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 62);
        force(space, at, true);
        UUID[] network = new UUID[1];
        ServerSubLevel[] craft = new ServerSubLevel[2];
        int[] start = new int[1];
        new TestSteps(helper, 480, () -> {
            remove(craft[0]);
            remove(craft[1]);
            force(space, at, false);
        })
                .then("two crafts built ring to ring", 20, () -> {
                    planks(space, at, 0);
                    network[0] = panel(space, at.offset(1, 1, 1)).network();
                    thruster(space, at.offset(1, -1, 1), network[0]);
                    port(space, at.offset(3, 0, 1), Direction.EAST);
                    port(space, at.offset(4, 0, 1), Direction.WEST);
                    planks(space, at.offset(5, 0, 0), 0);
                    tank(space, at.offset(6, 0, 1), Propellant.HYDROGEN, 4_000);
                    tank(space, at.offset(6, 0, 0), Propellant.OXYGEN, 2_000);
                    craft[0] = assemble(space, at.offset(0, -1, 0), at.offset(3, 1, 2));
                    craft[1] = assemble(space, at.offset(4, 0, 0), at.offset(7, 0, 2));
                })
                .then("docked; lit", 2, () -> docked(portOn(craft[0]), portOn(craft[1])), () -> {
                    var engine = thrustersOn(space, network[0], craft[0]).getFirst();
                    FuelSupply reached = supply(engine);
                    System.out.println("COSMOS_TEST: fuel: docked, the tankless craft's engine reaches " + fuel(reached));
                    helper.assertTrue(reached.amount(Propellant.HYDROGEN) == 4_000 && reached.amount(Propellant.OXYGEN) == 2_000,
                            "Docked, its engine must reach the other craft's tanks through the ports: " + fuel(reached));
                    start[0] = held(craft[1], Propellant.HYDROGEN);
                    panelOf(space, network[0]).setControls(0.5f, true);
                })
                .then("burning the other craft's fuel", 10, () -> lit(space, network[0]) == 1, () -> {
                    int now = held(craft[1], Propellant.HYDROGEN);
                    System.out.println("COSMOS_TEST: fuel: the other craft's hydrogen " + start[0] + " then " + now + " mB");
                    helper.assertTrue(now < start[0], "Its engine must burn the docked craft's fuel: " + start[0] + ", then " + now);
                    var b = portOn(craft[1]);
                    space.setBlockAndUpdate(b.getBlockPos().above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                })
                .then("undocked: out of fuel", 1, () -> thrustersOn(space, network[0], craft[0]).getFirst().feed().dry(), () -> {
                    var engine = thrustersOn(space, network[0], craft[0]).getFirst();
                    FuelSupply reached = supply(engine);
                    System.out.println("COSMOS_TEST: fuel: undocked, its engine reaches " + fuel(reached) + " and is out of fuel (power " + engine.power() + ")");
                    helper.assertTrue(reached.none() && engine.power() == 0, "Undocked, its engine must reach no tank and go out: " + fuel(reached));
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void rcs_burns_monopropellant_from_anywhere_on_its_craft_and_stops_when_out(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 63);
        force(space, at, true);
        UUID[] network = new UUID[1];
        ServerSubLevel[] craft = new ServerSubLevel[1];
        ServerPlayer pilot = FakePlayerFactory.get(space, new GameProfile(UUID.randomUUID(), "fuel-rcs-pilot"));
        int[] start = new int[1];
        new TestSteps(helper, 580, () -> {
            remove(craft[0]);
            RocketControl.TEST_PILOTS.remove(pilot.getUUID());
            force(space, at, false);
        })
                .then("the craft built", 20, () -> {
                    planks(space, at, 0);
                    tank(space, at, Propellant.MONOPROPELLANT, 300);
                    network[0] = panel(space, at.offset(1, 1, 1)).network();
                    rcs(space, at.offset(1, 0, -1), Direction.NORTH, network[0]);
                    rcs(space, at.offset(1, 0, 3), Direction.SOUTH, network[0]);
                    craft[0] = assemble(space, at.offset(0, 0, -1), at.offset(2, 1, 3));
                })
                .then("a turn", 2, () -> {
                    var panel = panelOf(space, network[0]);
                    RocketControl.TEST_PILOTS.add(pilot.getUUID());
                    panel.setPilot(pilot.getUUID());
                    panel.setHold(false, ControlPanelBlockEntity.HOLD_STEADY, null);
                    panel.setRcs(true, ControlPanelBlockEntity.axes(0, 1, 0, 0, 0, 0));
                })
                .then("firing", 1, () -> firing(space, network[0]), () -> start[0] = held(craft[0], Propellant.MONOPROPELLANT))
                .then("monopropellant burned", 10, () -> {
                    int now = held(craft[0], Propellant.MONOPROPELLANT);
                    System.out.println("COSMOS_TEST: fuel: the RCS firing, monopropellant " + start[0] + " then " + now + " mB");
                    helper.assertTrue(now < start[0], "The RCS must burn the monopropellant on its craft: " + start[0] + ", then " + now);
                })
                .then("out: shut", 1, () -> RocketNetworks.rcsOn(space, network[0]).stream().allMatch(RcsThrusterBlockEntity::starved), () -> {
                    int now = held(craft[0], Propellant.MONOPROPELLANT);
                    System.out.println("COSMOS_TEST: fuel: out of monopropellant (" + now + " mB left): the RCS nozzles firing " + firing(space, network[0]));
                    helper.assertTrue(now == 0 && !firing(space, network[0]), "Out of monopropellant its nozzles must stay shut");
                })
                .then("the panel shows it", 1, () -> panelOf(space, network[0]).rcsDry(), () -> {
                    for (var tank : tanksOn(craft[0])) if (tank.propellant() == Propellant.MONOPROPELLANT) tank.group().fill(1_000, true);
                })
                .then("topped up: firing again", 1, () -> firing(space, network[0]) && RocketNetworks.rcsOn(space, network[0]).stream().noneMatch(RcsThrusterBlockEntity::starved),
                        () -> System.out.println("COSMOS_TEST: fuel: topped up, the RCS fires again"))
                .start();
    }
    private static boolean firing(ServerLevel level, UUID network) {
        for (var block : RocketNetworks.rcsOn(level, network)) for (int k = 0; k < 4; k++) if (block.firing(k) > 0.05f) return true;
        return false;
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 500)
    public static void fuel_crosses_with_its_craft_from_earth_into_space(GameTestHelper helper) {
        ServerLevel earth = helper.getLevel(), space = earth.getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = new BlockPos(-52000, 300, -40000), arrival = AeronauticsGameTests.quiet(space, 64);
        force(earth, at, true);
        force(space, arrival, true);
        UUID[] network = new UUID[1], id = new UUID[1];
        ServerSubLevel[] craft = new ServerSubLevel[1];
        double[] mass = new double[1];
        int[] start = new int[1];
        new TestSteps(helper, 480, () -> {
            if (id[0] != null) {
                remove(find(space, id[0]));
                remove(find(earth, id[0]));
            }
            force(earth, at, false);
            force(space, arrival, false);
        })
                .then("built on Earth", 20, () -> {
                    for (BlockPos each : BlockPos.betweenClosed(at.offset(-1, -2, -1), at.offset(3, 3, 3))) earth.setBlockAndUpdate(each, Blocks.AIR.defaultBlockState());
                    planks(earth, at, 0);
                    earth.setBlockAndUpdate(at.offset(0, 1, 0), FuelContent.tankFor(Propellant.HYDROGEN).defaultBlockState());
                    earth.setBlockAndUpdate(at.offset(0, 2, 0), FuelContent.tankFor(Propellant.HYDROGEN).defaultBlockState());
                    earth.setBlockAndUpdate(at.offset(2, 1, 0), FuelContent.tankFor(Propellant.OXYGEN).defaultBlockState());
                    network[0] = panel(earth, at.offset(1, 1, 1)).network();
                    thruster(earth, at.offset(1, -1, 1), network[0]);
                })
                .then("joined, filled, made a craft", 3, () -> {
                    ((RocketTankBlockEntity) earth.getBlockEntity(at.offset(0, 1, 0))).group().fill(12_000, true);
                    ((RocketTankBlockEntity) earth.getBlockEntity(at.offset(2, 1, 0))).group().fill(6_000, true);
                    craft[0] = assemble(earth, at.offset(0, -1, 0), at.offset(2, 2, 2));
                    id[0] = craft[0].getUniqueId();
                    mass[0] = mass(craft[0]);
                })
                .then("carried across", 2, () -> {
                    int moved = SubLevelWarper.warpConnectedSubLevels(craft[0], space,
                            new Vector3d(arrival.getX() + 1.5, arrival.getY() + 0.5, arrival.getZ() + 1.5));
                    helper.assertTrue(moved >= 1, "The craft must be carried into space: " + moved);
                })
                .then("arrived with its fuel", 2, () -> find(space, id[0]) != null && !thrustersOn(space, network[0], find(space, id[0])).isEmpty(), () -> {
                    var there = find(space, id[0]);
                    List<String> tanks = new ArrayList<>();
                    int fuel = 0, oxygen = 0;
                    boolean shownRight = true;
                    for (var tank : tanksOn(there)) {
                        var group = tank.group();
                        tanks.add(tank.propellant().name().toLowerCase(Locale.ROOT) + " " + group.shape() + " " + group.amount() + " (window " + tank.getBlockState().getValue(RocketTankBlock.FILL) + ")");
                        if (tank.propellant() == Propellant.HYDROGEN) {
                            fuel = group.amount();
                            shownRight &= group.shape().equals("1×1×2") && tank.getBlockState().getValue(RocketTankBlock.FILL) == RocketTankBlock.fillOf(tank.amount());
                        } else oxygen = group.amount();
                    }
                    var engine = thrustersOn(space, network[0], there).getFirst();
                    FuelSupply reached = supply(engine);
                    Component says = EngineFeed.says(engine);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: fuel: across in space, its tanks %s; its engine reaches %s and says %s; mass %.3f (%.3f on Earth)",
                            tanks, fuel(reached), says.getString(), mass(there), mass[0]));
                    helper.assertTrue(fuel == 12_000 && oxygen == 6_000 && shownRight, "Its tanks must hold what they held, joined as before: " + tanks);
                    helper.assertTrue(reached.amount(Propellant.HYDROGEN) == 12_000 && reached.amount(Propellant.OXYGEN) == 6_000, "Its engine must reach them there: " + fuel(reached));
                    helper.assertTrue(key(says).equals("message.beyondthecosmos.engine_fuel"), "Its engine must read its fuel: " + key(says));
                    helper.assertTrue(Math.abs(mass(there) - mass[0]) < 0.01, "Its mass must be the same: " + mass(there) + ", " + mass[0]);
                    start[0] = fuel;
                    CraftGravity.exempt(there, true);
                    panelOf(space, network[0]).setControls(0.5f, true);
                })
                .then("burning there", 10, () -> lit(space, network[0]) == 1, () -> {
                    int now = held(find(space, id[0]), Propellant.HYDROGEN);
                    System.out.println("COSMOS_TEST: fuel: lit in space, its hydrogen " + start[0] + " then " + now + " mB");
                    helper.assertTrue(now < start[0], "Its engine must burn the fuel it carried across: " + start[0] + ", then " + now);
                })
                .start();
    }

    private FuelCraftGameTests() {}
}
