package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.EarthLocalDay;
import com.beyondthecosmos.space.PlanetShape;
import com.mojang.authlib.GameProfile;
import com.mojang.datafixers.util.Either;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player.BedSleepingProblem;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Round Earth's rules of day and night by each place's own Sun. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LocalDayGameTests {
    private static final int CHUNK_X = 110_200 >> 4, CHUNK_Z = -8_400 >> 4;
    private static final BlockPos BED = new BlockPos(110_194, 300, -8_398);
    private static final BlockPos ZOMBIE = new BlockPos(110_205, 312, -8_388), SPAWN = new BlockPos(110_202, 312, -8_388);
    private static final BlockPos DETECTOR = new BlockPos(110_199, 312, -8_388), VILLAGER = new BlockPos(110_196, 312, -8_392);
    private static final GameProfile SLEEPER = new GameProfile(UUID.nameUUIDFromBytes("beyondthecosmos local day".getBytes()), "[Cosmos sleeper]");
    private static final List<Entity> MADE = new ArrayList<>();
    private static PlanetShape shapeBefore = PlanetShape.CUBE;
    private static boolean pendingBefore, daylightBefore = true;
    private static long clockBefore;

    @BeforeBatch(batch = "local_day")
    public static void roundEarth(ServerLevel level) {
        shapeBefore = PlanetShape.current();
        pendingBefore = PlanetShape.pending();
        clockBefore = level.getDayTime();
        var daylight = level.getGameRules().getRule(GameRules.RULE_DAYLIGHT);
        daylightBefore = daylight.get();
        daylight.set(false, level.getServer());
        level.setWeatherParameters(12_000, 0, false, false);
        PlanetShape.setServer(PlanetShape.ROUND, false);
    }

    @AfterBatch(batch = "local_day")
    public static void backAsItWas(ServerLevel level) {
        MADE.forEach(Entity::discard);
        MADE.clear();
        level.setChunkForced(CHUNK_X, CHUNK_Z, false);
        PlanetShape.setServer(shapeBefore, pendingBefore);
        level.setDayTime(clockBefore);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(daylightBefore, level.getServer());
    }

    @GameTest(template = "empty", batch = "local_day", timeoutTicks = 4000)
    public static void round_earths_day_and_night_go_by_each_places_own_sun(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Zombie[] zombie = new Zombie[1];
        Villager[] villager = new Villager[1];
        long[] morning = new long[3];
        Runnable look = () -> {
            long at = scheduleLook(villager[0]);
            if (morning[2] == 0 && at > morning[0]) morning[2] = at;
        };
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(PlanetShape.round(), "The batch must run in a round world");
                    mixinsIn(helper);
                    sameSunAsTheSky(helper, level);
                    level.setChunkForced(CHUNK_X, CHUNK_Z, true);
                    build(level);
                    level.setDayTime(6_000);
                    zombie[0] = zombie(level);
                    villager[0] = villager(level);
                    for (var type : List.of(EntityType.FOX, EntityType.CAT, EntityType.BEE)) helper.assertTrue(type.create(level) != null, "A " + type + " must be made");
                })
                .thenWaitUntil(() -> helper.assertTrue(level.isPositionEntityTicking(ZOMBIE) && level.shouldTickBlocksAt(DETECTOR),
                        "The far spot must be loaded and ticking"))
                .thenIdle(3)
                .thenExecute(() -> {
                    double height = EarthLocalDay.sunHeight(BED.getX() + 0.5, BED.getY(), BED.getZ() + 0.5, level.getGameTime());
                    say(level, "by the clock's noon", height);
                    helper.assertTrue(level.isDay(), "By the clock it must be day");
                    helper.assertTrue(height < -0.2, "The far spot's own Sun must be well down at the clock's noon: " + height);
                    var bed = tryBed(level);
                    helper.assertTrue(bed.right().isPresent(), "A bed must work at its own night while the clock reads day: " + bed.left().orElse(null));
                    int light = level.getMaxLocalRawBrightness(SPAWN), spawns = spawnable(level, SPAWN);
                    helper.assertTrue(light <= 5, "The open sky must be dark at its own night: light " + light + " (by the clock " + level.getMaxLocalRawBrightness(SPAWN, level.getSkyDarken()) + ")");
                    helper.assertTrue(spawns > 0, "Monsters must be able to spawn under its own night sky: " + spawns + " of 400");
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: local day: the far bed slept in; light under the open sky %d, a zombie could spawn %d times of 400", light, spawns));
                    speed(level);
                })
                .thenIdle(200)
                .thenExecute(() -> {
                    helper.assertTrue(zombie[0].isAlive() && zombie[0].getRemainingFireTicks() <= 0, "A zombie must not burn at its own night");
                    int power = level.getBlockState(DETECTOR).getValue(DaylightDetectorBlock.POWER);
                    helper.assertTrue(power == 0, "A daylight detector must give nothing at its own night: " + power);
                    helper.assertTrue(villager[0].getBrain().isActive(Activity.REST), "A villager must go to bed at its own night: " + villager[0].getBrain().getActiveNonCoreActivity());
                    level.setDayTime(18_000);
                    morning[0] = level.getGameTime();
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    double height = EarthLocalDay.sunHeight(BED.getX() + 0.5, BED.getY(), BED.getZ() + 0.5, level.getGameTime());
                    say(level, "by the clock's midnight", height);
                    helper.assertTrue(!level.isDay(), "By the clock it must be night");
                    helper.assertTrue(height > 0.3, "The far spot's own Sun must be well up at the clock's midnight: " + height);
                    var bed = tryBed(level);
                    helper.assertTrue(bed.left().orElse(null) == BedSleepingProblem.NOT_POSSIBLE_NOW, "A bed must not work in its own daylight while the clock reads night: "
                            + (bed.right().isPresent() ? "slept in" : bed.left().get()));
                    int light = level.getMaxLocalRawBrightness(SPAWN), spawns = spawnable(level, SPAWN);
                    helper.assertTrue(light == 15, "The open sky must be bright in its own daylight: light " + light);
                    helper.assertTrue(spawns == 0, "No monster may spawn in the open in its own daylight: " + spawns + " of 400");
                })
                .thenWaitUntil(() -> {
                    look.run();
                    helper.assertTrue(zombie[0].getRemainingFireTicks() > 0, "A zombie must burn in its own daylight while the clock reads night");
                })
                .thenWaitUntil(() -> {
                    look.run();
                    helper.assertTrue(level.getBlockState(DETECTOR).getValue(DaylightDetectorBlock.POWER) > 0, "A daylight detector must light up in its own daylight");
                })
                .thenExecute(() -> morning[1] = level.getGameTime())
                .thenWaitUntil(() -> {
                    look.run();
                    helper.assertTrue(morning[2] != 0, "The villager must look at its schedule again after the clock's change");
                })
                .thenExecute(() -> {
                    helper.assertTrue(!villager[0].getBrain().isActive(Activity.REST), "A villager must be up in its own morning while the clock reads night");
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: local day: by the clock's midnight the far zombie burned and the detector gave %d (both by %d ticks"
                                    + " after the clock's change), and the villager was %s from its first look at its schedule since (%d ticks after)",
                            level.getBlockState(DETECTOR).getValue(DaylightDetectorBlock.POWER), morning[1] - morning[0],
                            villager[0].getBrain().getActiveNonCoreActivity().orElse(null), morning[2] - morning[0]));
                    wakingUp(helper, level);
                    PlanetShape.setServer(PlanetShape.CUBE, false);
                    zombie[0].discard();
                    level.setDayTime(6_000);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(!PlanetShape.round() && level.isDay(), "Cube Earth at the clock's noon");
                    var bed = tryBed(level);
                    helper.assertTrue(bed.left().orElse(null) == BedSleepingProblem.NOT_POSSIBLE_NOW, "On cube Earth a bed must keep the clock's day: "
                            + (bed.right().isPresent() ? "slept in" : bed.left().get()));
                    int light = level.getMaxLocalRawBrightness(SPAWN), clock = level.getMaxLocalRawBrightness(SPAWN, level.getSkyDarken());
                    helper.assertTrue(light == clock && light == 15, "On cube Earth the sky's light must be the clock's: " + light + " against " + clock);
                    helper.assertTrue(spawnable(level, SPAWN) == 0, "On cube Earth no monster may spawn in the open at the clock's noon");
                    zombie[0] = zombie(level);
                })
                .thenWaitUntil(() -> helper.assertTrue(zombie[0].getRemainingFireTicks() > 0, "On cube Earth a zombie must burn at the clock's noon"))
                .thenExecute(() -> System.out.println("COSMOS_TEST: local day: on cube Earth the far spot kept the clock's noon (bed refused, zombie burned)"))
                .thenSucceed();
    }

    private static void wakingUp(GameTestHelper helper, ServerLevel level) {
        PlanetShape.setServer(PlanetShape.ROUND, false);
        double time = level.getGameTime(), morning = Math.cos(2 * Math.PI * level.dimensionType().timeOfDay(0));
        Vec3 east = Vec3.atCenterOf(BED), west = new Vec3(BED.getX() - 15_000 + 0.5, BED.getY(), BED.getZ() + 0.5);
        long clockNoon = 6_000, minecraft = 24_000;
        helper.assertTrue(EarthLocalDay.heightAt(east, time, clockNoon) < -0.2 && EarthLocalDay.heightAt(west, time, clockNoon) < -0.1,
                "Both sleepers must be in their night at the clock's noon");
        long alone = EarthLocalDay.wakeTime(level, List.of(east), clockNoon, minecraft);
        long both = EarthLocalDay.wakeTime(level, List.of(east, west), clockNoon, minecraft);
        double eastHeight = EarthLocalDay.heightAt(east, time, alone), climbing = EarthLocalDay.heightAt(east, time, alone + 20);
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: local day: a night skipped at the clock's noon ends at day time %d far east (its Sun %.1f degrees up),"
                        + " %d with a sleeper 15,000 blocks west too (Minecraft's %d)", alone, Math.toDegrees(Math.asin(eastHeight)), both, minecraft));
        helper.assertTrue(alone > clockNoon && alone < minecraft, "The far sleeper must wake before the clock's own morning: " + alone);
        helper.assertTrue(Math.abs(eastHeight - morning) < 0.01 && climbing > eastHeight, "The far sleeper must wake at their own sunrise: " + eastHeight + " against " + morning);
        double westAtBoth = EarthLocalDay.heightAt(west, time, both), eastAtBoth = EarthLocalDay.heightAt(east, time, both);
        helper.assertTrue(both > alone && Math.abs(westAtBoth - morning) < 0.01 && eastAtBoth > morning + 0.1,
                "Two sleepers must wake at the westmost's sunrise, both in daylight: west " + westAtBoth + ", east " + eastAtBoth);
        PlanetShape.setServer(PlanetShape.CUBE, false);
    }

    private static void mixinsIn(GameTestHelper helper) {
        String[][] wanted = {
                {"net.minecraft.server.level.ServerLevel", "getMaxLocalRawBrightness"},
                {"net.minecraft.world.entity.Mob", "cosmos$ownDaylight"},
                {"net.minecraft.world.level.levelgen.PhantomSpawner", "cosmos$darkestOverPlayers"},
                {"net.minecraft.world.level.block.DaylightDetectorBlock", "cosmos$ownDarkness"},
                {"net.minecraft.world.level.block.DaylightDetectorBlock", "cosmos$ownSun"},
                {"net.minecraft.world.entity.monster.EnderMan", "cosmos$ownDay"},
                {"net.minecraft.world.entity.animal.Fox", "cosmos$ownDay"},
                {"net.minecraft.world.entity.animal.Fox$SeekShelterGoal", "cosmos$ownDay"},
                {"net.minecraft.world.entity.animal.Fox$SleepGoal", "cosmos$ownDay"},
                {"net.minecraft.world.entity.animal.Bee", "cosmos$ownNight"},
                {"net.minecraft.world.level.block.entity.BeehiveBlockEntity", "cosmos$ownNight"},
                {"net.minecraft.world.entity.animal.Cat$CatRelaxOnOwnerGoal", "cosmos$ownMorning"},
                {"net.minecraft.world.entity.ai.Brain", "cosmos$thinking"},
                {"net.minecraft.world.entity.ai.Brain", "cosmos$ownTimeOfDay"}};
        for (String[] pair : wanted) {
            boolean found;
            try {
                found = Arrays.stream(Class.forName(pair[0]).getDeclaredMethods()).anyMatch(method -> method.getName().contains(pair[1]));
            } catch (ClassNotFoundException missing) {
                found = false;
            }
            helper.assertTrue(found, "The local day's mixin must have gone into " + pair[0] + " (" + pair[1] + "): see the log for Mixin's refusal");
        }
    }

    private static void sameSunAsTheSky(GameTestHelper helper, ServerLevel level) {
        var earth = CelestialBodies.EARTH;
        double now = level.getGameTime();
        for (double[] place : new double[][] {{110_200.5, 300, -8_400.5}, {0.5, 64, 0.5}, {-126_383, 90, 2_000}, {50_000, 1_400, 60_000}})
            for (double time : new double[] {now, now + 7_000.5}) {
                Vec3 at = new Vec3(place[0], place[1], place[2]);
                double shared = EarthLocalDay.sunHeight(at.x, at.y, at.z, time);
                double direct = earth.frameAt(at.x, at.z, time).up().dot(CelestialBodies.sunPosition(time).subtract(earth.spacePosition(at, time)).normalize());
                helper.assertTrue(Math.abs(shared - direct) < 1.0E-9, "The rules' Sun must be the sky's: " + shared + " against " + direct + " at " + at);
            }
    }

    private static void build(ServerLevel level) {
        var head = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
        level.setBlockAndUpdate(BED.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(BED.south().below(), Blocks.STONE.defaultBlockState());
        level.setBlock(BED, head.setValue(BedBlock.PART, BedPart.HEAD), 3);
        level.setBlock(BED.south(), head.setValue(BedBlock.PART, BedPart.FOOT), 3);
        level.setBlockAndUpdate(ZOMBIE.below(), Blocks.GLASS.defaultBlockState());
        level.setBlockAndUpdate(SPAWN.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(DETECTOR, Blocks.DAYLIGHT_DETECTOR.defaultBlockState());
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = -1; dy <= 2; dy++) {
            boolean inside = dx == 0 && dz == 0 && (dy == 0 || dy == 1);
            if (!inside) level.setBlockAndUpdate(VILLAGER.offset(dx, dy, dz), Blocks.GLASS.defaultBlockState());
        }
    }
    private static Zombie zombie(ServerLevel level) {
        Zombie zombie = EntityType.ZOMBIE.create(level);
        zombie.moveTo(ZOMBIE.getX() + 0.5, ZOMBIE.getY(), ZOMBIE.getZ() + 0.5, 0, 0);
        zombie.setNoAi(true);
        zombie.setPersistenceRequired();
        level.addFreshEntity(zombie);
        MADE.add(zombie);
        return zombie;
    }
    private static Villager villager(ServerLevel level) {
        Villager villager = EntityType.VILLAGER.create(level);
        villager.moveTo(VILLAGER.getX() + 0.5, VILLAGER.getY(), VILLAGER.getZ() + 0.5, 0, 0);
        villager.setPersistenceRequired();
        level.addFreshEntity(villager);
        MADE.add(villager);
        return villager;
    }
    private static long scheduleLook(Villager villager) {
        try {
            Field look = Brain.class.getDeclaredField("lastScheduleUpdate");
            look.setAccessible(true);
            return look.getLong(villager.getBrain());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("A villager's last look at its schedule (Brain.lastScheduleUpdate) can't be read", e);
        }
    }
    private static Either<BedSleepingProblem, Unit> tryBed(ServerLevel level) {
        var sleeper = FakePlayerFactory.get(level, SLEEPER);
        sleeper.moveTo(BED.getX() + 0.5, BED.getY(), BED.getZ() + 2.5, 0, 0);
        var result = sleeper.startSleepInBed(BED);
        if (sleeper.isSleeping()) sleeper.stopSleepInBed(true, true);
        return result;
    }
    private static int spawnable(ServerLevel level, BlockPos at) {
        var random = RandomSource.create(20_261_107L);
        int yes = 0;
        for (int i = 0; i < 400; i++) if (Monster.checkMonsterSpawnRules(EntityType.ZOMBIE, level, MobSpawnType.NATURAL, at, random)) yes++;
        return yes;
    }
    private static void say(ServerLevel level, String when, double height) {
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: local day %s (day time %d): the far spot's own Sun %.1f degrees up, its sky's darkness %d (the clock's %d)",
                when, level.getDayTime(), Math.toDegrees(Math.asin(height)), EarthLocalDay.skyDarken(level, SPAWN), level.getSkyDarken()));
    }
    private static void speed(ServerLevel level) {
        long own = 0, clock = 0, afresh = 0;
        int sum = 0;
        double heights = 0, time = level.getGameTime();
        for (int round = 0; round < 3; round++) {
            long start = System.nanoTime();
            for (int i = 0; i < 100_000; i++) sum += level.getMaxLocalRawBrightness(SPAWN.offset(-(i & 15) + 5, 0, -((i >> 4) & 15) + 3));
            own = System.nanoTime() - start;
            start = System.nanoTime();
            for (int i = 0; i < 100_000; i++) sum += level.getMaxLocalRawBrightness(SPAWN.offset(-(i & 15) + 5, 0, -((i >> 4) & 15) + 3), level.getSkyDarken());
            clock = System.nanoTime() - start;
            start = System.nanoTime();
            for (int i = 0; i < 100_000; i++) heights += EarthLocalDay.sunHeight(SPAWN.getX() - i * 37, SPAWN.getY(), SPAWN.getZ() + i * 11, time);
            afresh = System.nanoTime() - start;
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: local day: the sky's light over a place takes %.0f ns by its own Sun, %.0f by the clock;"
                + " the Sun's height worked out afresh %.0f ns (%d %.1f)", own / 100_000.0, clock / 100_000.0, afresh / 100_000.0, sum, heights));
    }

    private LocalDayGameTests() {}
}
