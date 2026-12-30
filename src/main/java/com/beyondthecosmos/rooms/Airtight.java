package com.beyondthecosmos.rooms;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

/** What holds air. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class Airtight {
    public static final TagKey<Block> HOLDS_NO_AIR = TagKey.create(Registries.BLOCK, CelestialBodies.id("holds_no_air"));
    private static final Map<BlockState, Byte> FACES = new ConcurrentHashMap<>();

    public static boolean closes(BlockState state, Direction face) {
        return !state.isAir() && (known(state) & 1 << face.get3DDataValue()) != 0;
    }
    public static boolean solid(BlockState state) { return !state.isAir() && known(state) == 63; }
    private static byte known(BlockState state) {
        Byte known = FACES.get(state);
        if (known == null) FACES.put(state, known = faces(state));
        return known;
    }
    private static byte faces(BlockState state) {
        if (state.is(HOLDS_NO_AIR)) return 0;
        byte closed = 0;
        try {
            VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (!shape.isEmpty()) for (Direction face : Direction.values()) if (Block.isFaceFull(shape, face)) closed |= (byte) (1 << face.get3DDataValue());
        } catch (RuntimeException e) {
            BeyondTheCosmos.LOGGER.debug("No shape for {} away from a world", state, e);
        }
        return closed;
    }

    @SubscribeEvent static void tags(TagsUpdatedEvent event) { FACES.clear(); }

    private Airtight() {}
}
