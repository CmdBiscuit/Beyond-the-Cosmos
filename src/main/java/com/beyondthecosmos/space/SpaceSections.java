package com.beyondthecosmos.space;

import com.mojang.logging.LogUtils;
import io.netty.buffer.Unpooled;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.slf4j.Logger;

/** One section of air in space's own biome. */
public final class SpaceSections {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<ServerLevel, Shared> SHARED = new WeakHashMap<>();
    private static final AtomicInteger REFUSED = new AtomicInteger();

    public static synchronized Shared shared(ServerLevel level) {
        return SHARED.computeIfAbsent(level, SpaceSections::make);
    }
    private static Shared make(ServerLevel level) {
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var chunks = level.getChunkSource();
        var biome = chunks.getGenerator().getBiomeSource().getNoiseBiome(0, 0, 0, chunks.randomState().sampler());
        return new Shared(new SharedStore<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES),
                new SharedStore<>(biomes.asHolderIdMap(), biome, PalettedContainer.Strategy.SECTION_BIOMES));
    }

    public static Shared allShared(LevelChunkSection[] sections) {
        if (sections.length == 0 || !(sections[0] instanceof Shared shared)) return null;
        for (int i = 1; i < sections.length; i++) if (sections[i] != shared) return null;
        return shared;
    }
    public static void ownAll(LevelChunkSection[] sections) {
        for (int i = 0; i < sections.length; i++) if (sections[i] instanceof Shared shared) sections[i] = shared.fresh();
    }
    public static int refused() {
        return REFUSED.get();
    }
    private static void refused(String what) {
        if (REFUSED.getAndIncrement() == 0)
            LOGGER.warn("Beyond the Cosmos: {} written straight into the empty section all of space's empty chunks share, not through its chunk, was left out (SpaceSections)",
                    what, new IllegalStateException("written here"));
    }

    public static final class Shared extends LevelChunkSection {
        private byte[] packet;
        private int packetCount = -1;

        private Shared(PalettedContainer<BlockState> states, PalettedContainer<Holder<Biome>> biomes) {
            super(states, biomes);
        }
        public LevelChunkSection fresh() {
            return new LevelChunkSection(getStates().recreate(), getBiomes().recreate());
        }
        public synchronized byte[] packet(int count) {
            if (count != packetCount) {
                var buffer = new FriendlyByteBuf(Unpooled.buffer());
                try {
                    for (int i = 0; i < count; i++) write(buffer);
                    var bytes = new byte[buffer.readableBytes()];
                    buffer.readBytes(bytes);
                    packet = bytes;
                    packetCount = count;
                } finally {
                    buffer.release();
                }
            }
            return packet;
        }

        @Override
        public BlockState setBlockState(int x, int y, int z, BlockState state, boolean useLocks) {
            if (!state.isAir()) refused("a block (" + state + ")");
            return Blocks.AIR.defaultBlockState();
        }
        @Override
        public void fillBiomesFromNoise(BiomeResolver resolver, Climate.Sampler sampler, int x, int y, int z) {
            refused("a biome");
        }
        @Override
        public void read(FriendlyByteBuf buffer) {
            refused("a section read from the network");
        }
        @Override
        public void readBiomes(FriendlyByteBuf buffer) {
            refused("biomes read from the network");
        }
    }

    private static final class SharedStore<T> extends PalettedContainer<T> {
        SharedStore(IdMap<T> registry, T value, PalettedContainer.Strategy strategy) {
            super(registry, value, strategy);
        }
        @Override
        public void acquire() {}
        @Override
        public void release() {}
        @Override
        public T getAndSet(int x, int y, int z, T value) {
            refused("a block or biome (" + value + ")");
            return get(x, y, z);
        }
        @Override
        public T getAndSetUnchecked(int x, int y, int z, T value) {
            refused("a block or biome (" + value + ")");
            return get(x, y, z);
        }
        @Override
        public void set(int x, int y, int z, T value) {
            refused("a block or biome (" + value + ")");
        }
        @Override
        public void read(FriendlyByteBuf buffer) {
            refused("a store read from the network");
        }
    }

    private SpaceSections() {}
}
