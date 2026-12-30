package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.spacecraft.PathfinderFlightHud;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.beyondthecosmos.spacecraft.PathfinderFlightAction;
import com.beyondthecosmos.spacecraft.PathfinderLandingSite;
import com.beyondthecosmos.spacecraft.PathfinderOrbit;
import com.beyondthecosmos.spacecraft.SpacecraftContent;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** The Pathfinder's orbit in real flight. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class OrbitSmoke {
    private record Frame(double clock, Vec3 camera, Vec3 up, boolean orbiting) {}
    private static final List<Frame> FRAMES = new ArrayList<>();
    private static final StringBuilder LAP = new StringBuilder();
    private static boolean recording;
    private static long clientTicks;

    private static int step, ticks, refusedBefore, correctionsBefore, jumpsBefore, visit, mark;
    private static double height, swept, worstHeight, nearest, lowestLap;
    private static boolean shot, edgeShot, halfShot;
    @Nullable private static Vec3 lastOut, startGround;
    @Nullable private static UUID craftId;
    private static final CelestialBody[] VISITS = {CelestialBodies.MOON, CelestialBodies.VENUS, CelestialBodies.MERCURY};

    @SubscribeEvent public static void countTicks(ClientTickEvent.Post event) { clientTicks++; }

    @SubscribeEvent public static void frame(RenderFrameEvent.Post event) {
        if (!recording) return;
        var game = Minecraft.getInstance();
        var craft = craft(game);
        if (craft == null) return;
        float partial = game.getTimer().getGameTimeDeltaPartialTick(false);
        var up = craft.renderAttitude(partial).transform(new Vector3d(0, 1, 0));
        FRAMES.add(new Frame(clientTicks + partial, game.player.getEyePosition(partial), new Vec3(up.x, up.y, up.z), craft.orbit() != null));
    }

    private static boolean shortRun() { return System.getProperty("beyondthecosmos.smoke.only", "").isEmpty(); }
    private static boolean quarterLap() { return !"orbit".equals(System.getProperty("beyondthecosmos.smoke.only")); }

    static boolean tick(Minecraft game) throws Exception {
        ticks++;
        CosmosClientSmoke.done();
        var craft = craft(game);
        boolean aboard = craft != null && game.player.getVehicle() == craft;
        var keys = game.options;
        long time = game.level == null ? 0 : game.level.getGameTime();
        switch (step) {
            case 0 -> {
                if (ticks == 40) CosmosClientSmoke.server(player -> board(player, CelestialBodies.MARS, PathfinderOrbit.lowest(CelestialBodies.MARS) + 60, new Vec3(1, 0.05, -0.3)));
                if (ticks > 120 && aboard && CosmosClientSmoke.ready(CelestialBodies.SPACE)) next();
                CosmosClientSmoke.require(ticks < 1200, "The orbit test never got aboard over Mars");
            }
            case 1 -> {
                if (ticks == 1) { refusedBefore = PathfinderEntity.refusedMoves; correctionsBefore = PathfinderEntity.clientPositionCorrections; release(keys); }
                if (craft.orbit() != null) {
                    var orbit = craft.orbit();
                    CosmosClientSmoke.require(orbit.body() == CelestialBodies.MARS, "Let go over Mars, the craft must orbit Mars, not " + orbit.body().id());
                    startGround = PathfinderOrbit.up(orbit.body(), CosmosClientSmoke.truly(craft.position(), time), time);
                    height = PathfinderOrbit.height(orbit.body(), CosmosClientSmoke.truly(craft.position(), time), time);
                    lowestLap = PathfinderOrbit.lap(orbit.body(), height);
                    String hud = PathfinderFlightHud.orbitLine(orbit, craft).getString();
                    CosmosClientSmoke.require(hud.startsWith("Orbiting Mars") && (hud.contains("blocks up") || hud.contains("km up")) && hud.contains("one lap in"),
                            "The HUD must say the craft orbits Mars: " + hud);
                    System.out.println("COSMOS_SMOKE: orbit: in orbit round Mars " + ticks + " ticks after letting go, " + fmt(height) + " blocks up; HUD \"" + hud + "\"");
                    swept = 0; worstHeight = 0; nearest = Double.MAX_VALUE; lastOut = null; shot = edgeShot = halfShot = false;
                    LAP.setLength(0); LAP.append("tick,height,cube distance,swept degrees,speed\n");
                    FRAMES.clear(); recording = true;
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    CosmosClientSmoke.captureWithGui("310-orbit-mars-settled.png");
                    next();
                }
                CosmosClientSmoke.require(ticks < 60, "Let go 60 blocks above Mars's lowest orbit, the craft must settle into orbit");
            }
            case 2 -> {
                var orbit = craft == null ? null : craft.orbit();
                CosmosClientSmoke.require(aboard && orbit != null && game.level.dimension().equals(CelestialBodies.SPACE),
                        "The craft must stay in orbit round Mars, with its pilot aboard, all the way round (" + ticks + " ticks in)");
                var mars = CelestialBodies.MARS;
                Vec3 out = CosmosClientSmoke.truly(craft.position(), time).subtract(mars.center(time));
                Vec3 flat = out.subtract(orbit.normal().scale(out.dot(orbit.normal())));
                if (lastOut != null) swept += Math.atan2(lastOut.cross(flat).dot(orbit.normal()), lastOut.dot(flat));
                lastOut = flat;
                double now = PathfinderOrbit.height(mars, CosmosClientSmoke.truly(craft.position(), time), time);
                if (ticks > 100) worstHeight = Math.max(worstHeight, Math.abs(now - height));
                else height = now;
                nearest = Math.min(nearest, mars.distanceToSurface(CosmosClientSmoke.truly(craft.position(), time), time));
                Vec3 ground = PathfinderOrbit.up(mars, CosmosClientSmoke.truly(craft.position(), time), time);
                CosmosClientSmoke.require(craft.up().dot(ground) > 0.98, "Mars must stay below the craft: its up " + craft.up() + ", the ground's " + ground);
                if (ticks % 20 == 0) LAP.append(String.format(Locale.ROOT, "%d,%.3f,%.1f,%.2f,%.4f%n", ticks, now, mars.distanceToSurface(CosmosClientSmoke.truly(craft.position(), time), time),
                        Math.toDegrees(swept), craft.getDeltaMovement().length()));
                if (!edgeShot && ground.dot(startGround) < Math.cos(Math.toRadians(45))) { edgeShot = true; CosmosClientSmoke.captureWithGui("311-orbit-mars-round-an-edge.png"); }
                if (!halfShot && Math.toDegrees(swept) > 180) { halfShot = true; CosmosClientSmoke.capture("312-orbit-mars-halfway.png"); }
                if (ticks == 600) CosmosClientSmoke.server(player -> {
                    var ship = player.getVehicle() instanceof PathfinderEntity s ? s : null;
                    CosmosClientSmoke.require(ship != null && ship.orbit() != null && ship.orbit().body() == mars,
                            "The server must have the pilot's orbit round Mars: " + (ship == null ? "no craft" : ship.orbit()));
                });
                double goal = quarterLap() ? Math.PI / 2 : 2 * Math.PI;
                if (swept >= goal && !CosmosClientSmoke.capturing()) {
                    recording = false;
                    double share = (ticks - 1) / lowestLap;
                    CosmosClientSmoke.require(worstHeight < 2, "The craft must hold its height round the orbit: it strayed " + fmt(worstHeight) + " from " + fmt(height));
                    CosmosClientSmoke.require(nearest > mars.entryClearance() + 50, "The orbit came within " + fmt(nearest) + " blocks of Mars's cube");
                    CosmosClientSmoke.require(share * 2 * Math.PI / goal > 0.75 && share * 2 * Math.PI / goal < 1.4,
                            "A lap must take about " + Math.round(lowestLap) + " ticks, but " + Math.round(Math.toDegrees(goal)) + " degrees took " + ticks);
                    int refused = PathfinderEntity.refusedMoves - refusedBefore, corrected = PathfinderEntity.clientPositionCorrections - correctionsBefore;
                    CosmosClientSmoke.require(refused <= 3 && corrected <= 3, "The server must take the orbiting craft's moves: " + refused + " refused, " + corrected + " corrections");
                    checkFrames();
                    var file = game.gameDirectory.toPath().resolve("validation/orbit-lap.csv");
                    Files.createDirectories(file.getParent());
                    Files.writeString(file, LAP);
                    System.out.println("COSMOS_SMOKE: orbit: " + Math.round(Math.toDegrees(swept)) + " degrees round Mars in " + ticks + " ticks (a lap "
                            + Math.round(lowestLap) + "), height " + fmt(height) + " held within " + fmt(worstHeight) + ", nearest the cube " + fmt(nearest)
                            + ", " + refused + " moves refused, " + corrected + " corrections");
                    next();
                }
                CosmosClientSmoke.require(ticks < lowestLap * 1.5 * goal / (2 * Math.PI) + 100, "The lap never came round: " + Math.round(Math.toDegrees(swept)) + " degrees in " + ticks + " ticks");
            }
            case 3 -> {
                keys.keyUp.setDown(ticks >= 2 && ticks < 22);
                if (ticks == 3) {
                    CosmosClientSmoke.require(craft.orbit() == null, "Thrust must take the craft out of orbit at once");
                    System.out.println("COSMOS_SMOKE: orbit: thrust took it out of orbit at once");
                }
                if (ticks > 22 && mark == 0 && craft.orbit() != null) {
                    mark = ticks;
                    CosmosClientSmoke.require(ticks - 22 >= PathfinderOrbit.SETTLE - 1 && ticks - 22 < 40, "Let go again, the craft must settle into orbit after a second: " + (ticks - 22));
                    System.out.println("COSMOS_SMOKE: orbit: let go again, in orbit " + (ticks - 22) + " ticks later, "
                            + fmt(PathfinderOrbit.height(CelestialBodies.MARS, CosmosClientSmoke.truly(craft.position(), time), time)) + " blocks up");
                    if (shortRun()) step = 8;
                    next();
                }
                CosmosClientSmoke.require(ticks < 100, "Let go after thrust, the craft must settle into orbit again");
            }
            case 4 -> {
                if (ticks == 1) press(craft);
                if (mark == 0 && craft != null && craft.autopilot().active()) mark = ticks;
                if (mark > 0 && ticks == mark + 1) CosmosClientSmoke.require(craft.orbit() == null, "The flight computer must take the craft out of orbit at once");
                CosmosClientSmoke.require(mark > 0 || ticks < 40, "The flight computer never took over from orbit");
                if (ticks > 20 && craft != null && game.level.dimension().equals(CelestialBodies.MARS_DIMENSION) && !craft.autopilot().active()) {
                    CosmosClientSmoke.server(player -> CosmosClientSmoke.require(player.getVehicle() instanceof PathfinderEntity ship
                            && PathfinderLandingSite.nearGround(ship), "The flight computer must land the craft on Mars's ground from orbit"));
                    System.out.println("COSMOS_SMOKE: orbit: the flight computer landed the craft on Mars from orbit at " + craft.position() + " after " + ticks + " ticks");
                    CosmosClientSmoke.capture("313-orbit-landed-on-mars.png");
                    next();
                }
                CosmosClientSmoke.require(ticks < 3000, "The flight computer never landed on Mars from orbit: " + (craft == null ? "no craft" : craft.autopilot().plan() + " " + craft.position()));
            }
            case 5 -> {
                if (ticks == 40) press(craft);
                if (mark == 0 && ticks > 60 && craft != null && game.level.dimension().equals(CelestialBodies.SPACE) && !craft.autopilot().active()) mark = ticks;
                if (mark > 0) CosmosClientSmoke.require(craft.orbit() == null, "Parked in the hover zone after takeoff, the craft must hover, not orbit");
                if (mark > 0 && ticks == mark + 60) {
                    System.out.println("COSMOS_SMOKE: orbit: took off from Mars; parked "
                            + fmt(CelestialBodies.MARS.distanceToSurface(CosmosClientSmoke.truly(craft.position(), time), time)) + " blocks up, it hovers");
                    mark = 0;
                    next();
                }
                CosmosClientSmoke.require(ticks < 3000, "The flight computer never took the craft back up from Mars: " + (craft == null ? "no craft" : craft.autopilot().plan()));
            }
            case 6 -> {
                double up = CelestialBodies.MARS.distanceToSurface(CosmosClientSmoke.truly(craft.position(), time), time);
                boolean climbing = mark == 0 && up < 450;
                keys.keyJump.setDown(climbing); keys.keySprint.setDown(climbing);
                if (climbing) CosmosClientSmoke.require(craft.orbit() == null, "Climbing, the craft must stay out of orbit");
                else if (mark == 0) mark = ticks;
                if (mark > 0 && craft.orbit() != null) {
                    double at = PathfinderOrbit.height(CelestialBodies.MARS, CosmosClientSmoke.truly(craft.position(), time), time);
                    CosmosClientSmoke.require(at > 400, "Let go 450 blocks up, the craft must orbit there, not " + fmt(at));
                    System.out.println("COSMOS_SMOKE: orbit: climbed out of the hover zone and let go: in orbit " + fmt(at) + " blocks up");
                    mark = 0;
                    next();
                }
                CosmosClientSmoke.require(ticks < 900, "Climbed out of the hover zone and let go, the craft must orbit (" + fmt(up) + " up)");
            }
            case 7 -> {
                boolean hold = ticks < 120;
                keys.keyUp.setDown(hold); keys.keySprint.setDown(hold);
                if (ticks == 3) CosmosClientSmoke.require(craft.orbit() == null, "The turbo's thrust must take the craft out of orbit at once");
                if (ticks == 110) {
                    CosmosClientSmoke.require(craft.turboLevel() > 0.5f, "Out of orbit the turbo must run as ever: spool " + craft.turboLevel());
                    CosmosClientSmoke.captureWithGui("314-orbit-turbo.png");
                    System.out.println("COSMOS_SMOKE: orbit: the turbo ran from orbit (spool " + craft.turboLevel() + ")");
                }
                if (ticks > 120 && craft.orbit() != null) {
                    System.out.println("COSMOS_SMOKE: orbit: let go after the turbo, in orbit again " + (ticks - 120) + " ticks later, "
                            + fmt(PathfinderOrbit.height(CelestialBodies.MARS, CosmosClientSmoke.truly(craft.position(), time), time)) + " blocks up");
                    next();
                }
                CosmosClientSmoke.require(ticks < 260, "Let go after the turbo, the craft must settle into orbit again");
            }
            case 8 -> next();
            case 9 -> {
                if (ticks == 1) {
                    CosmosClientSmoke.server(player -> {
                        long now = player.level().getGameTime();
                        var mars = CelestialBodies.MARS;
                        board(player, mars, 600, mars.toBodyDirection(CelestialBodies.EARTH.center(now).subtract(mars.center(now)).normalize(), now));
                        aim(player, CelestialBodies.EARTH);
                    });
                    jumpsBefore = PathfinderEntity.hyperdriveJumps;
                }
                if (mark == 0 && ticks > 40 && aboard && CosmosClientSmoke.ready(CelestialBodies.SPACE) && craft.orbit() != null) {
                    CosmosClientSmoke.require(craft.hyperdriveAim() == CelestialBodies.EARTH && craft.hyperdriveInRange(CelestialBodies.EARTH),
                            "In orbit over the side of Mars facing Earth, the craft must be aimed at Earth and clear for the hyperdrive");
                    mark = ticks;
                }
                keys.keyJump.setDown(mark > 0 && PathfinderEntity.hyperdriveJumps == jumpsBefore);
                float state = craft == null ? 0 : craft.hyperState();
                if (mark > 0 && state > 0.2f && state < 1 && PathfinderEntity.hyperdriveJumps == jumpsBefore) {
                    CosmosClientSmoke.require(craft.orbit() != null, "Counting down to a jump, the craft must stay in orbit");
                    CosmosClientSmoke.require(craft.hyperdriveAim() == CelestialBodies.EARTH, "Counting down in orbit, the craft must keep its aim on Earth");
                    if (state > 0.8f && !shot) { shot = true; CosmosClientSmoke.captureWithGui("315-orbit-hyperdrive-countdown.png"); }
                }
                if (PathfinderEntity.hyperdriveJumps > jumpsBefore) {
                    System.out.println("COSMOS_SMOKE: orbit: the hyperdrive counted down in orbit round Mars and jumped");
                    shot = false;
                    next();
                }
                CosmosClientSmoke.require(ticks < 900, "The hyperdrive never jumped from orbit (state " + state + ", orbit " + (craft == null ? null : craft.orbit()) + ")");
            }
            case 10 -> {
                keys.keyJump.setDown(false);
                var orbit = craft == null ? null : craft.orbit();
                if (orbit != null && ticks > 20) {
                    double at = PathfinderOrbit.height(orbit.body(), CosmosClientSmoke.truly(craft.position(), time), time);
                    CosmosClientSmoke.require(orbit.body() == CelestialBodies.EARTH && Math.abs(CelestialBodies.EARTH.distanceToSurface(CosmosClientSmoke.truly(craft.position(), time), time) - PathfinderEntity.hyperStandoff(CelestialBodies.EARTH)) < 80,
                            "After the jump the craft must orbit Earth at the jump's standoff: " + orbit.body().id() + ", " + fmt(at));
                    String hud = PathfinderFlightHud.orbitLine(orbit, craft).getString();
                    CosmosClientSmoke.require(hud.startsWith("Orbiting Earth") && hud.contains("km up"), "The HUD must say the craft orbits Earth, in km: " + hud);
                    System.out.println("COSMOS_SMOKE: orbit: " + ticks + " ticks after the jump, in orbit round Earth, " + fmt(at) + " blocks up; HUD \"" + hud + "\"");
                    mark = ticks;
                    next();
                }
                CosmosClientSmoke.require(ticks < 200, "After the jump and Space let go, the craft must orbit Earth");
            }
            case 11 -> {
                if (ticks == 60) CosmosClientSmoke.captureWithGui("316-orbit-earth-after-the-jump.png");
                if (ticks > 65 && !CosmosClientSmoke.capturing()) { visit = 0; next(); }
            }
            case 12 -> {
                CelestialBody body = VISITS[visit];
                if (ticks == 1) CosmosClientSmoke.server(player -> board(player, body, PathfinderOrbit.lowest(body) + 80, new Vec3(1, 0.1, 0.2)));
                if (mark == 0 && ticks > 40 && aboard && CosmosClientSmoke.ready(CelestialBodies.SPACE) && craft.orbit() != null) {
                    mark = ticks;
                    height = PathfinderOrbit.height(body, CosmosClientSmoke.truly(craft.position(), time), time);
                    worstHeight = 0;
                }
                if (mark > 0 && ticks > mark + 100) worstHeight = Math.max(worstHeight, Math.abs(PathfinderOrbit.height(body, CosmosClientSmoke.truly(craft.position(), time), time) - height));
                if (mark > 0 && ticks == mark + 100) height = PathfinderOrbit.height(body, CosmosClientSmoke.truly(craft.position(), time), time);
                if (mark > 0 && ticks == mark + 200) CosmosClientSmoke.captureWithGui("31" + (7 + visit) + "-orbit-" + body.id() + ".png");
                if (mark > 0 && ticks == mark + 300) {
                    var orbit = craft.orbit();
                    CosmosClientSmoke.require(orbit != null && orbit.body() == body, "Let go over " + body.id() + ", the craft must orbit it");
                    CosmosClientSmoke.require(worstHeight < 2, "Round " + body.id() + " the craft must hold its height: strayed " + fmt(worstHeight));
                    String hud = PathfinderFlightHud.orbitLine(orbit, craft).getString();
                    System.out.println("COSMOS_SMOKE: orbit: round " + body.id() + ", height held within " + fmt(worstHeight) + "; HUD \"" + hud + "\"");
                    mark = 0;
                    if (++visit < VISITS.length) ticks = 0; else next();
                }
                CosmosClientSmoke.require(ticks < 1200, "The craft never settled into orbit round " + body.id());
            }
            default -> {
                if (CosmosClientSmoke.capturing()) return false;
                release(keys);
                game.options.setCameraType(CameraType.FIRST_PERSON);
                System.out.println("COSMOS_SMOKE: orbit: done");
                step = 0; ticks = 0; craftId = null; recording = false;
                return true;
            }
        }
        return false;
    }
    private static void next() { step++; ticks = 0; mark = 0; System.out.println("COSMOS_SMOKE: orbit step " + step); }
    private static void release(Options keys) {
        keys.keyUp.setDown(false); keys.keyDown.setDown(false); keys.keyJump.setDown(false); keys.keySprint.setDown(false);
        keys.keyLeft.setDown(false); keys.keyRight.setDown(false);
    }
    private static void press(PathfinderEntity craft) {
        CosmosClientSmoke.require(craft != null, "The pilot must be aboard to use the flight computer");
        PacketDistributor.sendToServer(new PathfinderFlightAction(craft.getId(), craft.epoch()));
    }

    private static void checkFrames() {
        double speed = 2 * PathfinderOrbit.speed(CelestialBodies.MARS, height), turn = 1.5 * PathfinderOrbit.speed(CelestialBodies.MARS, height) / height;
        double worstMove = -1, worstTurn = -1;
        for (int i = 1; i < FRAMES.size(); i++) {
            Frame a = FRAMES.get(i - 1), b = FRAMES.get(i);
            double ticks = Math.max(0, b.clock() - a.clock());
            worstMove = Math.max(worstMove, a.camera().distanceTo(b.camera()) - (speed * ticks + 0.1));
            worstTurn = Math.max(worstTurn, Math.acos(Math.clamp(a.up().dot(b.up()), -1, 1)) - (turn * ticks + 0.002));
        }
        CosmosClientSmoke.require(FRAMES.size() > 100, "Too few frames of the lap were recorded: " + FRAMES.size());
        CosmosClientSmoke.require(worstMove <= 0, "The pilot's view must glide round the orbit, but jumped " + fmt(worstMove) + " blocks further than the craft can go");
        CosmosClientSmoke.require(worstTurn <= 0, "The craft must turn smoothly round the orbit, but turned " + fmt(Math.toDegrees(worstTurn)) + " degrees further than the path");
        System.out.println("COSMOS_SMOKE: orbit: " + FRAMES.size() + " frames of the lap drawn smoothly (worst " + fmt(worstMove) + " blocks and "
                + fmt(Math.toDegrees(worstTurn)) + " degrees inside the allowance)");
    }

    private static void board(ServerPlayer player, CelestialBody body, double height, Vec3 bodyDirection) {
        var old = player.getVehicle();
        player.stopRiding();
        if (old != null) old.discard();
        var space = player.getServer().getLevel(CelestialBodies.SPACE);
        long time = space.getGameTime();
        Vec3 out = body.toSpaceDirection(bodyDirection.normalize(), time);
        Vec3 at = body.center(time).add(out.scale(PathfinderOrbit.radius(body, out, height, time)));
        Vec3 ground = PathfinderOrbit.up(body, at, time);
        Vec3 ahead = PathfinderOrbit.plane(body, at, time).cross(ground).normalize(), side = ahead.cross(ground);
        Quaterniond attitude = new Quaterniond().setFromNormalized(new Matrix3d(side.x, side.y, side.z, ground.x, ground.y, ground.z, -ahead.x, -ahead.y, -ahead.z));
        Vec3 eye = at.add(ground.scale(1.6)), view = ahead.scale(Math.cos(Math.toRadians(25))).subtract(ground.scale(Math.sin(Math.toRadians(25))));
        var slot = SpaceFrame.of(body);
        Vec3 local = slot.toLocal(at, time), localEye = slot.toLocal(eye, time);
        player.teleportTo(space, local.x, local.y + 1, local.z, 0, 0);
        CosmosClientSmoke.look(player, localEye, localEye.add(view));
        var ship = SpacecraftContent.PATHFINDER.get().create(space);
        ship.moveTo(local, 0, 0);
        ship.setAttitude(attitude);
        space.addFreshEntity(ship);
        craftId = ship.getUUID();
        CosmosClientSmoke.require(player.startRiding(ship, true), "The pilot could not board over " + body.id() + " for the orbit test");
        System.out.println("COSMOS_SMOKE: orbit: aboard over " + body.id() + ", " + fmt(height) + " blocks up at " + at);
    }
    private static void aim(ServerPlayer player, CelestialBody body) {
        if (!(player.getVehicle() instanceof PathfinderEntity ship)) return;
        Vec3 look = body.center(player.level().getGameTime()).subtract(ship.position()).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        ship.setAttitude(PathfinderEntity.level(yaw).rotateX(Math.asin(Math.clamp(look.y, -1, 1))));
        ship.setDeltaMovement(Vec3.ZERO);
    }
    @Nullable private static PathfinderEntity craft(Minecraft game) {
        if (game.player != null && game.player.getVehicle() instanceof PathfinderEntity craft) return craft;
        if (game.level == null || craftId == null) return null;
        for (var entity : game.level.entitiesForRendering())
            if (entity instanceof PathfinderEntity craft && craft.getUUID().equals(craftId)) return craft;
        return null;
    }
    private static String fmt(double value) { return String.format(Locale.ROOT, "%.2f", value); }

    private OrbitSmoke() {}
}
