package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.Crush;
import com.beyondthecosmos.space.GiantWorld;
import com.beyondthecosmos.space.ReentryNews;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3d;

/** Create Aeronautics crafts sunk deep into a gas giant are crushed. */
public final class CraftCrush {
    private static final double SHARE = 1 / 12.0;
    public static int crushed;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(CraftCrush::tick);
        Crush.shelter = CraftCrush::sheltered;
    }

    private static final int CABIN_REACH = 4;
    public static boolean sheltered(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel world)) return false;
        var crafts = SubLevelContainer.getContainer(world);
        if (crafts == null) return false;
        Vec3 eye = player.getEyePosition();
        for (ServerSubLevel craft : crafts.getAllSubLevels()) {
            if (craft.isRemoved()) continue;
            var bounds = craft.getPlot().getBoundingBox();
            if (bounds == null) continue;
            Vector3d own = craft.logicalPose().transformPositionInverse(new Vector3d(eye.x, eye.y, eye.z));
            if (own.x < bounds.minX() || own.x > bounds.maxX() + 1 || own.y < bounds.minY() || own.y > bounds.maxY() + 1
                    || own.z < bounds.minZ() || own.z > bounds.maxZ() + 1) continue;
            if (walled(craft.getLevel(), BlockPos.containing(own.x, own.y, own.z))) return true;
        }
        return false;
    }
    public static boolean walled(Level level, BlockPos from) {
        for (Direction way : Direction.values()) {
            boolean hull = false;
            for (int k = 1; k <= CABIN_REACH; k++) {
                BlockState state = level.getBlockState(from.relative(way, k));
                if (state.isAir()) continue;
                hull = state.is(RocketryContent.PRESSURE_HULL.get());
                break;
            }
            if (!hull) return false;
        }
        return true;
    }

    private static void tick(ServerTickEvent.Post event) {
        if (!CosmosConfig.GIANTS_CRUSH.get()) return;
        for (var giant : GiantWorld.GIANTS) crushIn(event.getServer().getLevel(giant.surfaceDimension()));
        crushIn(event.getServer().getLevel(CelestialBodies.SPACE));
    }

    private static void crushIn(ServerLevel space) {
        if (space == null) return;
        var crafts = SubLevelContainer.getContainer(space);
        if (crafts == null) return;
        long time = space.getGameTime();
        List<ServerSubLevel> deep = null;
        for (ServerSubLevel craft : crafts.getAllSubLevels()) {
            if (craft.isRemoved() || CraftGravity.exempt(craft)) continue;
            Vector3d at = craft.logicalPose().position();
            if (Crush.depth(space.dimension(), new Vec3(at.x(), at.y(), at.z()), time) <= 0) continue;
            if (deep == null) deep = new ArrayList<>();
            deep.add(craft);
        }
        if (deep == null) return;
        for (ServerSubLevel craft : deep) crush(space, craft, time);
    }

    private static void crush(ServerLevel space, ServerSubLevel craft, long time) {
        var pose = craft.logicalPose();
        Vector3d middle = pose.position();
        double depth = Crush.depth(space.dimension(), new Vec3(middle.x(), middle.y(), middle.z()), time), most = Crush.most(space.dimension());
        var bounds = craft.getPlot().getBoundingBox();
        var level = craft.getLevel();
        RandomSource random = space.getRandom();
        var pos = new BlockPos.MutableBlockPos();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
            pos.set(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || depth <= Math.min(Crush.limit(state), most) || random.nextDouble() >= SHARE) continue;
            Vector3d at = pose.transformPosition(new Vector3d(x + 0.5, y + 0.5, z + 0.5));
            level.setBlock(pos.immutable(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            crushed++;
            var handle = RigidBodyHandle.of(craft);
            Vector3d v = handle != null && handle.isValid() ? handle.getLinearVelocity(new Vector3d()) : new Vector3d();
            var news = new ReentryNews.Burned(at.x, at.y, at.z, Block.getId(state), (float) v.x, (float) v.y, (float) v.z);
            for (ServerPlayer player : space.players())
                if (player.position().distanceToSqr(at.x, at.y, at.z) < 768 * 768 && player.connection.hasChannel(ReentryNews.Burned.TYPE))
                    PacketDistributor.sendToPlayer(player, news);
        }
    }

    private CraftCrush() {}
}
