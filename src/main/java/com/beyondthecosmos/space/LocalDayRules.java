package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Player.BedSleepingProblem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSpawnPhantomsEvent;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;

/** Round Earth's rules of day and night by each place's own Sun. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class LocalDayRules {
    @SubscribeEvent
    public static void startSleeping(CanPlayerSleepEvent event) {
        ServerPlayer player = event.getEntity();
        Level level = player.level();
        if (!EarthLocalDay.applies(level) || !event.getState().hasProperty(HorizontalDirectionalBlock.FACING)) return;
        BedSleepingProblem vanilla = event.getVanillaProblem();
        if (event.getProblem() != vanilla) return;
        boolean day = EarthLocalDay.isDay(level, event.getPos());
        if (vanilla == BedSleepingProblem.NOT_POSSIBLE_NOW && !day) {
            event.setProblem(monstersNear(player, event.getPos()) ? BedSleepingProblem.NOT_SAFE : null);
        } else if (day && (vanilla == null || vanilla == BedSleepingProblem.NOT_SAFE)) {
            event.setProblem(BedSleepingProblem.NOT_POSSIBLE_NOW);
        }
    }
    private static boolean monstersNear(ServerPlayer player, BlockPos bed) {
        if (player.isCreative()) return false;
        Vec3 at = Vec3.atBottomCenterOf(bed);
        return !player.level().getEntitiesOfClass(Monster.class, new AABB(at.x - 8, at.y - 5, at.z - 8, at.x + 8, at.y + 5, at.z + 8),
                monster -> monster.isPreventingPlayerRest(player)).isEmpty();
    }

    @SubscribeEvent
    public static void keepSleeping(CanContinueSleepingEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) return;
        Level level = player.level();
        BedSleepingProblem problem = event.getProblem();
        if (!EarthLocalDay.applies(level) || problem != null && problem != BedSleepingProblem.NOT_POSSIBLE_NOW) return;
        if (event.mayContinueSleeping() != (problem == null)) return;
        event.setContinueSleeping(!EarthLocalDay.isDay(level, player.getSleepingPos().orElse(player.blockPosition())));
    }

    @SubscribeEvent
    public static void wake(SleepFinishedTimeEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !EarthLocalDay.applies(level)) return;
        List<Vec3> sleepers = level.players().stream().filter(Player::isSleeping)
                .map(player -> player.getSleepingPos().map(Vec3::atCenterOf).orElse(player.position())).toList();
        if (sleepers.isEmpty()) return;
        long now = level.getDayTime(), clock = event.getNewTime(), wake = EarthLocalDay.wakeTime(level, sleepers, now, clock);
        if (event.setTimeAddition(wake)) BeyondTheCosmos.LOGGER.info("Night skipped to the sleepers' own sunrise on round Earth: day time {} to {} (by the clock {})",
                now, wake, clock);
    }

    @SubscribeEvent
    public static void phantoms(PlayerSpawnPhantomsEvent event) {
        Player player = event.getEntity();
        Level level = player.level();
        if (!EarthLocalDay.applies(level) || event.getResult() != PlayerSpawnPhantomsEvent.Result.DEFAULT) return;
        if (EarthLocalDay.skyDarken(level, player.blockPosition()) < PHANTOM_DARKNESS) event.setResult(PlayerSpawnPhantomsEvent.Result.DENY);
    }
    public static final int PHANTOM_DARKNESS = 5;

    private LocalDayRules() {}
}
