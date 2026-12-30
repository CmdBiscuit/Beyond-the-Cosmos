package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.TimeWarpClient;
import com.beyondthecosmos.client.map.ManeuverNodes;
import com.beyondthecosmos.client.map.MapWorld;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.client.map.TransferPlanner;
import com.beyondthecosmos.client.rocketry.NavTargets;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.Orbit;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.lwjgl.glfw.GLFW;

final class NodeSmoke {
    private static int step, ticks, nodeTick;
    private static double speed, planned;
    private static final List<String> FAILURES = new ArrayList<>();

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        switch (step) {
            case 0 -> { if (RescaleSmoke.deckInOrbit(game, ticks)) next(); }
            case 1 -> {
                double radius = RescaleSmoke.radius();
                speed = Math.sqrt(Gravity.mu(CelestialBodies.EARTH) / radius);
                if (ticks == 1) { ManeuverNodes.clear(); game.setScreen(new OrbitMapScreen()); }
                if (ticks == 2) OrbitMapScreen.view(null, radius * 3, 0.5, 0.9);
                if (!(game.screen instanceof OrbitMapScreen map)) { fail("the map must be open"); return finish(); }
                double now = game.level.getGameTime();
                if (ticks == 30) {
                    double want = now + 300 * Math.sqrt(CelestialBody.KSP_SCALE);
                    double[] best = null;
                    for (double[] point : OrbitMapScreen.wayShown()) if (best == null || Math.abs(point[2] - want) < Math.abs(best[2] - want)) best = point;
                    if (best == null) { fail("the map must draw the player's orbit"); return finish(); }
                    map.mouseClicked(best[0], best[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
                    map.mouseReleased(best[0], best[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
                    var nodes = ManeuverNodes.nodes();
                    say(String.format(Locale.ROOT, "a click on the orbit at (%.0f, %.0f), %.1f s ahead: %d node(s)%s", best[0], best[1], (best[2] - now) / 20, nodes.size(),
                            nodes.isEmpty() ? "" : String.format(Locale.ROOT, ", %.1f s ahead", (nodes.get(0).time() - now) / 20)));
                    if (nodes.size() != 1 || Math.abs(nodes.get(0).time() - best[2]) > 30) fail("a click on the orbit must put one node there");
                    else nodeTick = (int) Math.round(nodes.get(0).time() - now) + ticks;
                }
                var nodes = ManeuverNodes.nodes();
                var node = nodes.isEmpty() ? null : nodes.get(0);
                if (ticks == 36) {
                    var handles = OrbitMapScreen.handlesShown();
                    var marks = OrbitMapScreen.nodesShown();
                    if (handles.size() != 6 || marks.isEmpty()) { fail("the node being shaped must show six handles: " + handles.size()); return finish(); }
                    float[] h = handles.get(0), m = marks.get(0);
                    double dx = h[0] - m[0], dy = h[1] - m[1], length = Math.hypot(dx, dy);
                    map.mouseClicked(h[0], h[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
                    map.mouseDragged(h[0] + dx / length * 40, h[1] + dy / length * 40, GLFW.GLFW_MOUSE_BUTTON_LEFT, dx / length * 40, dy / length * 40);
                }
                if (ticks == 56) {
                    map.mouseReleased(0, 0, GLFW.GLFW_MOUSE_BUTTON_LEFT);
                    say(String.format(Locale.ROOT, "the prograde handle pulled out a second: prograde %.1f, normal %.1f, radial %.1f", node.prograde(), node.normal(), node.radial()));
                    if (node.prograde() < 5 || node.prograde() > 120 || node.normal() != 0 || node.radial() != 0) fail("pulling the prograde handle must shape a prograde burn alone");
                }
                if (ticks == 58) {
                    ManeuverNodes.set(node, 0.1 * speed, 0, 0);
                    var ruler = Gravity.ruler(node.at(), node.time());
                    Orbit after = Orbit.of(ruler.mu(), node.at().subtract(ruler.center()), node.after().subtract(ruler.velocity().scale(20)));
                    double r = node.at().subtract(ruler.center()).length(), expected = r * (2 / (2 - 1.21) - 1);
                    var burn = NavTargets.maneuver();
                    say(String.format(Locale.ROOT, "a prograde burn of %.1f (a tenth of %.1f) at %.0f out: highest %.0f (Kepler: %.0f); told %s, %.1f s ahead",
                            node.deltaV(), speed, r, after.highest(), expected, burn == null ? "nothing" : String.format(Locale.ROOT, "%.2f b/s along the way %.4f",
                                    burn.deltaV().length(), burn.deltaV().normalize().dot(node.alongWay())), burn == null ? Double.NaN : burn.secondsToNode()));
                    if (Math.abs(after.highest() / expected - 1) > 0.01) fail("the planned orbit's highest point must be where Kepler puts it");
                    if (burn == null || Math.abs(burn.deltaV().length() / node.deltaV() - 1) > 0.01 || burn.deltaV().normalize().dot(node.alongWay()) < 0.999
                            || Math.abs(burn.secondsToNode() - (node.time() - game.level.getGameTime() - game.getTimer().getGameTimeDeltaPartialTick(false)) / 20) > 0.2)
                        fail("the instruments must be told the node's burn");
                    planned = node.deltaV();
                    OrbitMapScreen.view(null, radius * 4.5, 0.5, 1.1);
                }
                if (ticks == 70) shoot(game, "nodes-1-planned.png");
                if (nodeTick > 0 && ticks == nodeTick - 20) CosmosClientSmoke.server(player -> kick(player, 0.5 * planned));
                if (nodeTick > 0 && ticks == nodeTick - 10) {
                    var burn = NavTargets.maneuver();
                    double left = burn == null ? Double.NaN : burn.deltaV().length();
                    say(String.format(Locale.ROOT, "half the burn done: %.2f of %.2f still to do", left, planned));
                    if (!(left > 0.35 * planned && left < 0.65 * planned)) fail("half the burn done must leave half still to do");
                }
                if (nodeTick > 0 && ticks == nodeTick - 6) {
                    var marks = OrbitMapScreen.nodesShown();
                    if (!marks.isEmpty()) map.mouseClicked(marks.get(0)[0], marks.get(0)[1], GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                }
                if (nodeTick > 0 && ticks == nodeTick - 4) {
                    say("right-clicked: " + ManeuverNodes.nodes().size() + " node(s), the instruments told " + (NavTargets.maneuver() == null ? "none" : "one"));
                    if (!ManeuverNodes.nodes().isEmpty() || NavTargets.maneuver() != null) fail("a right-clicked node must be gone");
                    next();
                }
                if (ticks > 1500) { fail("the node never came"); return finish(); }
            }
            case 2 -> {
                if (!(game.screen instanceof OrbitMapScreen map)) { fail("the map must be open"); return finish(); }
                if (ticks == 1) {
                    var node = ManeuverNodes.place(game.level.getGameTime() + 200);
                    ManeuverNodes.set(node, 0.5 * speed, 0, 0);
                    OrbitMapScreen.view(null, Gravity.far(CelestialBodies.EARTH, game.level.getGameTime()) * 2.4, 0.5, 1.1);
                }
                var node = ManeuverNodes.nodes().isEmpty() ? null : ManeuverNodes.nodes().get(0);
                if (ticks == 41) {
                    say("a burn past escaping: planned as a path out " + (node != null && node.plansAPath() ? "" : "NOT ") + "begun, " + (node != null && node.planWhole() ? "whole" : "not whole"));
                    if (node == null || !node.planWhole()) fail("a burn past escaping must plan a whole path out of Earth's pull within two seconds");
                }
                if (ticks == 50) shoot(game, "nodes-2-escape.png");
                if (ticks == 55) {
                    map.keyPressed(GLFW.GLFW_KEY_DELETE, 0, 0);
                    if (!ManeuverNodes.nodes().isEmpty()) fail("Delete must take the node away");
                }
                if (ticks == 60) next();
            }
            case 3 -> {
                if (!(game.screen instanceof OrbitMapScreen map)) { fail("the map must be open"); return finish(); }
                double now = game.level.getGameTime();
                var nodes = ManeuverNodes.nodes();
                if (ticks == 1) {
                    OrbitMapScreen.view(null, RescaleSmoke.radius() * 3, 0.5, 0.9);
                    TimeWarpClient.warpToNode();
                }
                if (ticks == 6) {
                    String said = OrbitMapScreen.saidShown();
                    say("the warp key with no maneuver planned: the map says " + said);
                    if (said == null || !said.contains("No maneuver planned")) fail("the map must show what the warp key answers: " + said);
                    shoot(game, "nodes-3-told.png");
                }
                if (ticks == 10) {
                    var node = ManeuverNodes.place(now + 60);
                    ManeuverNodes.set(node, 40, 0, 0);
                }
                if (ticks == 70 && !nodes.isEmpty()) burn(1);
                if (ticks == 130) {
                    String line = maneuverLine();
                    say("three seconds past a maneuver flown whole: " + line + ", " + (NavTargets.maneuver() == null ? "gone" : String.format(Locale.ROOT, "%.3f left", NavTargets.maneuver().deltaV().length())));
                    if (line == null || !line.contains("ago")) fail("a maneuver whose moment is past must say how long ago it was: " + line);
                    shoot(game, "nodes-4-ago.png");
                }
                if (ticks == 380) {
                    say("fifteen seconds past it: " + nodes.size() + " node(s)");
                    if (!nodes.isEmpty()) fail("a maneuver flown must go by itself");
                    ManeuverNodes.clear();
                    var node = ManeuverNodes.place(now + 60);
                    ManeuverNodes.set(node, 40, 0, 0);
                }
                if (ticks == 440 && !nodes.isEmpty()) burn(0.5);
                if (ticks == 750) {
                    String line = maneuverLine();
                    say("fifteen seconds past one flown half: " + nodes.size() + " node(s), " + line);
                    if (nodes.size() != 1 || line == null || !line.contains("ago")) fail("a maneuver half flown must stay, its moment past: " + nodes.size() + ", " + line);
                    OrbitMapScreen.view(MapWorld.EARTH, RescaleSmoke.radius() * 400, 0.5, 1.1);
                }
                if (ticks == 790 || ticks == 800) {
                    float[] at = OrbitMapScreen.worldShown(MapWorld.EARTH);
                    var marks = OrbitMapScreen.nodesShown();
                    if (at == null || marks.isEmpty()) { fail("Earth and the maneuver must be marked on the map"); return finish(); }
                    if (ticks == 790) {
                        say(String.format(Locale.ROOT, "the maneuver's mark lies %.1f pixels from Earth's", Math.hypot(marks.get(0)[0] - at[0], marks.get(0)[1] - at[1])));
                        map.mouseClicked(at[0], at[1], GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                        map.mouseReleased(at[0], at[1], GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                        say("a right click there: the menu " + (OrbitMapScreen.menuShown() == null ? "did not open" : "opened") + ", " + ManeuverNodes.nodes().size() + " node(s) left");
                        if (OrbitMapScreen.menuShown() == null || ManeuverNodes.nodes().size() != 1) {
                            fail("a right click on a world a maneuver's mark lies on must open the world's menu and leave the maneuver");
                            step = 4; ticks = 0;
                            return false;
                        }
                    } else {
                        shoot(game, "nodes-5-menu.png");
                        float[] line = OrbitMapScreen.menuShown(2);
                        if (line == null) fail("the menu must offer to take the maneuver away");
                        else {
                            map.mouseClicked(line[0], line[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
                            map.mouseReleased(line[0], line[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
                            say("its last line clicked: " + ManeuverNodes.nodes().size() + " node(s)");
                            if (!ManeuverNodes.nodes().isEmpty() || OrbitMapScreen.menuShown() != null) fail("the menu's last line must take the maneuver away");
                        }
                        next();
                    }
                }
            }
            case 4 -> {
                if (ticks % 4 != 0) return false;
                int k = ticks / 4 - 1;
                if (k < SHORT.length * 4 * 3) { fromShort(SHORT[k / 12], k / 3 % 4 * Math.PI / 2, new double[] {0.6, 2.4, 3.0}[k % 3]); return false; }
                say(String.format(Locale.ROOT, "to the Moon from %d orbits falling short of it: %d planned, %d not found, %d no orbit to plan from; the biggest burn %.1f blocks a second",
                        SHORT.length * 12, plannedShort, notFound, noOrbit, biggest));
                if (plannedShort < 33) fail("a way to the Moon must be found from most of the orbits falling short of it: " + plannedShort);
                game.setScreen(null);
                return finish();
            }
            default -> { return true; }
        }
        return false;
    }
    private static final double[] SHORT = {1_700_000, 2_300_000, 3_000_000, 5_000_000};
    private static int plannedShort, notFound, noOrbit;
    private static double biggest;
    private static void fromShort(double shy, double turned, double anomaly) {
        var earth = CelestialBodies.EARTH;
        double now = Minecraft.getInstance().level.getGameTime(), mu = Gravity.mu(earth), low = 1.2 * RescaleSmoke.radius();
        var moon = CelestialBodies.MOON.center(now).subtract(earth.center(now));
        double high = moon.length() - shy, a = (low + high) / 2, e = (high - low) / (high + low), p = a * (1 - e * e);
        double lowest = Math.atan2(-moon.z, moon.x) + Math.PI + turned, at = lowest + anomaly, r = p / (1 + e * Math.cos(anomaly)), v = Math.sqrt(mu / p);
        var out = new Vec3(Math.cos(at), 0, -Math.sin(at));
        var on = new Vec3(-Math.sin(at), 0, -Math.cos(at));
        var velocity = out.scale(v * e * Math.sin(anomaly)).add(on.scale(v * (1 + e * Math.cos(anomaly)))).add(earth.orbitalVelocity(now).scale(20));
        long began = System.nanoTime();
        double[] found = TransferPlanner.tried(CelestialBodies.MOON, earth.center(now).add(out.scale(r)), velocity);
        String from = String.format(Locale.ROOT, "%.0f short, its high end %.0f degrees round from the Moon, the craft %.0f past its low end", shy, Math.toDegrees(turned), Math.toDegrees(anomaly));
        if (found == null) { noOrbit++; say("from " + from + ": no orbit to plan from"); return; }
        double took = (System.nanoTime() - began) / 1.0E9;
        if (found.length == 0) { notFound++; say(String.format(Locale.ROOT, "from %s: no way found (%.1f s)", from, took)); return; }
        plannedShort++;
        biggest = Math.max(biggest, found[1]);
        say(String.format(Locale.ROOT, "from %s: %s, %.1f blocks a second in %.0f s, passing %.0f from the Moon's middle (%.0f wanted) (%.1f s)", from,
                TransferPlanner.Kind.values()[(int) found[0]], found[1], found[2] / 20, found[3], found[4], took));
        if (found[1] > Math.sqrt(2 * mu / low)) fail("from " + from + ": no rocket makes a burn of " + Math.round(found[1]) + " blocks a second");
        if (found[2] < 0) fail("from " + from + ": the burn planned is gone by already: " + found[2]);
    }
    private static String maneuverLine() {
        for (var line : OrbitMapScreen.panelShown()) if (line.startsWith("Maneuver ")) return line;
        return null;
    }
    private static void burn(double share) {
        var burn = NavTargets.maneuver();
        if (burn == null) return;
        var by = burn.deltaV().scale(share);
        CosmosClientSmoke.server(player -> {
            var space = player.server.getLevel(CelestialBodies.SPACE);
            var crafts = space == null ? null : SubLevelContainer.getContainer(space);
            if (crafts != null && crafts.getSubLevel(RescaleSmoke.craft()) instanceof ServerSubLevel craft)
                RigidBodyHandle.of(craft).addLinearAndAngularVelocity(new Vector3d(by.x, by.y, by.z), new Vector3d());
        });
    }
    private static boolean finish() {
        ManeuverNodes.clear();
        say(FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "Maneuver nodes: " + String.join("; ", FAILURES));
        step = 99;
        return true;
    }
    private static void next() { step++; ticks = 0; say("step " + step); }
    private static void say(String what) { System.out.println("COSMOS_SMOKE: nodes: " + what); }
    private static void fail(String what) { FAILURES.add(what); say("FAILURE: " + what); }
    private static void kick(ServerPlayer player, double by) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var crafts = space == null ? null : SubLevelContainer.getContainer(space);
        if (crafts == null || !(crafts.getSubLevel(RescaleSmoke.craft()) instanceof ServerSubLevel craft)) return;
        var handle = RigidBodyHandle.of(craft);
        Vector3d now = handle.getLinearVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(new Vector3d(now).normalize().mul(by), new Vector3d());
    }
    private static void shoot(Minecraft game, String file) {
        Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {});
        say("shot " + file);
    }

    private NodeSmoke() {}
}
