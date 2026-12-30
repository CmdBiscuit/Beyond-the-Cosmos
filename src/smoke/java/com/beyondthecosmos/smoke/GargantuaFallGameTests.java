package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosCommand;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.GargantuaFall;
import com.beyondthecosmos.space.GargantuaHazards;
import com.beyondthecosmos.space.SpaceFrame;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Falling into Gargantua: past the horizon a ride of GargantuaFall.RIDE_SECONDS. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GargantuaFallGameTests {
    private static final String BATCH = "gargantua_fall";

    private static ServerPlayer standIn(ServerLevel space, String name, Vec3 truly, GameType mode, List<long[]> forced) {
        long time = space.getGameTime();
        Vec3 local = localFor(space, truly, time);
        int cx = SectionPos.blockToSectionCoord(local.x), cz = SectionPos.blockToSectionCoord(local.z);
        space.setChunkForced(cx, cz, true);
        forced.add(new long[] {cx, cz});
        ServerPlayer player = FakePlayerFactory.get(space, new GameProfile(UUID.randomUUID(), name));
        player.setGameMode(mode);
        player.absMoveTo(local.x, local.y, local.z, 0, 0);
        return player;
    }
    private static Vec3 localFor(ServerLevel space, Vec3 truly, long time) {
        SpaceFrame.Slot slot = SpaceFrame.forTrue(truly, time);
        Vec3 local = slot.toLocal(truly, time);
        if (!SpaceFrame.at(local).equals(slot)) {
            var deep = DeepSpace.slotFor(space.getServer(), truly, time);
            if (deep != null) local = deep.toLocal(truly, time);
        }
        return local;
    }
    private static void unforce(ServerLevel space, List<long[]> forced) {
        for (long[] chunk : forced) space.setChunkForced((int) chunk[0], (int) chunk[1], false);
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = GargantuaFall.RIDE_TICKS + 120)
    public static void the_fall_rides_in_then_spaghettifies_or_puts_out(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        long time = space.getGameTime();
        double r = Gargantua.HORIZON;
        Vec3 way = CosmosCommand.fallWay(time), side = way.cross(GargantuaHazards.DISK_UP).normalize();
        List<long[]> forced = new ArrayList<>();
        ServerPlayer survivor = standIn(space, "fall-survival", Gargantua.ORIGIN.add(way.scale(0.999 * r)), GameType.SURVIVAL, forced);
        ServerPlayer creator = standIn(space, "fall-creative", Gargantua.ORIGIN.add(way.scale(0.999 * r)).add(side.scale(60)), GameType.CREATIVE, forced);
        ServerPlayer watcher = standIn(space, "fall-spectator", Gargantua.ORIGIN.add(way.scale(0.999 * r)).add(side.scale(-60)), GameType.SPECTATOR, forced);
        int begun = GargantuaFall.begun, spaghettified = GargantuaFall.spaghettified, putOut = GargantuaFall.putOut;
        for (ServerPlayer player : List.of(survivor, creator, watcher)) GargantuaHazards.player(new PlayerTickEvent.Post(player));
        helper.assertTrue(GargantuaFall.riding(survivor) && GargantuaFall.riding(creator), "Past the horizon the ride begins in survival and in creative");
        helper.assertTrue(!GargantuaFall.riding(watcher), "A spectator passes through Gargantua untouched");
        helper.assertTrue(GargantuaFall.begun == begun + 2, "Two rides begun: " + (GargantuaFall.begun - begun));
        helper.assertTrue(survivor.isAlive(), "A player is not killed at the horizon, but at the end of the ride");
        helper.onEachTick(() -> { GargantuaFall.tick(survivor); GargantuaFall.tick(creator); });
        helper.runAfterDelay(40, () -> {
            Vec3 out = localFor(space, Gargantua.ORIGIN.add(way.scale(1.2 * r)), space.getGameTime());
            creator.absMoveTo(out.x, out.y, out.z, 0, 0);
        });
        helper.runAfterDelay(GargantuaFall.RIDE_TICKS - 10, () ->
                helper.assertTrue(GargantuaFall.riding(survivor) && GargantuaFall.riding(creator), "The ride lasts " + GargantuaFall.RIDE_SECONDS + " seconds"));
        helper.runAfterDelay(GargantuaFall.RIDE_TICKS + 10, () -> {
            long now = space.getGameTime();
            Vec3 at = SpaceFrame.toTrue(creator.position(), now), toHole = Gargantua.ORIGIN.subtract(at).normalize();
            double off = at.distanceTo(GargantuaFall.outPlace(now)), mouth = at.distanceTo(CelestialBodies.FAR_WORMHOLE.center(now));
            double facing = creator.getLookAngle().dot(toHole);
            var message = GargantuaFall.spaghettification(survivor).getLocalizedDeathMessage(survivor);
            String key = message.getContents() instanceof TranslatableContents words ? words.getKey() : message.getString();
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: gargantua_fall: after the ride: survival spaghettified %d, creative put out %d, %.0f blocks from where it was to be (%.0f from the far mouth's middle), flying %s, looking %.4f toward Gargantua; the death: %s (%s)",
                    GargantuaFall.spaghettified - spaghettified, GargantuaFall.putOut - putOut, off, mouth, creator.getAbilities().flying, facing, key, message.getString()));
            unforce(space, forced);
            helper.assertTrue(!GargantuaFall.riding(survivor) && GargantuaFall.spaghettified == spaghettified + 1, "At the end of the ride the player in survival is spaghettified");
            helper.assertTrue("death.attack.beyondthecosmos.spaghettified".equals(key), "Spaghettified by Gargantua: " + key);
            helper.assertTrue(!GargantuaFall.riding(creator) && GargantuaFall.putOut == putOut + 1, "At the end of the ride the player in creative is put out");
            helper.assertTrue(off < 50, "The one in creative is put out beside the far mouth: " + off + " blocks off");
            helper.assertTrue(creator.getAbilities().flying, "Put out, the one in creative hovers");
            helper.assertTrue(facing > 0.99, "Put out, the one in creative looks back at Gargantua: " + facing);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void a_fall_into_gargantua_comes_in_over_its_disk(GameTestHelper helper) {
        long time = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE).getGameTime();
        Vec3 way = CosmosCommand.fallWay(time);
        double over = Math.toDegrees(Math.asin(way.dot(GargantuaHazards.DISK_UP)));
        helper.assertTrue(Math.abs(way.length() - 1) < 1.0E-9 && Math.abs(over - CosmosCommand.FALL_OVER_DISK) < 0.01, "The way in is " + CosmosCommand.FALL_OVER_DISK + " degrees over the disk: " + over);
        for (double radii = 1; radii <= CosmosCommand.MOST_FALL_RADII; radii += 0.125)
            helper.assertTrue(GargantuaHazards.inDisk(Gargantua.ORIGIN.add(way.scale(radii * Gargantua.HORIZON))) == 0, "The way in meets the disk at " + radii + " radii");
        double atHorizon = CosmosCommand.fallSpeed(1), atStart = CosmosCommand.fallSpeed(CosmosCommand.FALL_RADII);
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: gargantua_fall: the way in %.3f degrees over the disk; falling %.1f blocks a second at the horizon, %.1f at %.4f radii, %.0f blocks over it",
                over, atHorizon, atStart, CosmosCommand.FALL_RADII, (CosmosCommand.FALL_RADII - 1) * Gargantua.HORIZON));
        helper.assertTrue(Math.abs(atHorizon - Gargantua.LIGHT) < 1.0E-6, "A fall from far away reaches the horizon as fast as light: " + atHorizon);
        helper.assertTrue(Math.abs((CosmosCommand.FALL_RADII - 1) * Gargantua.HORIZON - 100_000) < 1, "A fall begins 100,000 blocks over the horizon if not said: " + (CosmosCommand.FALL_RADII - 1) * Gargantua.HORIZON);
        helper.assertTrue(Math.abs(atStart - 9960) < 1, "100,000 blocks over the horizon it goes some 9,960 blocks a second: " + atStart);
        Vec3 out = GargantuaFall.outPlace(time), mouth = CelestialBodies.FAR_WORMHOLE.center(time);
        double fromMouth = out.distanceTo(mouth), towardHole = out.subtract(mouth).normalize().dot(Gargantua.ORIGIN.subtract(mouth).normalize());
        helper.assertTrue(fromMouth > Gargantua.MOUTH_RADIUS && towardHole > 0.999, "Put out by the far mouth, outside it on Gargantua's side: " + fromMouth + ", " + towardHole);
        helper.succeed();
    }
}
