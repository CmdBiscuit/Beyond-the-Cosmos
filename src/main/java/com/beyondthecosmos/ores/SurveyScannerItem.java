package com.beyondthecosmos.ores;

import com.beyondthecosmos.space.CelestialBodies;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.Structure;

public final class SurveyScannerItem extends Item {
    public static final TagKey<Structure> LOST_MISSIONS = TagKey.create(Registries.STRUCTURE, CelestialBodies.id("lost_missions"));
    public static final TagKey<Block> WORLD_ORES = TagKey.create(Registries.BLOCK, CelestialBodies.id("world_ores"));
    public static final int ORE_REACH = 12, MISSION_RINGS = 16;

    public SurveyScannerItem(Properties properties) { super(properties); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (world instanceof ServerLevel level) {
            for (Component line : scan(level, player.blockPosition())) player.sendSystemMessage(line);
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.6f);
        }
        player.getCooldowns().addCooldown(this, 40);
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
    }

    public static List<Component> scan(ServerLevel level, BlockPos at) {
        var lines = new ArrayList<Component>();
        var found = level.findNearestMapStructure(LOST_MISSIONS, at, MISSION_RINGS, false);
        if (found == null) lines.add(Component.translatable("message.beyondthecosmos.scanner.no_mission").withStyle(ChatFormatting.GRAY));
        else {
            BlockPos where = found;
            String kind = missionAt(level, where);
            int dx = where.getX() - at.getX(), dz = where.getZ() - at.getZ();
            lines.add(Component.translatable("message.beyondthecosmos.scanner.mission",
                    Component.translatable("mission.beyondthecosmos." + kind), Math.round(Math.sqrt((double) dx * dx + (double) dz * dz)), compass(dx, dz))
                    .withStyle(ChatFormatting.AQUA));
        }
        Map<Block, int[]> ores = new LinkedHashMap<>();
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        var pos = new BlockPos.MutableBlockPos();
        for (int dy = -ORE_REACH; dy <= ORE_REACH; dy++) for (int dz = -ORE_REACH; dz <= ORE_REACH; dz++) for (int dx = -ORE_REACH; dx <= ORE_REACH; dx++) {
            pos.set(at.getX() + dx, at.getY() + dy, at.getZ() + dz);
            var state = level.getBlockState(pos);
            if (!state.is(WORLD_ORES)) continue;
            ores.computeIfAbsent(state.getBlock(), b -> new int[1])[0]++;
            double d = dx * dx + dy * dy + dz * dz;
            if (d < best) { best = d; nearest = pos.immutable(); }
        }
        if (ores.isEmpty()) lines.add(Component.translatable("message.beyondthecosmos.scanner.no_ore", ORE_REACH).withStyle(ChatFormatting.GRAY));
        else {
            for (var entry : ores.entrySet())
                lines.add(Component.translatable("message.beyondthecosmos.scanner.ore", entry.getKey().getName(), entry.getValue()[0]).withStyle(ChatFormatting.GOLD));
            int dx = nearest.getX() - at.getX(), dy = nearest.getY() - at.getY(), dz = nearest.getZ() - at.getZ();
            lines.add(Component.translatable("message.beyondthecosmos.scanner.nearest_ore", Math.round(Math.sqrt(best)), compass(dx, dz),
                    Component.translatable(dy > 1 ? "message.beyondthecosmos.scanner.above" : dy < -1 ? "message.beyondthecosmos.scanner.below"
                            : "message.beyondthecosmos.scanner.level", Math.abs(dy))).withStyle(ChatFormatting.YELLOW));
        }
        return lines;
    }

    private static String missionAt(ServerLevel level, BlockPos where) {
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var tagged = registry.getTag(LOST_MISSIONS);
        if (tagged.isEmpty()) return "unknown";
        var structures = level.structureManager();
        for (var holder : tagged.get()) {
            var start = structures.getStructureWithPieceAt(where, holder.value());
            if (start.isValid()) return holder.unwrapKey().map(key -> key.location().getPath()).orElse("unknown");
        }
        var biome = level.getBiome(where);
        for (var holder : tagged.get())
            if (holder.value().biomes().contains(biome)) return holder.unwrapKey().map(key -> key.location().getPath()).orElse("unknown");
        return "unknown";
    }

    static String compass(int dx, int dz) {
        if (dx == 0 && dz == 0) return "-";
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        String[] points = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return points[(int) Math.floorMod(Math.round(angle / 45), 8)];
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.beyondthecosmos.survey_scanner.info", ORE_REACH).withStyle(ChatFormatting.GRAY));
    }
}
