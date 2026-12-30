package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.fuel.EngineFeed;
import com.beyondthecosmos.fuel.Fuel;
import com.beyondthecosmos.fuel.FuelContent;
import com.beyondthecosmos.fuel.FuelSupply;
import com.beyondthecosmos.fuel.FusionCharge;
import com.beyondthecosmos.fuel.Propellant;
import com.beyondthecosmos.fuel.PropellantCanisterItem;
import com.beyondthecosmos.fuel.RocketTankBlock;
import com.beyondthecosmos.fuel.RocketTankBlockEntity;
import com.beyondthecosmos.fuel.TankGroup;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.power.BatteryBlockEntity;
import com.beyondthecosmos.power.ElectrolyserBlockEntity;
import com.beyondthecosmos.power.PowerContent;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.space.CelestialBodies;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Rocket fuel in the world: tanks joining as built and filling from the bottom. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FuelGameTests {
    private static final String BATCH = "fuel";

    @BeforeBatch(batch = BATCH) public static void fuelNeeded(ServerLevel level) { Fuel.forced = true; }
    @AfterBatch(batch = BATCH) public static void fuelAsSet(ServerLevel level) { Fuel.forced = null; }

    private static ServerLevel moon(GameTestHelper helper) { return helper.getLevel().getServer().getLevel(CelestialBodies.MOON_DIMENSION); }
    static BlockPos place(ServerLevel level, int k) {
        int x = -12000 - 96 * k, z = 8000;
        for (int cx = (x - 8) >> 4; cx <= (x + 16) >> 4; cx++) for (int cz = (z - 8) >> 4; cz <= (z + 16) >> 4; cz++) {
            level.setChunkForced(cx, cz, true);
            level.getChunk(cx, cz);
        }
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        return new BlockPos(x, Math.min(ground + 24, level.getMaxBuildHeight() - 20), z);
    }
    static void letGo(ServerLevel level, BlockPos at) {
        for (int cx = (at.getX() - 8) >> 4; cx <= (at.getX() + 16) >> 4; cx++) for (int cz = (at.getZ() - 8) >> 4; cz <= (at.getZ() + 16) >> 4; cz++)
            level.setChunkForced(cx, cz, false);
    }
    static void clear(ServerLevel level, BlockPos at) {
        for (BlockPos each : BlockPos.betweenClosed(at.offset(-6, -3, -6), at.offset(6, 6, 6)))
            if (!level.getBlockState(each).isAir()) level.setBlock(each, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
    static RocketTankBlockEntity tank(ServerLevel level, BlockPos pos, Propellant kind) {
        level.setBlockAndUpdate(pos, FuelContent.tankFor(kind).defaultBlockState());
        return (RocketTankBlockEntity) level.getBlockEntity(pos);
    }
    static TankGroup group(ServerLevel level, BlockPos pos) { return ((RocketTankBlockEntity) level.getBlockEntity(pos)).group(); }
    static int shown(ServerLevel level, BlockPos pos) { return level.getBlockState(pos).getValue(RocketTankBlock.FILL); }
    static IFluidHandler handler(ServerLevel level, BlockPos pos) { return level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null); }
    static ControlPanelBlockEntity panel(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, RocketryContent.CONTROL_PANEL.get().defaultBlockState());
        return (ControlPanelBlockEntity) level.getBlockEntity(pos);
    }
    static ThrusterBlockEntity engine(ServerLevel level, BlockPos pos, Block block, UUID network) {
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(ThrusterBlock.FACING, Direction.DOWN));
        var engine = (ThrusterBlockEntity) level.getBlockEntity(pos);
        engine.pair(network);
        return engine;
    }
    static ItemStack canister(Propellant kind, int amount) {
        var stack = new ItemStack(FuelContent.CANISTER.get());
        stack.set(FuelContent.CANISTER_CONTENT.get(), SimpleFluidContent.copyOf(kind.stack(amount)));
        return stack;
    }
    static ItemInteractionResult use(ServerLevel level, ServerPlayer player, BlockPos pos) {
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        return level.getBlockState(pos).useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit);
    }
    static String key(Component message) { return message.getContents() instanceof TranslatableContents t ? t.getKey() : message.getString(); }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void tanks_join_as_built_fill_from_the_bottom_and_join_again_when_one_is_broken(GameTestHelper helper) {
        ServerLevel moon = moon(helper);
        BlockPos p = place(moon, 0);
        int[] waited = {0};
        new TestSteps(helper, 180, () -> { clear(moon, p); letGo(moon, p); })
                .then("built", 1, () -> {
                    clear(moon, p);
                    for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) for (int y = 0; y < 3; y++) tank(moon, p.offset(x, y, z), Propellant.HYDROGEN);
                    for (int y = 0; y < 2; y++) tank(moon, p.offset(2, y, 0), Propellant.OXYGEN);
                })
                .then("joined; filled and drawn", 3, () -> group(moon, p).shape().equals("2×2×3") && group(moon, p.offset(2, 0, 0)).shape().equals("1×1×2")
                        || ++waited[0] >= 100, () -> {
                    TankGroup fuel = group(moon, p), oxidizer = group(moon, p.offset(2, 0, 0));
                    System.out.println("COSMOS_TEST: fuel: built, a " + fuel.shape() + " fuel tank of " + fuel.capacity() + " mB and a " + oxidizer.shape() + " oxidizer tank of "
                            + oxidizer.capacity());
                    helper.assertTrue(fuel.shape().equals("2×2×3") && fuel.members().size() == 12 && fuel.capacity() == 96_000,
                            "The twelve fuel tank blocks must be one 2x2 tank three high: " + fuel.shape() + ", " + fuel.capacity() + " mB");
                    helper.assertTrue(oxidizer.shape().equals("1×1×2") && oxidizer.capacity() == 16_000, "The oxidizer tank must be a tank of its own: " + oxidizer.shape());
                    helper.assertTrue(moon.getBlockState(p).getValue(PipeBlock.EAST) && !moon.getBlockState(p.offset(1, 0, 0)).getValue(PipeBlock.EAST),
                            "The fuel tank's blocks must show joined to each other, not to the oxidizer tank");
                    IFluidHandler top = handler(moon, p.offset(1, 2, 1)), bottom = handler(moon, p);
                    int in = top.fill(Propellant.HYDROGEN.stack(20_000), IFluidHandler.FluidAction.EXECUTE);
                    int wrong = top.fill(Propellant.OXYGEN.stack(1_000), IFluidHandler.FluidAction.EXECUTE);
                    var out = bottom.drain(4_000, IFluidHandler.FluidAction.EXECUTE);
                    StringBuilder layers = new StringBuilder();
                    for (int y = 0; y < 3; y++) {
                        layers.append(y == 0 ? "" : " / ");
                        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
                            var block = (RocketTankBlockEntity) moon.getBlockEntity(p.offset(x, y, z));
                            layers.append(block.amount()).append('(').append(shown(moon, p.offset(x, y, z))).append(") ");
                            boolean right = y == 0 ? block.amount() == 4_000 && shown(moon, p.offset(x, y, z)) == 4 : block.amount() == 0 && shown(moon, p.offset(x, y, z)) == 0;
                            helper.assertTrue(right, "The fuel must lie level in the bottom layer, 4 buckets a block: " + layers);
                        }
                    }
                    System.out.println("COSMOS_TEST: fuel: 20 buckets in at the top (" + in + " went), oxygen refused (" + wrong + " went), 4 drawn at the bottom ("
                            + out.getAmount() + "): each block, bottom up, holds " + layers);
                    helper.assertTrue(in == 20_000 && wrong == 0 && out.getAmount() == 4_000 && Propellant.of(out) == Propellant.HYDROGEN && group(moon, p).amount() == 16_000,
                            "Twenty buckets must go in, four come out, no oxygen go in: " + in + ", " + out.getAmount() + ", " + wrong);
                    moon.setBlockAndUpdate(p.offset(1, 2, 1), Blocks.AIR.defaultBlockState());
                })
                .then("joined again", 2, () -> {
                    TankGroup fuel = group(moon, p);
                    StringBuilder tops = new StringBuilder();
                    for (BlockPos top : new BlockPos[] {p.offset(0, 2, 0), p.offset(1, 2, 0), p.offset(0, 2, 1)}) {
                        TankGroup alone = group(moon, top);
                        tops.append(alone.shape()).append(' ').append(alone.amount()).append("; ");
                        helper.assertTrue(alone.shape().equals("1×1×1") && alone.amount() == 0, "Each top block left must be an empty tank of its own: " + tops);
                    }
                    System.out.println("COSMOS_TEST: fuel: a top corner broken, the rest a " + fuel.shape() + " tank holding " + fuel.amount() + " mB; the top blocks: " + tops);
                    helper.assertTrue(fuel.shape().equals("2×2×2") && fuel.amount() == 16_000 && shown(moon, p) == 4,
                            "The rest must join again as a 2x2 tank two high still holding 16 buckets: " + fuel.shape() + ", " + fuel.amount());
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void a_canister_pours_into_its_own_tank_and_an_empty_one_draws_from_one(GameTestHelper helper) {
        ServerLevel moon = moon(helper);
        BlockPos p = place(moon, 1);
        ServerPlayer someone = FakePlayerFactory.get(moon, new GameProfile(UUID.randomUUID(), "fuel-canister"));
        new TestSteps(helper, 180, () -> { clear(moon, p); letGo(moon, p); })
                .then("an oxidizer tank two high", 1, () -> {
                    clear(moon, p);
                    tank(moon, p, Propellant.OXYGEN);
                    tank(moon, p.above(), Propellant.OXYGEN);
                })
                .then("poured, refused, drawn", 3, () -> {
                    someone.setItemInHand(InteractionHand.MAIN_HAND, canister(Propellant.OXYGEN, PropellantCanisterItem.CAPACITY));
                    var poured = use(moon, someone, p.above());
                    int afterPour = group(moon, p).amount(), bottom = shown(moon, p), top = shown(moon, p.above());
                    var emptied = PropellantCanisterItem.held(someone.getMainHandItem());
                    someone.setItemInHand(InteractionHand.MAIN_HAND, canister(Propellant.HYDROGEN, PropellantCanisterItem.CAPACITY));
                    var refused = use(moon, someone, p);
                    int afterWrong = group(moon, p).amount(), keptHydrogen = PropellantCanisterItem.held(someone.getMainHandItem()).getAmount();
                    someone.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FuelContent.CANISTER.get()));
                    var drew = use(moon, someone, p);
                    var drawn = PropellantCanisterItem.held(someone.getMainHandItem());
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: fuel: a canister of oxygen poured (%s): the tank holds %d mB (windows %d, %d), the canister %d; hydrogen (%s): the tank %d,"
                                    + " the canister keeps %d; an empty canister (%s) drew %d mB of %s, the tank left %d", poured, afterPour, bottom, top, emptied.getAmount(), refused, afterWrong,
                            keptHydrogen, drew, drawn.getAmount(), Propellant.of(drawn), group(moon, p).amount()));
                    helper.assertTrue(afterPour == 8_000 && bottom == 8 && top == 0 && emptied.isEmpty(), "The full canister must pour its eight buckets in, to the bottom: " + afterPour);
                    helper.assertTrue(afterWrong == 8_000 && keptHydrogen == 8_000, "A canister of liquid hydrogen must be refused by an oxidizer tank");
                    helper.assertTrue(drawn.getAmount() == 8_000 && Propellant.of(drawn) == Propellant.OXYGEN && group(moon, p).amount() == 0 && shown(moon, p) == 0,
                            "The empty canister must draw the eight buckets back out: " + drawn.getAmount());
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void small_draws_empty_every_tank_alike(GameTestHelper helper) {
        ServerLevel moon = moon(helper);
        BlockPos p = place(moon, 6);
        int[] high = {1, 1, 2, 3, 5};
        BlockPos[] feet = {p.offset(-4, 0, 0), p.offset(-2, 0, 0), p, p.offset(2, 0, 0), p.offset(4, 0, 0)};
        new TestSteps(helper, 180, () -> { clear(moon, p); letGo(moon, p); })
                .then("five monopropellant tanks", 1, () -> {
                    clear(moon, p);
                    for (int k = 0; k < feet.length; k++) for (int y = 0; y < high[k]; y++) tank(moon, feet[k].above(y), Propellant.MONOPROPELLANT);
                })
                .then("drawn from a little at a time", 3, () -> group(moon, feet[4]).capacity() == 5 * RocketTankBlockEntity.CAPACITY
                        && group(moon, feet[3]).capacity() == 3 * RocketTankBlockEntity.CAPACITY && group(moon, feet[2]).capacity() == 2 * RocketTankBlockEntity.CAPACITY, () -> {
                    List<BlockPos> blocks = new ArrayList<>();
                    for (int k = 0; k < feet.length; k++) {
                        group(moon, feet[k]).fill(Integer.MAX_VALUE, true);
                        for (int y = 0; y < high[k]; y++) blocks.add(feet[k].above(y));
                    }
                    var supply = FuelSupply.among(moon, blocks);
                    int full = supply.amount(Propellant.MONOPROPELLANT), asked = 0, drawn = 0;
                    for (int k = 0; asked < full / 2; k++) {
                        int want = 1 + k % 3 % 2;
                        asked += want;
                        drawn += supply.draw(Propellant.MONOPROPELLANT, want);
                    }
                    double least = 1, most = 0;
                    StringBuilder each = new StringBuilder();
                    for (int k = 0; k < feet.length; k++) {
                        var group = group(moon, feet[k]);
                        double left = group.amount() / (double) group.capacity();
                        least = Math.min(least, left);
                        most = Math.max(most, left);
                        each.append(String.format(Locale.ROOT, " %.3f", left));
                    }
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: fuel: %d of %d mB of monopropellant drawn 1 or 2 at a time from tanks of 1, 1, 2, 3 and 5 blocks: left in each%s", drawn, full, each));
                    helper.assertTrue(full == 12 * RocketTankBlockEntity.CAPACITY, "The five tanks must be full: " + full);
                    helper.assertTrue(drawn == asked && supply.amount(Propellant.MONOPROPELLANT) == full - asked, "What is asked for must be drawn: " + drawn + " of " + asked);
                    helper.assertTrue(most - least < 0.02, "The tanks must empty together: left in each" + each);
                    int last = supply.draw(Propellant.MONOPROPELLANT, full);
                    helper.assertTrue(last == full - asked && supply.amount(Propellant.MONOPROPELLANT) == 0, "All that is left must come out: " + last + " of " + (full - asked));
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 800)
    public static void an_engine_burns_what_it_reaches_two_parts_to_one_sputters_and_runs_dry(GameTestHelper helper) {
        ServerLevel moon = moon(helper);
        BlockPos p = place(moon, 2);
        ThrusterBlockEntity[] engine = new ThrusterBlockEntity[1];
        ControlPanelBlockEntity[] panel = new ControlPanelBlockEntity[1];
        int[] start = new int[2];
        float[] top = new float[1];
        boolean[] coughed = new boolean[1];
        new TestSteps(helper, 780, () -> { clear(moon, p); letGo(moon, p); })
                .then("built", 1, () -> {
                    clear(moon, p);
                    panel[0] = panel(moon, p.east(3));
                    engine[0] = engine(moon, p, RocketryContent.BASIC_THRUSTER.get(), panel[0].network());
                    tank(moon, p.north(), Propellant.HYDROGEN).group().fill(8_000, true);
                    tank(moon, p.north(2), Propellant.OXYGEN).group().fill(4_000, true);
                    tank(moon, p.south(3), Propellant.OXYGEN).group().fill(8_000, true);
                })
                .then("what it reaches; lit", 2, () -> {
                    var supply = FuelSupply.find(engine[0], false, null).supply();
                    Component says = EngineFeed.says(engine[0]);
                    System.out.println("COSMOS_TEST: fuel: the engine reaches " + supply.amount(Propellant.HYDROGEN) + " of " + supply.capacity(Propellant.HYDROGEN) + " mB of liquid hydrogen and "
                            + supply.amount(Propellant.OXYGEN) + " of " + supply.capacity(Propellant.OXYGEN) + " of liquid oxygen; it says " + says.getString());
                    helper.assertTrue(supply.amount(Propellant.HYDROGEN) == 8_000 && supply.amount(Propellant.OXYGEN) == 4_000 && supply.capacity(Propellant.OXYGEN) == 8_000,
                            "The engine must reach the tank against it and the one against that, not the one three blocks off");
                    helper.assertTrue(key(says).equals("message.beyondthecosmos.engine_fuel"), "A right-click must read its fuel: " + key(says));
                    panel[0].setControls(1, true);
                })
                .then("at full power", 1, () -> engine[0].power() >= 0.99f, () -> {
                    var supply = FuelSupply.find(engine[0], false, null).supply();
                    start[0] = supply.amount(Propellant.HYDROGEN);
                    start[1] = supply.amount(Propellant.OXYGEN);
                })
                .then("ten ticks of it", 10, () -> {
                    var supply = FuelSupply.find(engine[0], false, null).supply();
                    int hydrogen = start[0] - supply.amount(Propellant.HYDROGEN), oxygen = start[1] - supply.amount(Propellant.OXYGEN);
                    double[] rate = EngineFeed.rates(engine[0]);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: fuel: ten ticks at full power burned %d mB of liquid hydrogen and %d of liquid oxygen (%.1f and %.1f a tick expected)",
                            hydrogen, oxygen, rate[0], rate[1]));
                    helper.assertTrue(Math.abs(hydrogen - rate[0] * 10) <= rate[0] * 0.5 + 2 && Math.abs(oxygen - rate[1] * 10) <= rate[1] * 0.5 + 2,
                            "It must burn its push over its exhaust speed in mass: " + hydrogen + " and " + oxygen + " mB in ten ticks");
                    helper.assertTrue(Math.abs(hydrogen - 2 * oxygen) <= 3, "Two parts of hydrogen to one of oxygen: " + hydrogen + " to " + oxygen);
                })
                .then("sputtered and dry", 1, () -> {
                    float power = engine[0].power();
                    top[0] = Math.max(top[0], power);
                    if (!engine[0].feed().dry() && power > 0 && power < top[0] - 0.2f) coughed[0] = true;
                    return engine[0].feed().dry();
                }, () -> {
                    var supply = FuelSupply.find(engine[0], false, null).supply();
                    int far = group(moon, p.south(3)).amount();
                    System.out.println("COSMOS_TEST: fuel: dry, power " + engine[0].power() + ", coughed before " + coughed[0] + "; left " + supply.amount(Propellant.HYDROGEN) + " mB of hydrogen, "
                            + supply.amount(Propellant.OXYGEN) + " of oxygen; the far tank " + far);
                    helper.assertTrue(coughed[0], "Nearly out, it must sputter, its push dropping in fits");
                    helper.assertTrue(engine[0].power() == 0 && (supply.amount(Propellant.HYDROGEN) == 0 || supply.amount(Propellant.OXYGEN) == 0), "Dry, it must be out, its tanks empty");
                    helper.assertTrue(far == 8_000, "The tank it does not reach must be untouched: " + far);
                })
                .then("NO FUEL on its panel", 1, () -> panel[0].dryEngines() == 1, () -> panel[0].setControls(0, true))
                .then("the throttle closed: not out", 2, () -> !engine[0].feed().dry() && panel[0].dryEngines() == 0, () -> {
                    group(moon, p.north()).fill(2_000, true);
                    group(moon, p.north(2)).fill(1_000, true);
                    panel[0].setControls(1, true);
                })
                .then("fed and lit again", 1, () -> engine[0].power() > 0.3f && !engine[0].feed().dry(),
                        () -> System.out.println("COSMOS_TEST: fuel: fed again, the engine lights: power " + engine[0].power()))
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void the_electrolyser_fills_the_propellant_tanks_it_touches(GameTestHelper helper) {
        ServerLevel moon = moon(helper);
        BlockPos p = place(moon, 3), e = p.east();
        BlockPos[] tanks = {e.north(), e.south(), e.above()};
        IntUnaryOperator made = k -> group(moon, tanks[k]).amount() + ((ElectrolyserBlockEntity) moon.getBlockEntity(e)).store(Propellant.values()[k]);
        int[] before = new int[4];
        new TestSteps(helper, 380, () -> { clear(moon, p); letGo(moon, p); })
                .then("built", 1, () -> {
                    clear(moon, p);
                    moon.setBlockAndUpdate(p, PowerContent.BATTERY.get().defaultBlockState());
                    ((BatteryBlockEntity) moon.getBlockEntity(p)).set(BatteryBlockEntity.CAPACITY);
                    moon.setBlockAndUpdate(e, PowerContent.ELECTROLYSER.get().defaultBlockState());
                    ((ElectrolyserBlockEntity) moon.getBlockEntity(e)).setWater(4_000);
                    ((ElectrolyserBlockEntity) moon.getBlockEntity(e)).setOxygen(ElectrolyserBlockEntity.OXYGEN_MOST);
                    for (int k = 0; k < 3; k++) tank(moon, tanks[k], Propellant.values()[k]);
                })
                .then("making propellant", 2, () -> ((ElectrolyserBlockEntity) moon.getBlockEntity(e)).propellantNow() > 0, () -> {
                    before[0] = ((ElectrolyserBlockEntity) moon.getBlockEntity(e)).water();
                    for (int k = 0; k < 3; k++) before[k + 1] = made.applyAsInt(k);
                })
                .then("100 ticks of it", 100, () -> {
                    var it = (ElectrolyserBlockEntity) moon.getBlockEntity(e);
                    int hydrogen = made.applyAsInt(0) - before[1], oxygen = made.applyAsInt(1) - before[2], mono = made.applyAsInt(2) - before[3], used = before[0] - it.water();
                    int[] inTanks = {group(moon, tanks[0]).amount(), group(moon, tanks[1]).amount(), group(moon, tanks[2]).amount()};
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: fuel: in 100 ticks the electrolyser made %d mB of liquid hydrogen, %d of liquid oxygen and %d of monopropellant"
                            + " from %d mB of water; its tanks hold %d, %d, %d", hydrogen, oxygen, mono, used, inTanks[0], inTanks[1], inTanks[2]));
                    helper.assertTrue(inTanks[0] > 0 && inTanks[1] > 0 && inTanks[2] > 0, "Each tank against it must fill: " + Arrays.toString(inTanks));
                    helper.assertTrue(Math.abs(hydrogen - 2 * oxygen) <= 2, "Two parts of hydrogen to one of oxygen: " + hydrogen + " to " + oxygen);
                    helper.assertTrue(Math.abs(used - (hydrogen + 2 * mono)) <= 2, "Its propellant must come from the water it takes: " + used + " mB for " + hydrogen + " and " + mono);
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void the_fusion_torch_burns_its_helium3_and_deuterium(GameTestHelper helper) {
        ServerLevel moon = moon(helper);
        BlockPos p = place(moon, 4);
        ThrusterBlockEntity[] torch = new ThrusterBlockEntity[1];
        ControlPanelBlockEntity[] panel = new ControlPanelBlockEntity[1];
        new TestSteps(helper, 380, () -> { clear(moon, p); letGo(moon, p); })
                .then("built", 1, () -> {
                    clear(moon, p);
                    panel[0] = panel(moon, p.east(3));
                    torch[0] = engine(moon, p, RocketryContent.FUSION_TORCH.get(), panel[0].network());
                    helper.assertTrue(torch[0].fusion() != null, "The fusion torch must carry its charge");
                    torch[0].fusion().set(0, 0, 60);
                    var inlet = moon.getCapability(Capabilities.ItemHandler.BLOCK, p, Direction.UP);
                    ItemStack refused = inlet.insertItem(0, new ItemStack(OresContent.DEUTERIUM.get(), 1), false);
                    ItemStack left = inlet.insertItem(0, new ItemStack(OresContent.HELIUM3.get(), 2), false);
                    System.out.println("COSMOS_TEST: fuel: a hopper's way: deuterium into the helium-3 slot left " + refused.getCount() + ", two helium-3 left " + left.getCount()
                            + "; the torch holds " + torch[0].fusion().helium() + " helium-3, " + torch[0].fusion().deuterium() + " deuterium");
                    helper.assertTrue(refused.getCount() == 1 && left.isEmpty() && torch[0].fusion().helium() == 2 && torch[0].fusion().deuterium() == 0,
                            "Helium-3 must go in its slot, deuterium not");
                    panel[0].setControls(1, true);
                })
                .then("lit", 1, () -> torch[0].power() > 0.5f, () -> {})
                .then("dry", 1, () -> torch[0].feed().dry(), () -> {
                    var charge = torch[0].fusion();
                    System.out.println("COSMOS_TEST: fuel: the torch ran dry: burning " + charge.burning() + ", helium-3 " + charge.helium() + ", deuterium " + charge.deuterium());
                    helper.assertTrue(torch[0].power() == 0 && charge.burning() == 0 && charge.helium() == 2, "With no pair to light it must go out, its helium-3 kept");
                    ItemStack left = moon.getCapability(Capabilities.ItemHandler.BLOCK, p, Direction.UP).insertItem(1, new ItemStack(OresContent.DEUTERIUM.get(), 1), false);
                    helper.assertTrue(left.isEmpty(), "Deuterium must go in its own slot");
                })
                .then("a pair lit", 1, () -> torch[0].power() > 0.5f && !torch[0].feed().dry(), () -> {
                    var charge = torch[0].fusion();
                    Component says = EngineFeed.says(torch[0]);
                    System.out.println("COSMOS_TEST: fuel: fed a deuterium, the torch burns on: helium-3 " + charge.helium() + ", deuterium " + charge.deuterium() + ", burning "
                            + charge.burning() + " ticks; it says " + says.getString());
                    helper.assertTrue(charge.helium() == 1 && charge.deuterium() == 0 && charge.burning() > FusionCharge.PAIR_TICKS - 40,
                            "It must light a pair of the two, two minutes of it ahead: " + charge.burning());
                    helper.assertTrue(key(says).equals("message.beyondthecosmos.fusion_torch"), "A right-click must read its charge: " + key(says));
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void create_fluid_tanks_feed_an_engine(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            System.out.println("COSMOS_TEST: fuel: no Create in this game: its fluid tanks not tested");
            helper.succeed();
            return;
        }
        ServerLevel moon = moon(helper);
        BlockPos p = place(moon, 5);
        Block createTank = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", "fluid_tank"));
        ThrusterBlockEntity[] engine = new ThrusterBlockEntity[1];
        ControlPanelBlockEntity[] panel = new ControlPanelBlockEntity[1];
        int[] start = new int[2];
        new TestSteps(helper, 280, () -> { clear(moon, p); letGo(moon, p); })
                .then("built", 1, () -> {
                    clear(moon, p);
                    panel[0] = panel(moon, p.east(3));
                    engine[0] = engine(moon, p, RocketryContent.BASIC_THRUSTER.get(), panel[0].network());
                    moon.setBlockAndUpdate(p.north(), createTank.defaultBlockState());
                    moon.setBlockAndUpdate(p.south(), createTank.defaultBlockState());
                })
                .then("filled", 3, () -> handler(moon, p.north()) != null && handler(moon, p.south()) != null, () -> {
                    int hydrogen = handler(moon, p.north()).fill(Propellant.HYDROGEN.stack(4_000), IFluidHandler.FluidAction.EXECUTE);
                    int oxygen = handler(moon, p.south()).fill(Propellant.OXYGEN.stack(2_000), IFluidHandler.FluidAction.EXECUTE);
                    helper.assertTrue(hydrogen == 4_000 && oxygen == 2_000, "Create's tanks must take the propellant: " + hydrogen + ", " + oxygen);
                })
                .then("reached; lit", 2, () -> {
                    var supply = FuelSupply.find(engine[0], false, null).supply();
                    System.out.println("COSMOS_TEST: fuel: the engine reaches Create's tanks: " + supply.amount(Propellant.HYDROGEN) + " mB of liquid hydrogen, " + supply.amount(Propellant.OXYGEN)
                            + " of liquid oxygen");
                    helper.assertTrue(supply.amount(Propellant.HYDROGEN) == 4_000 && supply.amount(Propellant.OXYGEN) == 2_000, "The engine must reach Create's fluid tanks against it");
                    start[0] = supply.amount(Propellant.HYDROGEN);
                    start[1] = supply.amount(Propellant.OXYGEN);
                    panel[0].setControls(1, true);
                })
                .then("burning from them", 10, () -> engine[0].power() > 0.5f, () -> {
                    var supply = FuelSupply.find(engine[0], false, null).supply();
                    int hydrogen = start[0] - supply.amount(Propellant.HYDROGEN), oxygen = start[1] - supply.amount(Propellant.OXYGEN);
                    System.out.println("COSMOS_TEST: fuel: burning from Create's tanks: " + hydrogen + " mB of hydrogen and " + oxygen + " of oxygen gone");
                    helper.assertTrue(hydrogen > 0 && Math.abs(hydrogen - 2 * oxygen) <= 3, "It must burn from Create's tanks, two parts to one: " + hydrogen + " to " + oxygen);
                })
                .start();
    }

    private FuelGameTests() {}
}
