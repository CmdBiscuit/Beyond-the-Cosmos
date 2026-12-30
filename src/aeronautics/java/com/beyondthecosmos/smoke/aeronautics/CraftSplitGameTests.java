package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.smoke.TestSteps;
import com.beyondthecosmos.space.sable.PlotBounds;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

/** Crafts Sable cuts in pieces. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CraftSplitGameTests {
    private static final String BATCH = "craft_splits";
    private static final int LINE = 9;
    private static final Comparator<BlockPos> LEAST_FIRST = Comparator.comparingInt((BlockPos block) -> block.getX())
            .thenComparingInt(BlockPos::getY).thenComparingInt(BlockPos::getZ);

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void a_craft_cut_twice_stays_the_craft_it_was(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var container = SubLevelContainer.getContainer(level);
        BlockPos first = helper.absolutePos(new BlockPos(1, 8, 1));
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Set<SubLevel> before = new HashSet<>();
        int[] pieces = new int[2];
        long[] putOff = new long[1];
        new TestSteps(helper, 380, () -> {})
                .then("the craft built", 1, () -> {
                    List<BlockPos> blocks = new ArrayList<>();
                    blocks.add(first);
                    blocks.add(first.offset(0, 1, 1));
                    for (int x = 1; x <= LINE; x++) blocks.add(first.offset(x, 0, 0));
                    for (BlockPos at : blocks) level.setBlockAndUpdate(at, Blocks.IRON_BLOCK.defaultBlockState());
                    before.addAll(container.getAllSubLevels());
                    var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
                    level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                            first.getX(), first.getY(), first.getZ(), first.getX() + LINE, first.getY() + 1, first.getZ() + 1));
                    for (var subLevel : container.getAllSubLevels())
                        if (!before.contains(subLevel) && subLevel instanceof ServerSubLevel made
                                && made.logicalPose().position().distance(first.getX() + LINE / 2.0, first.getY() + 0.5, first.getZ() + 0.5) < LINE) craft[0] = made;
                    helper.assertTrue(craft[0] != null, "Sable must make the blocks a craft");
                })
                .then("its first block taken out", 10, () -> {
                    List<BlockPos> plot = blocksOf(level, craft[0]);
                    helper.assertTrue(plot.size() == LINE + 2, "The craft must hold its " + (LINE + 2) + " blocks: " + plot.size());
                    plot.sort(LEAST_FIRST);
                    BlockPos start = plot.getFirst();
                    helper.assertTrue(heat(craft[0], start) == 1, "Sable's heat map must start from the first block assembled (the area's least corner), as this test is"
                            + " built for: its heat there " + heat(craft[0], start));
                    before.clear();
                    before.addAll(container.getAllSubLevels());
                    putOff[0] = PlotBounds.putOff;
                    level.removeBlock(start, false);
                    System.out.println("COSMOS_TEST: craft cut twice: its first block taken out (" + (LINE + 1) + " blocks left: the stray and the line)");
                })
                .then("the stray cut off", 1, () -> !made(container, before).isEmpty(), () -> "no craft made yet; the craft holds " + blocksOf(level, craft[0]).size(), () -> {
                    var made = made(container, before);
                    int kept = blocksOf(level, craft[0]).size();
                    long waited = PlotBounds.putOff - putOff[0];
                    System.out.println("COSMOS_TEST: craft cut twice: the first cut made " + made.size() + " crafts (" + sizes(level, made) + " blocks); the craft holds " + kept
                            + (craft[0].isRemoved() ? ", taken away" : "") + "; chunk boxes left to the move's end " + waited);
                    helper.assertTrue(!craft[0].isRemoved() && kept == LINE, "The line must stay the craft at the first cut: it holds " + kept + (craft[0].isRemoved() ? ", taken away" : ""));
                    helper.assertTrue(made.size() == 1 && blocksOf(level, made.getFirst()).size() == 1, "Only the stray may be cut off: " + sizes(level, made));
                    helper.assertTrue(waited > 0, "The box of the chunk the stray left must be worked out once, at the end of its move");
                })
                .then("the block its heat map starts from taken out", 5, () -> {
                    BlockPos root = rootOf(level, craft[0]);
                    helper.assertTrue(root != null, "The craft's heat map must start from one of its blocks");
                    List<BlockPos> line = blocksOf(level, craft[0]);
                    line.sort(LEAST_FIRST);
                    int at = line.indexOf(root);
                    pieces[0] = Math.max(at, LINE - 1 - at);
                    pieces[1] = Math.min(at, LINE - 1 - at);
                    before.clear();
                    before.addAll(container.getAllSubLevels());
                    level.removeBlock(root, false);
                    System.out.println("COSMOS_TEST: craft cut twice: the block its heat map starts from now, " + (at + 1) + " of the line's " + LINE + ", taken out: pieces of "
                            + pieces[0] + " and " + pieces[1]);
                })
                .then("cut again", 40, () -> {
                    boolean listed = container.getAllSubLevels().contains(craft[0]);
                    var made = made(container, before);
                    int kept = craft[0].isRemoved() ? 0 : blocksOf(level, craft[0]).size();
                    System.out.println("COSMOS_TEST: craft cut twice: two seconds after the second cut the craft is " + (listed && !craft[0].isRemoved() ? "still there" : "GONE")
                            + ", holding " + kept + "; crafts made " + made.size() + " (" + sizes(level, made) + " blocks)");
                    helper.assertTrue(listed && !craft[0].isRemoved(), "The craft must stay the craft it was at the second cut: Sable made what was left of it new crafts (" + sizes(level, made)
                            + " blocks) and took it away");
                    helper.assertTrue(kept == pieces[0], "The craft must keep the larger piece (" + pieces[0] + " blocks): it holds " + kept);
                    helper.assertTrue(made.size() == (pieces[1] > 0 ? 1 : 0), "Only the smaller piece (" + pieces[1] + " blocks) may be cut off: " + sizes(level, made));
                })
                .start();
    }

    private static List<ServerSubLevel> made(SubLevelContainer container, Set<SubLevel> before) {
        List<ServerSubLevel> made = new ArrayList<>();
        for (var subLevel : container.getAllSubLevels()) if (!before.contains(subLevel) && subLevel instanceof ServerSubLevel server && !server.isRemoved()) made.add(server);
        return made;
    }

    private static String sizes(ServerLevel level, List<ServerSubLevel> crafts) {
        List<String> each = new ArrayList<>();
        for (var craft : crafts) each.add(String.valueOf(blocksOf(level, craft).size()));
        return each.isEmpty() ? "none" : String.join(", ", each);
    }

    @Nullable private static BlockPos rootOf(ServerLevel level, ServerSubLevel craft) {
        for (BlockPos block : blocksOf(level, craft)) if (heat(craft, block) == 1) return block;
        return null;
    }

    private static int heat(ServerSubLevel craft, BlockPos at) {
        var plot = craft.getPlot();
        var holder = plot.getChunkHolder(plot.toLocal(new ChunkPos(at)));
        var section = holder == null ? null : holder.getHeatSection(SectionPos.blockToSectionCoord(at.getY()));
        return section == null ? 0 : section.get(at.getX() & 15, at.getY() & 15, at.getZ() & 15);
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
