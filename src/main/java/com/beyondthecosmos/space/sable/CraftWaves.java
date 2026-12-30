package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.world.PantagruelWaves;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

/** Create Aeronautics crafts on Pantagruel caught by one of its waves. */
public final class CraftWaves {
    private static final double TORN = 0.04;
    private static final Map<UUID, Integer> HIT = new HashMap<>();
    public static int hits, torn;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(CraftWaves::tick);
        PantagruelWaves.aboard = player -> CraftShift.aboard(player) != null || CraftShift.seated(player);
    }

    private static void tick(ServerTickEvent.Post event) {
        ServerLevel level = event.getServer().getLevel(CelestialBodies.PANTAGRUEL_DIMENSION);
        if (level == null) return;
        var crafts = SubLevelContainer.getContainer(level);
        if (crafts == null) return;
        long time = level.getGameTime();
        List<ServerSubLevel> caught = null;
        List<PantagruelWaves.Wave> waves = null;
        for (ServerSubLevel craft : crafts.getAllSubLevels()) {
            if (craft.isRemoved() || CraftGravity.exempt(craft)) continue;
            Vector3d at = craft.logicalPose().position();
            var wave = PantagruelWaves.holding(new Vec3(at.x(), at.y(), at.z()), time);
            if (wave == null) continue;
            if (caught == null) { caught = new ArrayList<>(); waves = new ArrayList<>(); }
            caught.add(craft);
            waves.add(wave);
        }
        if (caught == null) return;
        for (int i = 0; i < caught.size(); i++) throwCraft(level, caught.get(i), waves.get(i));
    }

    private static void throwCraft(ServerLevel level, ServerSubLevel craft, PantagruelWaves.Wave wave) {
        var handle = RigidBodyHandle.of(craft);
        if (handle == null || !handle.isValid()) return;
        Vec3 wanted = PantagruelWaves.thrown(wave).scale(20);
        Vector3d now = handle.getLinearVelocity(new Vector3d());
        Integer before = HIT.put(craft.getUniqueId(), wave.index());
        boolean hit = before == null || before != wave.index();
        Vector3d spin = hit ? new Vector3d(-wave.way().z, 0, wave.way().x).mul(1.8) : new Vector3d();
        handle.addLinearAndAngularVelocity(new Vector3d(wanted.x - now.x, wanted.y - now.y, wanted.z - now.z), spin);
        if (!hit) return;
        hits++;
        if (!CosmosConfig.get(CosmosConfig.PANTAGRUEL_WAVES_HURT)) return;
        var bounds = craft.getPlot().getBoundingBox();
        if (bounds == null) return;
        var blocks = craft.getLevel();
        RandomSource random = level.getRandom();
        var pos = new BlockPos.MutableBlockPos();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
            pos.set(x, y, z);
            BlockState state = blocks.getBlockState(pos);
            if (state.isAir() || random.nextDouble() >= TORN) continue;
            blocks.setBlock(pos.immutable(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            torn++;
        }
        if (HIT.size() > 1024) HIT.clear();
    }

    private CraftWaves() {}
}
