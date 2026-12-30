package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.GargantuaHazards;
import com.beyondthecosmos.space.ReentryNews;
import com.beyondthecosmos.space.SpaceFrame;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3d;

/** Create Aeronautics crafts by Gargantua. */
public final class CraftGargantua {
    private static final double BURN_SHARE = 0.25;
    public static int lost, burned;

    public static void register() { NeoForge.EVENT_BUS.addListener(CraftGargantua::tick); }

    private static void tick(ServerTickEvent.Post event) {
        ServerLevel space = event.getServer().getLevel(CelestialBodies.SPACE);
        if (space == null) return;
        var crafts = SubLevelContainer.getContainer(space);
        if (crafts == null) return;
        long time = space.getGameTime();
        List<ServerSubLevel> past = null, burning = null;
        for (ServerSubLevel craft : crafts.getAllSubLevels()) {
            if (craft.isRemoved() || CraftGravity.exempt(craft)) continue;
            Vector3d at = craft.logicalPose().position();
            Vec3 place = SpaceFrame.toTrue(new Vec3(at.x(), at.y(), at.z()), time);
            if (!Gargantua.holds(place)) continue;
            if (GargantuaHazards.pastHorizon(place)) { if (past == null) past = new ArrayList<>(); past.add(craft); }
            else if (GargantuaHazards.inDisk(place) > 0 && CosmosConfig.get(CosmosConfig.GARGANTUA_DISK_BURNS)) {
                if (burning == null) burning = new ArrayList<>();
                burning.add(craft);
            }
        }
        if (past != null) for (ServerSubLevel craft : past) {
            int gone = take(space, craft, 1, false);
            lost++;
            BeyondTheCosmos.LOGGER.info("Gargantua: a craft of {} blocks fell past its horizon", gone);
        }
        if (burning != null) for (ServerSubLevel craft : burning) burned += take(space, craft, BURN_SHARE, true);
    }

    private static int take(ServerLevel space, ServerSubLevel craft, double share, boolean seen) {
        var pose = craft.logicalPose();
        var bounds = craft.getPlot().getBoundingBox();
        if (bounds == null) return 0;
        var level = craft.getLevel();
        RandomSource random = space.getRandom();
        var pos = new BlockPos.MutableBlockPos();
        int gone = 0;
        var handle = seen ? RigidBodyHandle.of(craft) : null;
        Vector3d v = handle != null && handle.isValid() ? handle.getLinearVelocity(new Vector3d()) : new Vector3d();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
            pos.set(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || share < 1 && random.nextDouble() >= share) continue;
            level.setBlock(pos.immutable(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            gone++;
            if (!seen) continue;
            Vector3d at = pose.transformPosition(new Vector3d(x + 0.5, y + 0.5, z + 0.5));
            var news = new ReentryNews.Burned(at.x, at.y, at.z, Block.getId(state), (float) v.x, (float) v.y, (float) v.z);
            for (ServerPlayer player : space.players())
                if (player.position().distanceToSqr(at.x, at.y, at.z) < 768 * 768 && player.connection.hasChannel(ReentryNews.Burned.TYPE))
                    PacketDistributor.sendToPlayer(player, news);
        }
        return gone;
    }

    private CraftGargantua() {}
}
