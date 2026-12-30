package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.VoxelPlanets;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.SpaceTravel;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class VoxelPlanetsSmoke {
    private record View(String name, double radii, double fromSun, double lon, double lat, double up, boolean photo) {}
    private static final List<View> VIEWS = List.of(
            new View("wide", 2.2, 62, -95, 4, 0, false),
            new View("wide-photo", 2.2, 62, -95, 4, 0, true),
            new View("close", 1.4, 58, -112, 10, 0, false),
            new View("valles", 1.45, 52, -70, -10, 0, false),
            new View("low", 1.06, 55, -125, 12, 64, false),
            new View("north", 2.4, 45, 10, 55, 0, false),
            new View("far", 6, 60, -95, 4, 0, false));
    private static final List<CelestialBody> OTHERS = List.of(CelestialBodies.MOON, CelestialBodies.MERCURY, CelestialBodies.RHEA,
            CelestialBodies.DIONE, CelestialBodies.IAPETUS, CelestialBodies.EARTH, CelestialBodies.CERES, CelestialBodies.VESTA,
            CelestialBodies.PALLAS, CelestialBodies.HYGIEA, CelestialBodies.IO, CelestialBodies.EUROPA, CelestialBodies.GANYMEDE,
            CelestialBodies.CALLISTO);

    private static int at = -1, ticks;
    private static String pending;
    private static volatile boolean eclipsed;
    private static BufferedImage lastBlocks;

    static boolean tick(Minecraft game) throws Exception {
        ticks++;
        CosmosClientSmoke.done();
        if (at < 0) {
            boolean all = VoxelPlanets.worlds().stream().allMatch(VoxelPlanets::ready);
            if (ticks % 100 == 0) say(RoundPlanets.mapsLoaded() + " of " + RoundPlanets.mapCount() + " maps in; blocks " + (all ? "all in" : "not yet"));
            if (ticks > 20 && RoundPlanets.mapsLoaded() == RoundPlanets.mapCount() && all) {
                CosmosClientSmoke.require(VoxelPlanets.shaderLoaded(), "The worlds built of blocks need their shader (voxel_planet): it did not load");
                for (CelestialBody smooth : List.of(CelestialBodies.VENUS, CelestialBodies.TITAN, CelestialBodies.JUPITER, CelestialBodies.SATURN))
                    CosmosClientSmoke.require(!VoxelPlanets.worlds().contains(smooth) && !VoxelPlanets.ready(smooth),
                            smooth.id() + " must stay smooth, not built of blocks");
                for (CelestialBody body : VoxelPlanets.worlds()) {
                    int[] levels = VoxelPlanets.levels(body);
                    say(body.id() + "'s blocks: levels " + levels[0] + " to " + levels[1]);
                    CosmosClientSmoke.require(levels[1] - levels[0] >= 3, body.id() + "'s blocks must have its ground's relief: levels "
                            + levels[0] + " to " + levels[1]);
                }
                int[] mars = VoxelPlanets.levels(CelestialBodies.MARS);
                CosmosClientSmoke.require(mars[0] < 50 && mars[1] > 100, "Mars's blocks must have its deep basins and its high volcanoes: levels "
                        + mars[0] + " to " + mars[1]);
                say("every world's blocks in after " + ticks + " ticks");
                at = 0;
                ticks = 0;
            }
            CosmosClientSmoke.require(ticks < 3600, "The worlds' blocks were never all laid out (maps " + RoundPlanets.mapsLoaded() + ")");
            return false;
        }
        if (at < VIEWS.size()) return view(game, VIEWS.get(at));
        if (at == VIEWS.size()) return underfoot(game);
        if (at < VIEWS.size() + 1 + OTHERS.size()) return other(game, OTHERS.get(at - VIEWS.size() - 1));
        return home(game);
    }

    private static boolean inSpace() {
        if (ticks == 1 && !CosmosClientSmoke.ready(CelestialBodies.SPACE)) CosmosClientSmoke.server(player -> {
            if (player.level().dimension().equals(CelestialBodies.SPACE)) return;
            player.teleportTo(player.server.overworld(), player.getX(), CelestialBodies.EARTH.exitAltitude() + 1, player.getZ(), 0, 0);
            SpaceTravel.launch(player, CelestialBodies.EARTH);
        });
        if (ticks < 20 || ticks == 20 && !CosmosClientSmoke.ready(CelestialBodies.SPACE)) {
            if (ticks == 20) ticks = 19;
            return false;
        }
        return true;
    }

    private static boolean view(Minecraft game, View view) throws Exception {
        String file = "voxel-mars-" + view.name + ".png";
        if (!inSpace()) return false;
        if (ticks == 21) {
            CosmosClientConfig.BLOCK_PLANETS.set(!view.photo);
            CosmosClientSmoke.server(player -> {
                long time = player.server.overworld().getGameTime();
                double day = dayFor(view, time, player.server.overworld().getDayTime());
                player.server.overworld().setDayTime((long) day);
                say(String.format(Locale.ROOT, "%s: day clock set to %.0f", file, day));
            });
        }
        if (ticks == 50) CosmosClientSmoke.server(player -> {
            long time = player.server.overworld().getGameTime();
            var mars = CelestialBodies.MARS;
            Vec3 center = mars.center(time), toward = facing(view, time);
            Vec3 eye = center.add(toward.scale(mars.halfSize() * view.radii));
            Vec3 target = center;
            if (view.up > 0) {
                Vec3 down = toward.scale(-1), north = mars.spinAxis().subtract(toward.scale(toward.dot(mars.spinAxis()))).normalize();
                double turn = Math.toRadians(view.up);
                target = eye.add(down.scale(Math.cos(turn)).add(north.scale(Math.sin(turn))).scale(mars.halfSize()));
            }
            double angle = Math.toDegrees(Math.acos(Math.clamp(toward.dot(CelestialBodies.sunPosition(time).subtract(center).normalize()), -1, 1)));
            say(String.format(Locale.ROOT, "%s: %.2f radii out, %.1f degrees round from the Sun", file, view.radii, angle));
            CosmosClientSmoke.look(player, eye, target);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        if (ticks == 80 && view.up > 0) CosmosClientSmoke.server(player -> {
            long time = player.server.overworld().getGameTime();
            var mars = CelestialBodies.MARS;
            Vec3 here = CosmosClientSmoke.truly(player.position(), time);
            Vec3 up = here.subtract(mars.center(time)).normalize(), at = here.add(up.scale(6));
            Vec3 north = mars.spinAxis().subtract(up.scale(up.dot(mars.spinAxis()))).normalize();
            double turn = Math.toRadians(view.up);
            CosmosClientSmoke.look(player, at, at.add(up.scale(-Math.cos(turn)).add(north.scale(Math.sin(turn))).scale(mars.halfSize())));
        });
        return shoot(game, file, view.name.equals("wide"), view.photo, true);
    }

    private static boolean shoot(Minecraft game, String file, boolean blocksForPhoto, boolean photo, boolean lit) throws Exception {
        if (ticks == 120) CosmosClientSmoke.capture(file);
        if (ticks == 135) pending = file;
        if (ticks >= 150 && pending != null && check(game, pending, blocksForPhoto, photo, lit)) pending = null;
        if (ticks >= 150 && pending == null) {
            CosmosClientConfig.BLOCK_PLANETS.set(true);
            at++;
            ticks = 0;
        }
        CosmosClientSmoke.require(ticks < 600, "The shot " + file + " was never checked");
        return false;
    }

    private static boolean underfoot(Minecraft game) {
        var mars = CelestialBodies.MARS;
        if (ticks == 1) CosmosClientSmoke.server(player -> {
            double ground = mars.halfSize() * mars.surfaceScale();
            double x = Math.toRadians(-100 - mars.mapLongitudeOffset()) * ground, z = -ground * asinh(Math.tan(Math.toRadians(5)));
            var level = player.server.getLevel(mars.surfaceDimension());
            player.teleportTo(level, x, 900, z, 0, 0);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        if (ticks == 60 && CosmosClientSmoke.ready(mars.surfaceDimension())) CosmosClientSmoke.server(player ->
                CosmosClientSmoke.look(player, player.position(), player.position().add(-1000, -380, 600)));
        if (ticks == 60 && !CosmosClientSmoke.ready(mars.surfaceDimension())) ticks = 59;
        if (ticks == 300) CosmosClientSmoke.capture("voxel-mars-underfoot.png");
        if (ticks > 330 && !CosmosClientSmoke.capturing()) {
            at++;
            ticks = 0;
        }
        CosmosClientSmoke.require(ticks < 1200, "The view from high over Mars was never taken");
        return false;
    }

    private static boolean other(Minecraft game, CelestialBody body) throws Exception {
        String file = "voxel-" + body.id() + ".png";
        if (!inSpace()) return false;
        if (ticks == 21) CosmosClientSmoke.server(player -> {
            long time = player.server.overworld().getGameTime();
            Vec3 center = body.center(time), sun = CelestialBodies.sunPosition(time).subtract(center).normalize();
            Vec3 side = sun.cross(new Vec3(0, 1, 0));
            side = side.lengthSqr() < 0.01 ? sun.cross(new Vec3(1, 0, 0)).normalize() : side.normalize();
            double turn = Math.toRadians(55);
            Vec3 from = sun.scale(Math.cos(turn)).add(side.scale(Math.sin(turn))).add(0, 0.2, 0).normalize();
            eclipsed = inPlanetsShadow(body, time);
            say(String.format(Locale.ROOT, "%s: 2.3 radii out, 55 degrees round from the Sun%s", file, eclipsed ? " (in its planet's shadow)" : ""));
            CosmosClientSmoke.look(player, center.add(from.scale(body.halfSize() * 2.3)), center);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        return shoot(game, file, false, false, !eclipsed);
    }
    private static boolean inPlanetsShadow(CelestialBody body, long time) {
        if (!CelestialBodies.planetMoon(body)) return false;
        CelestialBody planet = CelestialBodies.parent(body);
        Vec3 middle = planet.center(time), sun = CelestialBodies.sunPosition(time).subtract(middle).normalize();
        Vec3 off = body.center(time).subtract(middle);
        double along = off.dot(sun);
        return along < 0 && off.subtract(sun.scale(along)).length() < planet.halfSize() + body.halfSize();
    }

    private static boolean home(Minecraft game) {
        if (ticks == 1) CosmosClientSmoke.server(player -> {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.teleportTo(player.server.overworld(), 4200.5, 300, -1300.5, 0, 0);
        });
        if (ticks > 20 && CosmosClientSmoke.ready(Level.OVERWORLD)) {
            say(VIEWS.size() + 1 + OTHERS.size() + " pictures taken");
            at = -1;
            ticks = 0;
            return true;
        }
        CosmosClientSmoke.require(ticks < 900, "The player never came back to Earth");
        return false;
    }

    private static Vec3 facing(View view, long time) {
        var mars = CelestialBodies.MARS;
        double lon = Math.toRadians(view.lon - mars.mapLongitudeOffset()), lat = Math.toRadians(view.lat), c = Math.cos(lat);
        return mars.toSpaceDirection(new Vec3(c * Math.cos(lon), Math.sin(lat), -c * Math.sin(lon)), time);
    }
    private static double dayFor(View view, long time, long dayNow) {
        double best = dayNow, error = 1e9;
        Vec3 sun = CelestialBodies.sunPosition(time).subtract(CelestialBodies.MARS.center(time)).normalize();
        for (int k = 0; k < 1200; k++) {
            double day = dayNow + k * 25.0;
            Vec3 toward = CelestialBodies.atDayTime(time, day, () -> facing(view, time));
            double off = Math.abs(Math.toDegrees(Math.acos(Math.clamp(toward.dot(sun), -1, 1))) - view.fromSun);
            if (off < error) { error = off; best = day; }
        }
        return best;
    }

    private static boolean check(Minecraft game, String file, boolean blocksForPhoto, boolean photo, boolean lit) throws Exception {
        Path path = game.gameDirectory.toPath().resolve("screenshots").resolve(file);
        if (!path.toFile().isFile()) return false;
        BufferedImage image = ImageIO.read(path.toFile());
        if (image == null) return false;
        int w = image.getWidth(), h = image.getHeight();
        double sum = 0;
        int count = 0;
        for (int y = h * 2 / 5; y < h * 3 / 5; y += 2) for (int x = w * 2 / 5; x < w * 3 / 5; x += 2) {
            int rgb = image.getRGB(x, y);
            sum += ((rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255)) / 3.0;
            count++;
        }
        double middle = sum / count;
        say(String.format(Locale.ROOT, "%s: middle %.1f", file, middle));
        if (lit) CosmosClientSmoke.require(middle > 25, "The world in " + file + " must be drawn and lit in the middle: " + middle);
        if (blocksForPhoto) lastBlocks = image;
        if (photo && lastBlocks != null && lastBlocks.getWidth() == w && lastBlocks.getHeight() == h) {
            double differ = 0;
            int pixels = 0;
            for (int y = 0; y < h; y += 2) for (int x = 0; x < w; x += 2) {
                int a = image.getRGB(x, y), b = lastBlocks.getRGB(x, y);
                differ += Math.abs((a >> 16 & 255) - (b >> 16 & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255)) + Math.abs((a & 255) - (b & 255));
                pixels++;
            }
            differ /= pixels * 3.0;
            say(String.format(Locale.ROOT, "the photograph against the blocks: %.2f of 255 apart on average", differ));
            CosmosClientSmoke.require(differ > 1.0, "With blockPlanets off Mars must be the photograph again, not the blocks: " + differ);
        }
        return true;
    }

    private static double asinh(double v) { return Math.log(v + Math.sqrt(v * v + 1)); }
    private static void say(String what) { System.out.println("COSMOS_SMOKE: voxel planets: " + what); }

    private VoxelPlanetsSmoke() {}
}
