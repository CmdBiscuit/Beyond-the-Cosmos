package com.beyondthecosmos.client.map;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.TimeWarpClient;
import com.beyondthecosmos.client.rocketry.NavTargets;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.KeptOnTime;
import com.beyondthecosmos.space.Orbit;
import com.beyondthecosmos.space.SpaceTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

public final class ManeuverNodes {
    public static final class Node {
        double clock;
        double prograde, normal, radial;
        Vec3 at = Vec3.ZERO, before = Vec3.ZERO, after = Vec3.ZERO;
        Vec3 alongWay = new Vec3(1, 0, 0), up = new Vec3(0, 1, 0), out = new Vec3(0, 0, 1);
        @Nullable PathAhead path;
        boolean viaPath, frozen;
        @Nullable Vec3 burnFrom;
        double window, lap;
        double least = Double.POSITIVE_INFINITY;
        int since;

        public double time() { return SpaceTime.game(clock); }
        public double prograde() { return prograde; }
        public double normal() { return normal; }
        public double radial() { return radial; }
        public double deltaV() { return Math.sqrt(prograde * prograde + normal * normal + radial * radial); }
        public Vec3 burn() { return alongWay.scale(prograde).add(up.scale(normal)).add(out.scale(radial)); }
        public Vec3 at() { return at; }
        public Vec3 after() { return after; }
        public Vec3 alongWay() { return alongWay; }
        public Vec3 up() { return up; }
        public Vec3 out() { return out; }
        public boolean plansAPath() { return path != null; }
        public boolean planWhole() { return path != null && path.done(); }
    }

    public record Point(Vec3 at, Vec3 velocity) {}

    private static final List<Node> NODES = new ArrayList<>();
    @Nullable static Node selected;
    @Nullable static PathAhead way;

    static {
        NavTargets.maneuver = ManeuverNodes::next;
    }

    public static List<Node> nodes() { return List.copyOf(NODES); }
    @Nullable public static Node selected() { return selected; }

    public static Node place(double time) {
        Node node = new Node();
        node.clock = SpaceTime.at(time);
        NODES.add(node);
        NODES.sort(Comparator.comparingDouble(Node::time));
        replanFrom(node);
        selected = node;
        return node;
    }
    public static void set(Node node, double prograde, double normal, double radial) {
        node.prograde = prograde;
        node.normal = normal;
        node.radial = radial;
        node.burnFrom = null;
        node.least = Double.POSITIVE_INFINITY;
        replanFrom(node);
    }
    public static void move(Node node, double time) {
        node.clock = SpaceTime.at(time);
        node.frozen = false;
        node.burnFrom = null;
        node.least = Double.POSITIVE_INFINITY;
        NODES.sort(Comparator.comparingDouble(Node::time));
        for (int k = 0; k < NODES.size(); k++) replan(k);
    }
    static Node placePlanned(double time, Point here) {
        Node node = new Node();
        node.clock = SpaceTime.at(time);
        node.frozen = true;
        shape(node, here);
        NODES.add(node);
        NODES.sort(Comparator.comparingDouble(Node::time));
        selected = node;
        return node;
    }
    private static void retime(Node node, double time) {
        Vec3 from = node.burnFrom;
        node.clock = SpaceTime.at(time);
        NODES.sort(Comparator.comparingDouble(Node::time));
        replanFrom(node);
        node.burnFrom = from;
    }
    public static void delete(Node node) {
        int at = NODES.indexOf(node);
        if (at < 0) return;
        NODES.remove(at);
        if (selected == node) selected = null;
        for (int k = at; k < NODES.size(); k++) replan(k);
    }
    public static void clear() {
        NODES.clear();
        selected = null;
    }

    private static void replanFrom(Node node) {
        for (int k = Math.max(0, NODES.indexOf(node)); k < NODES.size(); k++) replan(k);
    }
    private static void replan(int index) {
        Node node = NODES.get(index);
        node.path = null;
        if (node.frozen) {
            node.after = node.before.add(node.burn());
            return;
        }
        Point here = index == 0 ? actualAt(node.time()) : plannedAt(NODES.get(index - 1), node.time());
        if (here == null) return;
        shape(node, here);
    }
    private static void shape(Node node, Point here) {
        var ruler = Gravity.ruler(here.at(), node.time());
        Vec3 from = here.at().subtract(ruler.center()), against = here.velocity().subtract(ruler.velocity().scale(20));
        Vec3 along = against.lengthSqr() > 1.0E-12 ? against.normalize() : new Vec3(1, 0, 0);
        Vec3 up = from.cross(against);
        up = up.lengthSqr() > 1.0E-12 ? up.normalize() : new Vec3(0, 1, 0);
        node.alongWay = along;
        node.up = up;
        node.out = along.cross(up);
        node.at = here.at();
        node.before = here.velocity();
        node.after = here.velocity().add(node.burn());
    }

    static double now() {
        var game = Minecraft.getInstance();
        return game.level == null ? 0 : game.level.getGameTime() + game.getTimer().getGameTimeDeltaPartialTick(false);
    }
    @Nullable public static Point actualAt(double time) {
        var state = OrbitMapScreen.state(now());
        if (state == null) return null;
        var ruler = Gravity.ruler(state.at(), state.then());
        Orbit orbit = Orbit.of(ruler.mu(), state.at().subtract(ruler.center()), state.velocity().subtract(ruler.velocity().scale(20)));
        boolean alone = orbit.closed() && ruler.alone(ruler.center().add(orbit.at(Math.PI)));
        var path = way;
        if (!alone && path != null && time >= path.begun()) {
            var point = path.at(time);
            if (point != null) return new Point(point.at(), point.velocity());
        }
        return kepler(state.at(), state.velocity(), state.then(), time);
    }
    @Nullable public static Point plannedAt(Node node, double time) {
        var path = node.path;
        if (path != null && time >= path.begun()) {
            var point = path.at(time);
            if (point != null) return new Point(point.at(), point.velocity());
        }
        return kepler(node.at, node.after, node.time(), time);
    }
    static Point kepler(Vec3 at, Vec3 velocity, double then, double time) {
        var ruler = Gravity.ruler(at, then);
        Orbit orbit = Orbit.of(ruler.mu(), at.subtract(ruler.center()), velocity.subtract(ruler.velocity().scale(20))).after((time - then) / 20);
        var there = Gravity.again(ruler, time);
        return new Point(there.center().add(orbit.at(orbit.anomaly())), there.velocity().scale(20).add(orbit.velocityAt(orbit.anomaly())));
    }

    @Nullable public static NavTargets.Burn next() {
        if (NODES.isEmpty()) return null;
        Node node = NODES.get(0);
        if (node.frozen) {
            var state = OrbitMapScreen.state(now());
            if (state == null) return null;
            if (Gravity.ruler(state.at(), state.then()).body() != Gravity.ruler(node.at, node.time()).body())
                return new NavTargets.Burn(node.burn(), (node.time() - now()) / 20);
        }
        Point actual = actualAt(node.time());
        if (actual == null) return null;
        return new NavTargets.Burn(node.after.subtract(actual.velocity()), (node.time() - now()) / 20);
    }

    private static long nextKeep;
    static boolean keep() {
        if (NODES.isEmpty()) return false;
        Node node = NODES.get(0);
        if (node.burnFrom == null) return false;
        double now = now(), left = node.time() - now;
        if (left < 20 * KeptOnTime.STILL) return false;
        var state = OrbitMapScreen.state(now);
        if (state == null) return false;
        var ruler = Gravity.ruler(state.at(), state.then());
        Orbit orbit = Orbit.of(ruler.mu(), state.at().subtract(ruler.center()), state.velocity().subtract(ruler.velocity().scale(20)));
        if (!orbit.closed() || !ruler.alone(ruler.center().add(orbit.at(Math.PI)))) return false;
        double lap = 20 * orbit.period();
        if (!(Math.abs(lap - node.lap) < 0.02 * node.lap)) return false;
        if (left > 3 * lap) {
            if (System.nanoTime() < nextKeep) return false;
            nextKeep = System.nanoTime() + 2_000_000_000L;
        }
        var passages = KeptOnTime.passages(orbit, state.then(), node.burnFrom);
        double time = KeptOnTime.moment(now, node.time(), SpaceTime.game(node.window), lap, passages);
        if (Double.isNaN(time)) return false;
        if (NODES.size() > 1 && time >= NODES.get(1).time()) return false;
        retime(node, time);
        return true;
    }

    private static final double DONE = 0.3, DONE_SHARE = 0.02;
    private static final double DONE_AFTER = 5;
    private static final int DONE_TICKS = 200;
    private static void flown() {
        if (NODES.isEmpty()) return;
        Node node = NODES.get(0);
        var burn = next();
        if (burn == null || node.deltaV() < 1.0E-3) return;
        double left = burn.deltaV().length();
        if (left < node.least - 0.02) { node.least = left; node.since = 0; }
        else node.since++;
        if (burn.secondsToNode() < -DONE_AFTER && node.since >= DONE_TICKS && node.least <= Math.max(DONE, DONE_SHARE * node.deltaV())) {
            BeyondTheCosmos.LOGGER.info("A maneuver of {} blocks a second is flown ({} left at the least): taken away", node.deltaV(), node.least);
            delete(node);
        }
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    public static final class Leaving {
        @SubscribeEvent public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            clear();
            way = null;
        }
        @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
            var game = Minecraft.getInstance();
            if (game.level == null || game.player == null || game.isPaused()) return;
            if (keep()) TimeWarpClient.nodeMoved();
            flown();
        }
        private Leaving() {}
    }

    private ManeuverNodes() {}
}
