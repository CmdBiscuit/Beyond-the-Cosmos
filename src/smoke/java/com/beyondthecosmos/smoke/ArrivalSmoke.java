package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.AheadChunks;
import com.beyondthecosmos.client.space.CosmosTravelView;
import com.beyondthecosmos.client.space.HeldWorlds;
import com.beyondthecosmos.client.space.SurfaceTerrainBridge;
import com.beyondthecosmos.space.ArrivalPreload;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceTravel;
import java.nio.file.Files;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** The world across a crossing loaded before you arrive. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class ArrivalSmoke {
    private static final String[] RUNS = {"off", "on", "up"};
    private static final double[][] SPOTS = {{9200, -6300}, {-800, 3700}, {-800, 3700}};
    private static final int AROUND = 6, VIEW = 8;
    private static final double VIEW_ANGLE = 25;
    private static final int FRAMES = 240;

    private static int step, ticks, run;
    private static volatile boolean recording, crossed;
    private static boolean worldShown;
    private static long crossedAt;
    private static int frame, firstWorldFrame;
    private static double firstLoaded, firstDrawn, firstPatch, firstCore;
    private static int drawnBy, patchBy;
    private static final StringBuilder CSV = new StringBuilder("run,frame,ms,travel view,chunks round the player,ground in view drawn,terrain patch,sections,player\n");
    private static final StringBuilder SUMMARY = new StringBuilder();

    static boolean tick(Minecraft game) throws Exception {
        ticks++;
        CosmosClientSmoke.done();
        String name = RUNS[run];
        boolean up = name.equals("up");
        var earth = CelestialBodies.EARTH;
        double x = SPOTS[run][0], z = SPOTS[run][1];
        switch (step) {
            case 0 -> {
                if (ticks == 1) game.options.renderDistance().set(ArrivalPreload.MAX_RADIUS);
                if (ticks == 20) {
                    boolean ahead = !name.equals("off");
                    CosmosClientSmoke.server(player -> {
                        CosmosConfig.LOAD_AHEAD.set(ahead);
                        if (player.isPassenger()) player.stopRiding();
                        long time = player.level().getGameTime();
                        if (up) {
                            var overworld = player.server.overworld();
                            if (player.level() != overworld) player.teleportTo(overworld, x + 0.5, earth.exitAltitude() - 30, z + 0.5, 0, 50);
                            else CosmosClientSmoke.look(player, new Vec3(x + 0.5, earth.exitAltitude() - 30, z + 0.5), new Vec3(x + 60, earth.exitAltitude() - 40, z + 40));
                            player.getAbilities().flying = true;
                            player.onUpdateAbilities();
                        } else {
                            if (!player.level().dimension().equals(CelestialBodies.SPACE)) SpaceTravel.launch(player, earth);
                            Vec3 hover = earth.spacePosition(new Vec3(x + 0.5, earth.surfaceAltitude(earth.entryClearance() + 7), z + 0.5), time);
                            SpaceTravel.data(player).putDouble("earthAnchorX", x);
                            CosmosClientSmoke.look(player, hover, earth.spacePosition(new Vec3(x + 220, 64, z + 120), time));
                        }
                    });
                }
                ResourceKey<Level> start = up ? Level.OVERWORLD : CelestialBodies.SPACE;
                if (ticks > 60 && CosmosClientSmoke.ready(start)) next();
                CosmosClientSmoke.require(ticks < 1200, "The arrival test never got into position for the " + name + " run");
            }
            case 1 -> {
                if (ticks % 10 == 0) CosmosClientSmoke.server(player -> {
                    if (up) CosmosClientSmoke.look(player, new Vec3(x + 0.5, earth.exitAltitude() - 30, z + 0.5), new Vec3(x + 60, earth.exitAltitude() - 40, z + 40));
                    int[] progress = ArrivalPreload.progress(player);
                    if (ticks % 40 == 0) System.out.println("COSMOS_SMOKE: arrival " + name + ": " + progress[0] + " of " + progress[1] + " chunks sent ahead");
                    boolean sent = name.equals("off") || progress[1] > 0 && progress[0] == progress[1];
                    if (ticks >= 200 && sent || ticks >= 800) {
                        CosmosClientSmoke.require(name.equals("off") || progress[0] > 0.9 * progress[1] && progress[1] > 0,
                                "The server must send the arrival area ahead (" + name + " run): " + progress[0] + " of " + progress[1]);
                        long time = player.level().getGameTime();
                        Vec3 across = up ? new Vec3(x + 0.5, earth.exitAltitude() + 1, z + 0.5)
                                : earth.spacePosition(new Vec3(x + 0.5, earth.exitAltitude() - 40, z + 0.5), time);
                        Vec3 aim = up ? across.add(60, 30, 40) : earth.spacePosition(new Vec3(x + 220, 64, z + 120), time);
                        crossed = false; worldShown = false; frame = 0; drawnBy = -1; patchBy = -1;
                        recording = true;
                        CosmosClientSmoke.look(player, across, aim);
                    }
                });
                if (recording) next();
            }
            case 2 -> {
                CosmosClientSmoke.require(ticks < 600, "The " + name + " run never crossed");
                if (recording) break;
                int there = heldSwap ? fedThere : AheadChunks.placed;
                String verdict = String.format(Locale.ROOT, "%s: %s; %d chunks already there; the new world first shown %d frames after the crossing, with %.0f%% of the chunks round the player, "
                                + "%.0f%% of the ground Minecraft draws from there built, and the terrain patch covering %.0f%% of the ground in reach; %s; %s",
                        name, heldSwap ? "swapped into the world held ready" : "Minecraft's change of world", there, firstWorldFrame, firstLoaded * 100, firstDrawn * 100, firstPatch * 100,
                        drawnBy < 0 ? "Minecraft's ground never all built in " + FRAMES + " frames" : "Minecraft's ground all built " + drawnBy + " frames after the crossing",
                        patchBy < 0 ? "the patch never reached 90% in " + FRAMES + " frames" : "the patch at 90% " + patchBy + " frames after the crossing");
                System.out.println("COSMOS_SMOKE: arrival " + verdict);
                SUMMARY.append(verdict).append('\n');
                var folder = game.gameDirectory.toPath().resolve("validation");
                Files.createDirectories(folder);
                Files.writeString(folder.resolve("arrival-frames.csv"), CSV);
                Files.writeString(folder.resolve("arrival-summary.txt"), SUMMARY);
                if (!name.equals("off")) {
                    CosmosClientSmoke.require(there > 0, "With loading ahead, the " + name + " crossing must find chunks already there");
                    boolean enough = firstLoaded > 0.95 || up && firstCore >= 0.999 && firstLoaded >= 0.4;
                    CosmosClientSmoke.require(enough, "With loading ahead, the ground round the player must be there at the new world's first frame ("
                            + name + " run): " + Math.round(firstLoaded * 100) + "%" + (up ? ", right round the player " + Math.round(firstCore * 100) + "%" : ""));
                    CosmosClientSmoke.require(patchBy >= 0 && patchBy <= firstWorldFrame + 30, "With loading ahead, the terrain patch must cover the ground in reach "
                            + "within half a second of the crossing (" + name + " run): " + (patchBy < 0 ? "never" : patchBy + " frames"));
                }
                if (++run < RUNS.length) { step = 0; ticks = 0; break; }
                CosmosConfig.LOAD_AHEAD.set(true);
                return true;
            }
        }
        return false;
    }
    private static void next() { step++; ticks = 0; }

    @SubscribeEvent public static void crossing(ClientPlayerNetworkEvent.Clone event) {
        if (!recording || crossed || event.getOldPlayer().level().dimension().equals(event.getNewPlayer().level().dimension())) return;
        crossed = true;
        heldSwap = false;
        crossedAt = System.nanoTime();
    }
    private static boolean heldSwap;
    private static int fedThere;
    @SubscribeEvent public static void swapped(HeldWorlds.Swapped event) {
        if (!recording || crossed) return;
        crossed = true;
        heldSwap = true;
        var player = Minecraft.getInstance().player;
        fedThere = 0;
        if (player != null) for (int dx = -AROUND; dx <= AROUND; dx++) for (int dz = -AROUND; dz <= AROUND; dz++)
            if (event.into().getChunkSource().hasChunk(player.chunkPosition().x + dx, player.chunkPosition().z + dz)) fedThere++;
        crossedAt = System.nanoTime();
    }

    @SubscribeEvent public static void frame(RenderFrameEvent.Post event) {
        if (!recording || !crossed) return;
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null) return;
        boolean view = CosmosTravelView.hasView();
        String name = RUNS[run];
        int around = Math.min(AROUND, name.equals("up") ? SpaceEnvironment.SPACE_VIEW_DISTANCE : game.options.getEffectiveRenderDistance());
        double loaded = share(game, around, false), drawn = share(game, Math.min(VIEW, game.options.getEffectiveRenderDistance()), true);
        double reach = game.options.getEffectiveRenderDistance() * 16.0;
        double patch = name.equals("up") ? 1 : Math.min(1, SurfaceTerrainBridge.columnsNear(CelestialBodies.EARTH, reach) / (Math.PI * reach * reach));
        CSV.append(String.format(Locale.ROOT, "%s,%d,%.1f,%s,%.3f,%.3f,%.3f,%s,%s%n", name, frame, (System.nanoTime() - crossedAt) / 1e6, view ? "yes" : "no", loaded, drawn, patch,
                game.levelRenderer.getSectionStatistics().replace(',', ';'), game.player.position().toString().replace(',', ' ')));
        if (!view && !worldShown) {
            worldShown = true; firstWorldFrame = frame; firstLoaded = loaded; firstDrawn = drawn; firstPatch = patch;
            firstCore = share(game, 1, false);
        }
        if (worldShown && drawnBy < 0 && drawn >= 0.99) drawnBy = frame;
        if (worldShown && patchBy < 0 && patch >= 0.9) patchBy = frame;
        if (worldShown && !name.equals("up") && (frame == firstWorldFrame || frame == firstWorldFrame + 20 || frame == firstWorldFrame + 120)) {
            String file = String.format(Locale.ROOT, "arrival-%s-%03d.png", name, frame - firstWorldFrame);
            Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {});
            CosmosClientSmoke.CAPTURES.incrementAndGet();
        }
        if (++frame >= FRAMES) recording = false;
    }

    private static double share(Minecraft game, int radius, boolean drawn) {
        var level = game.level;
        var camera = game.gameRenderer.getMainCamera();
        Vec3 eye = camera.getPosition(), look = new Vec3(camera.getLookVector());
        int cx = game.player.chunkPosition().x, cz = game.player.chunkPosition().z, have = 0, all = 0;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            int x = cx + dx, z = cz + dz, bx = x * 16 + 8, bz = z * 16 + 8;
            boolean present = level.getChunkSource().hasChunk(x, z);
            if (!drawn) { all++; if (present) have++; continue; }
            int top = present ? level.getChunk(x, z).getHeight(Heightmap.Types.WORLD_SURFACE, bx & 15, bz & 15) : level.getSeaLevel();
            Vec3 to = new Vec3(bx, top, bz).subtract(eye);
            if (to.normalize().dot(look) < Math.cos(Math.toRadians(VIEW_ANGLE))) continue;
            if (Math.abs(top - eye.y) > game.options.getEffectiveRenderDistance() * 16) continue;
            all++;
            if (present && (top <= level.getMinBuildHeight() || game.levelRenderer.isSectionCompiled(new BlockPos(bx, top - 1, bz)))) have++;
        }
        return all == 0 ? 1 : have / (double) all;
    }
    private ArrivalSmoke() {}
}
