package com.beyondthecosmos.ores;

import com.beyondthecosmos.space.CosmosConfig;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** Jupiter's and Saturn's ores. */
public final class FloatingCluster extends Structure {
    public enum Deck {
        TOP(96, 186, 0.32), MIDDLE(-530, -440, 0.30), DEEP(-1150, -1060, 0.24);
        public final int low, high;
        public final double share;
        Deck(int low, int high, double share) { this.low = low; this.high = high; this.share = share; }
        BlockState ore() {
            return switch (this) {
                case TOP -> OresContent.AMMONIA_ICE.get().defaultBlockState();
                case MIDDLE -> OresContent.SULPHUR_CRYSTALS.get().defaultBlockState();
                case DEEP -> OresContent.HELIUM3_FROST.get().defaultBlockState();
            };
        }
        BlockState host(double grain) {
            return switch (this) {
                case TOP -> grain < 0.3 ? Blocks.SNOW_BLOCK.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState();
                case MIDDLE -> Blocks.PACKED_ICE.defaultBlockState();
                case DEEP -> grain < 0.2 ? Blocks.PACKED_ICE.defaultBlockState() : Blocks.BLUE_ICE.defaultBlockState();
            };
        }
    }

    public static final MapCodec<FloatingCluster> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            settingsCodec(instance),
            Codec.STRING.xmap(name -> Deck.valueOf(name.toUpperCase(Locale.ROOT)), deck -> deck.name().toLowerCase(Locale.ROOT))
                    .fieldOf("deck").forGetter(cluster -> cluster.deck))
            .apply(instance, FloatingCluster::new));

    final Deck deck;
    FloatingCluster(StructureSettings settings, Deck deck) {
        super(settings);
        this.deck = deck;
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        RandomSource random = context.random();
        double share = CosmosConfig.get(CosmosConfig.GAS_GIANT_CLUSTERS);
        if (share < 1 && random.nextDouble() >= share) return Optional.empty();
        int y = deck.low + random.nextInt(deck.high - deck.low + 1);
        BlockPos middle = new BlockPos(chunk.getMiddleBlockX() + random.nextInt(5) - 2, y, chunk.getMiddleBlockZ() + random.nextInt(5) - 2);
        int across = 4 + random.nextInt(6), up = 2 + random.nextInt(3);
        long seed = random.nextLong();
        return Optional.of(new GenerationStub(middle, pieces -> pieces.addPiece(new Piece(deck, middle, across, up, seed))));
    }

    @Override public StructureType<?> type() { return OresContent.FLOATING_CLUSTER.get(); }

    public static final class Piece extends StructurePiece {
        private final Deck deck;
        private final BlockPos middle;
        private final int across, up;
        private final long seed;

        Piece(Deck deck, BlockPos middle, int across, int up, long seed) {
            super(OresContent.CLUSTER_PIECE.get(), 0, new BoundingBox(middle.getX() - across - 2, middle.getY() - up - 2, middle.getZ() - across - 2,
                    middle.getX() + across + 2, middle.getY() + up + 2, middle.getZ() + across + 2));
            this.deck = deck;
            this.middle = middle;
            this.across = across;
            this.up = up;
            this.seed = seed;
        }
        Piece(CompoundTag tag) {
            super(OresContent.CLUSTER_PIECE.get(), tag);
            deck = Deck.values()[Math.floorMod(tag.getInt("deck"), Deck.values().length)];
            middle = BlockPos.of(tag.getLong("middle"));
            across = tag.getInt("across");
            up = tag.getInt("up");
            seed = tag.getLong("seed");
        }
        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putInt("deck", deck.ordinal());
            tag.putLong("middle", middle.asLong());
            tag.putInt("across", across);
            tag.putInt("up", up);
            tag.putLong("seed", seed);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox chunkBox,
                                ChunkPos chunk, BlockPos pivot) {
            int salt = (int) (seed ^ (seed >>> 32));
            BlockState ore = deck.ore();
            var pos = new BlockPos.MutableBlockPos();
            for (int x = boundingBox.minX(); x <= boundingBox.maxX(); x++) for (int z = boundingBox.minZ(); z <= boundingBox.maxZ(); z++) {
                for (int y = boundingBox.minY(); y <= boundingBox.maxY(); y++) {
                    pos.set(x, y, z);
                    if (!chunkBox.isInside(pos)) continue;
                    double dx = (x - middle.getX()) / (double) across, dy = (y - middle.getY()) / (double) up, dz = (z - middle.getZ()) / (double) across;
                    double edge = 1 + 0.35 * (smooth(x / 3.0, y / 3.0, z / 3.0, salt) - 0.5) - (dy < 0 ? 0.15 * -dy : 0);
                    if (dx * dx + dy * dy + dz * dz > edge * edge) continue;
                    double vein = smooth(x / 2.2, y / 2.2, z / 2.2, salt + 7);
                    BlockState block = vein < deck.share ? ore : deck.host(Missions.hash(x, y, z, salt + 3));
                    level.setBlock(pos, block, Block.UPDATE_CLIENTS);
                }
            }
        }

        private static double smooth(double x, double y, double z, int salt) {
            int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y), z0 = (int) Math.floor(z);
            double fx = ease(x - x0), fy = ease(y - y0), fz = ease(z - z0);
            double sum = 0;
            for (int c = 0; c < 8; c++) {
                int ix = c & 1, iy = (c >> 1) & 1, iz = (c >> 2) & 1;
                double w = (ix == 1 ? fx : 1 - fx) * (iy == 1 ? fy : 1 - fy) * (iz == 1 ? fz : 1 - fz);
                sum += w * Missions.hash(x0 + ix, y0 + iy, z0 + iz, salt);
            }
            return sum;
        }
        private static double ease(double t) { return t * t * (3 - 2 * t); }
    }
}
