package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.workbench.Workbench;
import com.beyondthecosmos.workbench.WorkbenchBlock;
import com.beyondthecosmos.workbench.WorkbenchContent;
import com.beyondthecosmos.workbench.WorkbenchRecipe;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Workbench: placed whole by its one item, facing whoever places it. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WorkbenchGameTests {
    private static final String BATCH = "workbench";

    @GameTest(template = "empty", batch = BATCH)
    public static void the_bench_is_placed_whole_and_broken_whole(GameTestHelper helper) {
        var level = helper.getLevel();
        var placer = RocketryGameTests.joined(helper, "workbench-placer", false);
        placer.setGameMode(GameType.SURVIVAL);
        BlockPos a = helper.absolutePos(new BlockPos(1, 1, 1));
        placer.teleportTo(a.getX() + 0.5, a.getY(), a.getZ() + 6.5);
        placer.setYRot(180);
        helper.assertTrue(place(placer, a), "The bench must be placed");
        var vise = level.getBlockState(a);
        var print = level.getBlockState(a.east());
        helper.assertTrue(vise.is(WorkbenchContent.WORKBENCH.get()) && vise.getValue(WorkbenchBlock.HALF) == WorkbenchBlock.Half.VISE && vise.getValue(WorkbenchBlock.FACING) == Direction.SOUTH,
                "Its vise's half must stand where clicked, facing the placer: " + vise);
        helper.assertTrue(print.is(WorkbenchContent.WORKBENCH.get()) && print.getValue(WorkbenchBlock.HALF) == WorkbenchBlock.Half.PRINT && print.getValue(WorkbenchBlock.FACING) == Direction.SOUTH,
                "Its blueprint's half must stand to its right as the placer sees it: " + print);
        helper.assertTrue(placer.getMainHandItem().isEmpty(), "One item must place the whole bench");
        BlockPos b = a.offset(3, 0, 0);
        level.setBlockAndUpdate(b.east(), Blocks.STONE.defaultBlockState());
        helper.assertTrue(!place(placer, b) && level.getBlockState(b).isAir() && placer.getMainHandItem().is(WorkbenchContent.WORKBENCH_ITEM.get()),
                "With no room for its blueprint's half the bench must not be placed");
        BlockPos c = a.offset(0, 0, 3);
        placer.setYRot(90);
        helper.assertTrue(place(placer, c) && level.getBlockState(c.north()).is(WorkbenchContent.WORKBENCH.get())
                && level.getBlockState(c.north()).getValue(WorkbenchBlock.HALF) == WorkbenchBlock.Half.PRINT && level.getBlockState(c).getValue(WorkbenchBlock.FACING) == Direction.EAST,
                "Placed looking west it must face east, its blueprint's half north of its vise's: " + level.getBlockState(c.north()));
        level.removeBlock(c, false);
        helper.assertTrue(level.getBlockState(c.north()).isAir(), "A half alone must go too");
        dropped(level, c);
        placer.setYRot(180);

        record Break(String how, boolean atVise, boolean pickaxe, boolean creative, int drops) {}
        var breaks = List.of(new Break("at its vise's half with a pickaxe", true, true, false, 1), new Break("at its blueprint's half with a pickaxe", false, true, false, 1),
                new Break("at its vise's half by hand", true, false, false, 0), new Break("at its blueprint's half by hand", false, false, false, 0),
                new Break("at its blueprint's half in creative", false, false, true, 0), new Break("at its vise's half in creative", true, false, true, 0));
        var creative = RocketryGameTests.joined(helper, "workbench-creative", true);
        creative.setGameMode(GameType.CREATIVE);
        creative.teleportTo(placer.getX(), placer.getY(), placer.getZ());
        List<String> seen = new ArrayList<>();
        for (Break test : breaks) {
            dropped(level, a);
            helper.assertTrue(place(placer, a), "The bench must be placed again (" + test.how() + ")");
            var breaker = test.creative() ? creative : placer;
            breaker.setItemInHand(InteractionHand.MAIN_HAND, test.pickaxe() ? new ItemStack(Items.IRON_PICKAXE) : ItemStack.EMPTY);
            breaker.gameMode.destroyBlock(test.atVise() ? a : a.east());
            helper.assertTrue(level.getBlockState(a).isAir() && level.getBlockState(a.east()).isAir(), "Broken " + test.how() + ", the whole bench must go");
            int drops = dropped(level, a);
            helper.assertTrue(drops == test.drops(), "Broken " + test.how() + " it must drop " + test.drops() + " bench(es), not " + drops);
            seen.add(test.how() + ": " + drops);
        }
        gone(helper, placer);
        gone(helper, creative);
        System.out.println("COSMOS_TEST: workbench: placed whole facing its placer (and refused with no room); broken whole " + String.join(", ", seen));
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void the_bench_makes_parts_from_the_inventory(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bench = bench(helper, new BlockPos(2, 1, 2), Direction.SOUTH);
        var maker = maker(helper, bench, "workbench-maker");
        var inventory = maker.getInventory();
        Item tank = item("oxygen_tank"), cable = item("power_cable"), aerogel = item("aerogel"), silica = item("silica");
        inventory.add(new ItemStack(Items.IRON_INGOT, 10));
        inventory.add(new ItemStack(Items.COPPER_INGOT));
        inventory.add(new ItemStack(Items.DIAMOND, 3));
        helper.assertTrue(make(maker, bench, "oxygen_tank", false) == Workbench.Result.MADE, "Seven iron ingots and a copper one must make an oxygen tank");
        helper.assertTrue(count(inventory, tank) == 1 && count(inventory, Items.IRON_INGOT) == 3 && count(inventory, Items.COPPER_INGOT) == 0 && count(inventory, Items.DIAMOND) == 3,
                "The tank must be made of seven iron and the copper, nothing else taken: " + count(inventory, Items.IRON_INGOT) + " iron, " + count(inventory, Items.DIAMOND) + " diamonds left");
        helper.assertTrue(make(maker, bench, "oxygen_tank", false) == Workbench.Result.SHORT && count(inventory, Items.IRON_INGOT) == 3,
                "Short of what it takes, nothing must be made or taken");
        maker.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COPPER_INGOT));
        inventory.add(new ItemStack(Items.IRON_INGOT, 4));
        helper.assertTrue(make(maker, bench, "oxygen_tank", false) == Workbench.Result.MADE && maker.getOffhandItem().isEmpty() && count(inventory, Items.IRON_INGOT) == 0
                && count(inventory, tank) == 2, "What is in the off hand must be taken as well");
        inventory.add(new ItemStack(Items.DRIED_KELP, 18));
        inventory.add(new ItemStack(Items.COPPER_INGOT, 9));
        var cables = (WorkbenchRecipe) level.getServer().getRecipeManager().byKey(CelestialBodies.id("power_cable")).orElseThrow().value();
        helper.assertTrue(Workbench.stackOf(cables) == new ItemStack(cable).getMaxStackSize() / 12, "A stack's worth of cables must be as many makings as fill a stack: " + Workbench.stackOf(cables));
        helper.assertTrue(make(maker, bench, "power_cable", true) == Workbench.Result.MADE && count(inventory, cable) == 36 && count(inventory, Items.DRIED_KELP) == 0
                && count(inventory, Items.COPPER_INGOT) == 0, "A stack's worth must make as many as there is for: 36 cables, not " + count(inventory, cable));
        inventory.add(new ItemStack(silica, 8));
        inventory.add(new ItemStack(Items.WATER_BUCKET));
        helper.assertTrue(make(maker, bench, "aerogel", false) == Workbench.Result.MADE && count(inventory, aerogel) == 4 && count(inventory, Items.BUCKET) == 1
                && count(inventory, Items.WATER_BUCKET) == 0 && count(inventory, silica) == 0, "Aerogel must take the silica and the water, and give back the bucket");
        helper.assertTrue(Workbench.make(maker, bench, CelestialBodies.id("workbench"), false) == Workbench.Result.NO_PART
                && Workbench.make(maker, bench, CelestialBodies.id("no_such_part"), false) == Workbench.Result.NO_PART, "The bench must make only its own recipes' parts");
        inventory.add(new ItemStack(Items.IRON_INGOT, 7));
        inventory.add(new ItemStack(Items.COPPER_INGOT));
        maker.teleportTo(maker.getX() + 30, maker.getY(), maker.getZ());
        helper.assertTrue(make(maker, bench, "oxygen_tank", false) == Workbench.Result.TOO_FAR && count(inventory, Items.IRON_INGOT) == 7, "From too far nothing must be made");
        stand(maker, bench);
        level.removeBlock(bench, false);
        helper.assertTrue(level.getBlockState(bench.east()).isAir(), "Its other half must go with it");
        helper.assertTrue(make(maker, bench, "oxygen_tank", false) == Workbench.Result.TOO_FAR && count(inventory, Items.IRON_INGOT) == 7, "With no bench there nothing must be made");
        dropped(level, bench);
        gone(helper, maker);
        System.out.println("COSMOS_TEST: workbench: an oxygen tank made once (the off hand's copper too, short refused), 36 cables as a stack's worth, aerogel's bucket given back; refused from 30 blocks off, with no bench, and for no part");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void every_part_is_made_at_the_bench_and_none_on_the_crafting_table(GameTestHelper helper) {
        var recipes = helper.getLevel().getServer().getRecipeManager();
        List<String> crafted = new ArrayList<>();
        for (var holder : recipes.getAllRecipesFor(RecipeType.CRAFTING)) if (holder.id().getNamespace().equals(BeyondTheCosmos.MOD_ID)) crafted.add(holder.id().getPath());
        crafted.sort(null);
        helper.assertTrue(crafted.equals(List.of("gunpowder_from_sulphur", "workbench")),
                "Of the mod's things only the bench itself (and gunpowder from sulphur) must be made on the crafting table: " + crafted);
        var parts = Workbench.parts(recipes);
        var made = new HashMap<Item, String>();
        var tabs = EnumSet.noneOf(WorkbenchRecipe.Tab.class);
        int lastTab = -1;
        for (var part : parts) {
            var recipe = part.value();
            helper.assertTrue(recipe.tab().ordinal() >= lastTab, "The parts list must go tab by tab: " + part.id());
            lastTab = recipe.tab().ordinal();
            tabs.add(recipe.tab());
            String before = made.put(recipe.result().getItem(), part.id().toString());
            helper.assertTrue(before == null, "Each part must be made by one recipe: " + before + " and " + part.id());
            helper.assertTrue(!recipe.ingredients().isEmpty() && !recipe.result().isEmpty(), part.id() + " must take something and make something");
        }
        helper.assertTrue(tabs.size() == WorkbenchRecipe.Tab.values().length, "Every tab must hold parts: " + tabs);
        for (String id : List.of("basic_thruster", "rcs_thruster", "control_panel", "thruster_linker", "main_chute", "heat_shield", "small_landing_strut", "landing_strut",
                "large_landing_strut", "small_side_landing_strut", "medium_side_landing_strut", "large_side_landing_strut", "space_suit_helmet",
                "oxygen_tank", "solar_panel", "battery", "oxygen_supply", "superalloy_ingot", "carbon_fibre", "pressure_hull", "survey_scanner", "medium_thruster",
                "fuel_tank", "oxidizer_tank", "monopropellant_tank", "propellant_canister"))
            helper.assertTrue(made.containsKey(item(id)), id + " must be made at the bench");
        System.out.println("COSMOS_TEST: workbench: " + parts.size() + " parts in " + tabs.size() + " tabs, each by one recipe; on the crafting table only " + crafted);
        helper.succeed();
    }

    static BlockPos bench(GameTestHelper helper, BlockPos relative, Direction facing) {
        var level = helper.getLevel();
        BlockPos vise = helper.absolutePos(relative);
        var state = WorkbenchContent.WORKBENCH.get().defaultBlockState().setValue(WorkbenchBlock.FACING, facing);
        level.setBlock(vise, state.setValue(WorkbenchBlock.HALF, WorkbenchBlock.Half.VISE), Block.UPDATE_CLIENTS);
        level.setBlock(vise.relative(facing.getCounterClockWise()), state.setValue(WorkbenchBlock.HALF, WorkbenchBlock.Half.PRINT), Block.UPDATE_ALL);
        return vise;
    }
    static ServerPlayer maker(GameTestHelper helper, BlockPos bench, String name) {
        var player = RocketryGameTests.joined(helper, name, false);
        player.setGameMode(GameType.SURVIVAL);
        stand(player, bench);
        return player;
    }
    static void stand(ServerPlayer player, BlockPos bench) {
        Vec3 at = Vec3.atBottomCenterOf(bench.relative(player.level().getBlockState(bench).getValue(WorkbenchBlock.FACING), 2));
        player.teleportTo(at.x, at.y, at.z);
    }
    static int count(Inventory inventory, Item item) { return inventory.countItem(item); }
    static void gone(GameTestHelper helper, ServerPlayer player) { helper.getLevel().getServer().getPlayerList().remove(player); }

    private static Workbench.Result make(ServerPlayer maker, BlockPos bench, String part, boolean many) {
        return Workbench.make(maker, bench, CelestialBodies.id(part), many);
    }
    private static Item item(String id) { return BuiltInRegistries.ITEM.get(CelestialBodies.id(id)); }
    private static boolean place(ServerPlayer player, BlockPos at) {
        if (!player.getMainHandItem().is(WorkbenchContent.WORKBENCH_ITEM.get())) player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(WorkbenchContent.WORKBENCH_ITEM.get()));
        ItemStack stack = player.getMainHandItem();
        return stack.getItem().useOn(new UseOnContext(player.level(), player, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false))).consumesAction();
    }
    private static int dropped(ServerLevel level, BlockPos around) {
        int count = 0;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(around).inflate(4))) {
            if (item.getItem().is(WorkbenchContent.WORKBENCH_ITEM.get())) count += item.getItem().getCount();
            item.discard();
        }
        return count;
    }

    private WorkbenchGameTests() {}
}
