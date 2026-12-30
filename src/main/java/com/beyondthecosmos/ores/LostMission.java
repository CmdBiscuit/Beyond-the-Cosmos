package com.beyondthecosmos.ores;

import com.beyondthecosmos.space.CosmosConfig;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/** A lost mission: one kind for each world. */
public final class LostMission extends Structure {
    public static final MapCodec<LostMission> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            settingsCodec(instance),
            Codec.STRING.xmap(Missions.Kind::of, kind -> kind.id).fieldOf("mission").forGetter(mission -> mission.kind))
            .apply(instance, LostMission::new));
    public static volatile boolean anywhere;

    final Missions.Kind kind;

    LostMission(StructureSettings settings, Missions.Kind kind) {
        super(settings);
        this.kind = kind;
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        double share = CosmosConfig.get(CosmosConfig.LOST_MISSIONS);
        if (share < 1 && !anywhere && context.random().nextDouble() >= share) return Optional.empty();
        var layout = kind.layout();
        Rotation rotation = Rotation.getRandom(context.random());
        boolean across = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        int w = across ? layout.depth : layout.width, d = across ? layout.width : layout.depth;
        int x0 = chunk.getMiddleBlockX() - w / 2, z0 = chunk.getMiddleBlockZ() - d / 2;
        int y;
        if (kind.floating()) y = kind.floatY;
        else {
            int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
            for (int[] corner : new int[][] {{0, 0}, {w - 1, 0}, {0, d - 1}, {w - 1, d - 1}, {w / 2, d / 2}}) {
                int free = context.chunkGenerator().getFirstFreeHeight(x0 + corner[0], z0 + corner[1], Heightmap.Types.WORLD_SURFACE_WG,
                        context.heightAccessor(), context.randomState());
                lowest = Math.min(lowest, free);
                highest = Math.max(highest, free);
            }
            if (!anywhere && highest - lowest > kind.slope || lowest <= context.heightAccessor().getMinBuildHeight() + 2) return Optional.empty();
            y = lowest - kind.sink;
            if (kind == Missions.Kind.METEORITE_CRATER) y -= Missions.CRATER_DEPTH;
        }
        BlockPos corner = new BlockPos(x0, y, z0);
        return Optional.of(new GenerationStub(new BlockPos(chunk.getMiddleBlockX(), y + kind.sink, chunk.getMiddleBlockZ()),
                pieces -> pieces.addPiece(new MissionPiece(kind, corner, rotation))));
    }

    @Override public StructureType<?> type() { return OresContent.LOST_MISSION.get(); }
}
