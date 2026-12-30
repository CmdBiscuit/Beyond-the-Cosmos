package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterLinkerItem;
import com.beyondthecosmos.rocketry.sable.PanelAssembly;
import com.beyondthecosmos.rocketry.sable.SableRocketry;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Crafts made at a control panel without Create Aeronautics. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AssemblyGameTests {
    @GameTest(template = "empty", batch = "assembly", timeoutTicks = 600)
    public static void a_control_panel_makes_the_build_joined_to_it_a_craft(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos middle = helper.absolutePos(new BlockPos(4, 3, 4));
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            level.setBlockAndUpdate(middle.offset(dx, -2, dz), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(middle.offset(dx, -1, dz), Blocks.DIRT.defaultBlockState());
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            level.setBlockAndUpdate(middle.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
        BlockPos panelAt = middle.above(), fence = middle.offset(-1, 1, -1), edge = middle.offset(2, 1, 0),
                grass = middle.offset(2, 0, 0), stone = middle.offset(0, 0, 2), water = middle.offset(-2, -1, 0);
        level.setBlockAndUpdate(panelAt, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(fence, Blocks.OAK_FENCE.defaultBlockState());
        level.setBlockAndUpdate(edge, Blocks.POLISHED_ANDESITE.defaultBlockState());
        level.setBlockAndUpdate(grass, Blocks.SHORT_GRASS.defaultBlockState());
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
        var panel = (ControlPanelBlockEntity) level.getBlockEntity(panelAt);
        UUID network = panel.network();
        var player = helper.makeMockPlayer(GameType.CREATIVE);
        var linker = new ItemStack(RocketryContent.THRUSTER_LINKER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, linker);
        player.setShiftKeyDown(true);

        if (!ThrusterLinkerItem.assembles()) {
            click(player, linker, panelAt);
            helper.assertTrue(network != null && network.equals(linker.get(RocketryContent.LINKED_PANEL.get())),
                    "With Aeronautics installed, a sneak-right-click on a panel must set the linker to it");
            helper.assertTrue(level.getBlockState(panelAt).is(RocketryContent.CONTROL_PANEL.get()), "With Aeronautics installed, the panel must make no craft");
            System.out.println("COSMOS_TEST: assembly: Aeronautics installed, the sneak-click set the linker and made no craft");
            helper.succeed();
            return;
        }
        click(player, linker, panelAt);
        helper.assertTrue(level.getBlockState(panelAt).is(RocketryContent.CONTROL_PANEL.get()), "The first sneak-right-click must only count the blocks");
        helper.assertTrue(PanelAssembly.lastBlocks() == 12, "The build is 12 blocks (the ground, grass, stone and water left out): counted " + PanelAssembly.lastBlocks());
        helper.assertTrue(!linker.has(RocketryContent.LINKED_PANEL.get()), "Counting must not set the linker");
        helper.startSequence()
                .thenExecuteAfter(PanelAssembly.CONFIRM_TICKS + 5, () -> {
                    click(player, linker, panelAt);
                    helper.assertTrue(level.getBlockState(panelAt).is(RocketryContent.CONTROL_PANEL.get()),
                            "A count left longer than five seconds must be counted again, not made a craft");
                })
                .thenExecuteAfter(5, () -> {
                    click(player, linker, panelAt);
                    helper.assertTrue(PanelAssembly.lastBlocks() == 12, "The craft must be made of the build's 12 blocks: " + PanelAssembly.lastBlocks());
                    for (BlockPos gone : new BlockPos[] {panelAt, fence, edge, middle, middle.offset(1, 0, 1), middle.offset(-1, 0, -1)})
                        helper.assertTrue(level.getBlockState(gone).isAir(), "The build's blocks must have gone into the craft: " + level.getBlockState(gone) + " at " + gone);
                    helper.assertTrue(level.getBlockState(grass).is(Blocks.SHORT_GRASS), "Grass touching the build must stay: " + level.getBlockState(grass));
                    helper.assertTrue(level.getBlockState(stone).is(Blocks.STONE), "Stone touching the build must stay: " + level.getBlockState(stone));
                    helper.assertTrue(level.getBlockState(water).is(Blocks.WATER), "Water touching the build must stay: " + level.getBlockState(water));
                    helper.assertTrue(level.getBlockState(middle.below()).is(Blocks.DIRT), "The dirt under the build must stay: " + level.getBlockState(middle.below()));
                })
                .thenWaitUntil(() -> helper.assertTrue(RocketNetworks.panel(level, network) != null, "The panel must be found aboard the craft"))
                .thenExecute(() -> {
                    var aboard = RocketNetworks.panel(level, network);
                    helper.assertTrue(SableRocketry.onCraft(aboard), "The panel must be on the craft");
                    var made = PanelAssembly.click(player, level, aboard);
                    helper.assertTrue(made == PanelAssembly.Result.ON_A_CRAFT, "A click on the panel aboard a craft must make no other: " + made);
                    System.out.println("COSMOS_TEST: assembly: counted 12, counted again after five seconds, made a craft of 12; the ground, grass, stone and water stayed");
                    if (SableCompanion.INSTANCE.getContaining(aboard) instanceof ServerSubLevel craft)
                        SubLevelContainer.getContainer(level).removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
                })
                .thenSucceed();
    }

    private static void click(Player player, ItemStack stack, BlockPos at) {
        stack.getItem().useOn(new UseOnContext(player.level(), player, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
    }
    private AssemblyGameTests() {}
}
