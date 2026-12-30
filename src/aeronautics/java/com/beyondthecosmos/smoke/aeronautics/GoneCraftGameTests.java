package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.heat.SubLevelHeatMapManager;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A craft taken away while it breaks apart. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GoneCraftGameTests {
    private static final String BATCH = "gone_crafts";
    private static final AtomicReference<ServerSubLevel> GOES_WHILE_CUT = new AtomicReference<>();
    private static final AtomicBoolean WENT_WHILE_CUT = new AtomicBoolean();
    private static final AtomicBoolean LISTENING = new AtomicBoolean();

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void a_craft_taken_away_while_breaking_apart_stops_nothing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var container = SubLevelContainer.getContainer(level);
        ServerSubLevel craft = rowCraft(helper, level, container);
        helper.runAfterDelay(10, () -> {
            BlockPos middle = middleOf(helper, level, craft);
            var others = new HashSet<>(container.getAllSubLevels());
            level.removeBlock(middle, false);
            craft.markRemoved();
            System.out.println("COSMOS_TEST: gone craft: its middle block at " + middle + " taken out and the craft marked gone; " + others.size() + " crafts in the world");
            helper.runAfterDelay(5, () -> {
                boolean stillThere = container.getAllSubLevels().contains(craft);
                long pieces = container.getAllSubLevels().stream().filter(subLevel -> !others.contains(subLevel)).count();
                System.out.println("COSMOS_TEST: gone craft: five ticks on, still listed " + stillThere + ", new crafts " + pieces);
                helper.assertTrue(!stillThere, "Sable must drop the craft marked gone");
                helper.assertTrue(pieces == 0, "No piece of a craft marked gone may become a craft of its own: " + pieces);
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void a_craft_taken_away_while_being_cut_up_stops_nothing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var container = SubLevelContainer.getContainer(level);
        ServerSubLevel craft = rowCraft(helper, level, container);
        if (LISTENING.compareAndSet(false, true)) SubLevelHeatMapManager.addSplitListener((world, bounds, blocks) -> {
            ServerSubLevel goes = GOES_WHILE_CUT.get();
            if (goes == null || goes.isRemoved() || blocks.isEmpty()) return;
            if (SableCompanion.INSTANCE.getContaining(world, blocks.iterator().next()) != goes) return;
            goes.markRemoved();
            WENT_WHILE_CUT.set(true);
        });
        helper.runAfterDelay(10, () -> {
            BlockPos middle = middleOf(helper, level, craft);
            var others = new HashSet<>(container.getAllSubLevels());
            WENT_WHILE_CUT.set(false);
            GOES_WHILE_CUT.set(craft);
            level.removeBlock(middle, false);
            System.out.println("COSMOS_TEST: craft gone while cut up: its middle block at " + middle + " taken out; the craft goes as its piece is about to be made a craft");
            helper.runAfterDelay(5, () -> {
                GOES_WHILE_CUT.set(null);
                boolean went = WENT_WHILE_CUT.get();
                boolean stillThere = container.getAllSubLevels().contains(craft);
                long pieces = container.getAllSubLevels().stream().filter(subLevel -> !others.contains(subLevel)).count();
                System.out.println("COSMOS_TEST: craft gone while cut up: five ticks on, taken away mid-cut " + went + ", still listed " + stillThere + ", new crafts " + pieces);
                helper.assertTrue(went, "Sable must have begun making the cut-off pair a craft (the listener took the craft away then)");
                helper.assertTrue(!stillThere, "Sable must drop the craft taken away");
                helper.assertTrue(pieces == 0, "No piece of a craft taken away may become a craft of its own: " + pieces);
                helper.succeed();
            });
        });
    }

    private static ServerSubLevel rowCraft(GameTestHelper helper, ServerLevel level, SubLevelContainer container) {
        BlockPos start = helper.absolutePos(new BlockPos(1, 8, 1));
        for (int x = 0; x < 5; x++) level.setBlockAndUpdate(start.offset(x, 0, 0), Blocks.IRON_BLOCK.defaultBlockState());
        var before = new HashSet<>(container.getAllSubLevels());
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                start.getX(), start.getY(), start.getZ(), start.getX() + 4, start.getY(), start.getZ()));
        ServerSubLevel made = null;
        for (var subLevel : container.getAllSubLevels())
            if (!before.contains(subLevel) && subLevel instanceof ServerSubLevel server && subLevel.logicalPose().position().distance(start.getX() + 2.5, start.getY() + 0.5, start.getZ() + 0.5) < 4) made = server;
        helper.assertTrue(made != null, "Sable must make the row a craft");
        return made;
    }

    private static BlockPos middleOf(GameTestHelper helper, ServerLevel level, ServerSubLevel craft) {
        List<BlockPos> blocks = blocksOf(level, craft);
        helper.assertTrue(blocks.size() == 5, "The craft must hold its five blocks: " + blocks.size());
        blocks.sort(Comparator.comparingInt((BlockPos block) -> block.getX()).thenComparingInt(block -> block.getZ()));
        return blocks.get(2);
    }

    private static List<BlockPos> blocksOf(ServerLevel level, ServerSubLevel craft) {
        var bounds = craft.getPlot().getBoundingBox();
        List<BlockPos> found = new ArrayList<>();
        if (bounds == null) return found;
        var at = new BlockPos.MutableBlockPos();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++)
            if (!level.getBlockState(at.set(x, y, z)).isAir()) found.add(at.immutable());
        return found;
    }
}
