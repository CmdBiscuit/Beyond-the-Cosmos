package com.beyondthecosmos.ores;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.loot.LootTable;

/** One lost mission as built. */
public final class MissionPiece extends StructurePiece {
    private static final Map<String, BlockState> PARSED = new ConcurrentHashMap<>();
    private final Missions.Kind kind;
    private final BlockPos corner;
    private final Rotation rotation;

    MissionPiece(Missions.Kind kind, BlockPos corner, Rotation rotation) {
        super(OresContent.MISSION_PIECE.get(), 0, box(kind, corner, rotation));
        this.kind = kind;
        this.corner = corner;
        this.rotation = rotation;
    }
    MissionPiece(CompoundTag tag) {
        super(OresContent.MISSION_PIECE.get(), tag);
        kind = Missions.Kind.of(tag.getString("mission"));
        corner = BlockPos.of(tag.getLong("corner"));
        rotation = Rotation.values()[Math.floorMod(tag.getInt("rotation"), 4)];
    }
    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("mission", kind.id);
        tag.putLong("corner", corner.asLong());
        tag.putInt("rotation", rotation.ordinal());
    }

    private static boolean across(Rotation rotation) { return rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90; }
    private static BoundingBox box(Missions.Kind kind, BlockPos corner, Rotation rotation) {
        var layout = kind.layout();
        int w = across(rotation) ? layout.depth : layout.width, d = across(rotation) ? layout.width : layout.depth;
        int below = kind.floating() ? 0 : 8;
        return new BoundingBox(corner.getX(), corner.getY() - below, corner.getZ(), corner.getX() + w - 1, corner.getY() + layout.height + 2, corner.getZ() + d - 1);
    }

    private BlockPos place(int x, int y, int z) {
        var layout = kind.layout();
        int w = layout.width, d = layout.depth;
        int tx, tz;
        switch (rotation) {
            case CLOCKWISE_90 -> { tx = d - 1 - z; tz = x; }
            case CLOCKWISE_180 -> { tx = w - 1 - x; tz = d - 1 - z; }
            case COUNTERCLOCKWISE_90 -> { tx = z; tz = w - 1 - x; }
            default -> { tx = x; tz = z; }
        }
        return corner.offset(tx, y, tz);
    }

    public static BlockState state(String text) {
        return PARSED.computeIfAbsent(text, t -> {
            try {
                return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), t, false).blockState();
            } catch (Exception e) {
                BeyondTheCosmos.LOGGER.error("A lost mission's block could not be read: {}", t, e);
                return Blocks.AIR.defaultBlockState();
            }
        });
    }

    public static ResourceKey<LootTable> loot(Missions.Kind kind) {
        return ResourceKey.create(Registries.LOOT_TABLE, CelestialBodies.id("chests/" + kind.id));
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox chunkBox,
                            ChunkPos chunk, BlockPos pivot) {
        var layout = kind.layout();
        if (kind == Missions.Kind.METEORITE_CRATER) crater(level, chunkBox);
        else if (!kind.floating()) groundUp(level, chunkBox);
        for (int y = 0; y < layout.height; y++) for (int z = 0; z < layout.depth; z++) for (int x = 0; x < layout.width; x++) {
            char c = layout.at(x, y, z);
            if (c == ' ') continue;
            BlockPos at = place(x, y, z);
            if (!chunkBox.isInside(at)) continue;
            if (c == '.') {
                level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                continue;
            }
            String text = layout.legend.get(c);
            if (text == null) continue;
            level.setBlock(at, state(text).rotate(rotation), Block.UPDATE_CLIENTS);
            if (c == 'C') RandomizableContainer.setBlockEntityLootTable(level, random, at, loot(kind));
        }
    }

    private void groundUp(WorldGenLevel level, BoundingBox chunkBox) {
        var layout = kind.layout();
        int floor = corner.getY() + kind.sink;
        BlockPos middle = place(layout.width / 2, 0, layout.depth / 2);
        int topMiddle = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, middle.getX(), middle.getZ()) - 1;
        BlockState fill = level.getBlockState(new BlockPos(middle.getX(), topMiddle, middle.getZ()));
        if (fill.isAir() || !fill.getFluidState().isEmpty()) fill = Blocks.STONE.defaultBlockState();
        for (int z = 0; z < layout.depth; z++) for (int x = 0; x < layout.width; x++) {
            BlockPos at = place(x, 0, z);
            if (!chunkBox.isInside(new BlockPos(at.getX(), chunkBox.minY() + 1, at.getZ()))) continue;
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, at.getX(), at.getZ()) - 1;
            for (int y = Math.max(top + 1, floor - 6); y < floor; y++) level.setBlock(new BlockPos(at.getX(), y, at.getZ()), fill, Block.UPDATE_CLIENTS);
        }
    }

    private void crater(WorldGenLevel level, BoundingBox chunkBox) {
        var layout = kind.layout();
        BlockPos middle = place(layout.width / 2, 0, layout.depth / 2);
        int floor = corner.getY() + kind.sink + Missions.CRATER_DEPTH;
        int rim = Missions.CRATER_RADIUS;
        BlockState scorched = Blocks.TUFF.defaultBlockState(), black = Blocks.BLACKSTONE.defaultBlockState();
        for (int dz = -rim - 1; dz <= rim + 1; dz++) for (int dx = -rim - 1; dx <= rim + 1; dx++) {
            int x = middle.getX() + dx, z = middle.getZ() + dz;
            if (!chunkBox.isInside(new BlockPos(x, chunkBox.minY() + 1, z))) continue;
            double r = Math.sqrt(dx * dx + dz * dz);
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
            BlockState ground = level.getBlockState(new BlockPos(x, top, z));
            if (ground.isAir() || !ground.getFluidState().isEmpty()) continue;
            if (r < rim) {
                int bottom = floor - 1 - (int) Math.round(Missions.CRATER_DEPTH * (1 - (r / rim) * (r / rim)));
                for (int y = top; y > bottom; y--) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                double h = Missions.hash(x, 0, z, 43);
                level.setBlock(new BlockPos(x, bottom, z), h < 0.25 ? scorched : h < 0.4 ? black : ground, Block.UPDATE_CLIENTS);
            } else if (r < rim + 1) {
                double h = Missions.hash(x, 1, z, 44);
                level.setBlock(new BlockPos(x, top + 1, z), h < 0.3 ? scorched : ground, Block.UPDATE_CLIENTS);
            }
        }
    }
}
