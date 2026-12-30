package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.KeptOnTime;
import com.beyondthecosmos.space.Orbit;
import com.beyondthecosmos.space.TimeWarp;
import java.util.Locale;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The burn that leaves an orbit, kept on time as it comes near. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NodeLapGameTests {
    private static final double LAP = 38_740, AHEAD = 22_471, BEFORE = 30;
    private static final int LOW_ORBIT_MOST = 4;

    @GameTest(template = "empty", batch = "node_laps")
    public static void a_burn_kept_on_time_keeps_to_its_lap(GameTestHelper helper) {
        double lap = LAP, still = 20 * KeptOnTime.STILL;
        must(helper, Double.isNaN(KeptOnTime.moment(0, still - 1, still - 1, lap, passingAt(1_000, lap))), "Within its last minute a node is left as it stands");
        must(helper, Double.isNaN(KeptOnTime.moment(0, 5_000, 5_000, lap, passingAt(5_009, lap))), "A node is not moved for less than half a second");
        double window = 5 * lap, far = KeptOnTime.moment(0, window + 0.6 * lap, window, lap, passingAt(window + 100, lap));
        must(helper, Math.abs(far - (window + 100)) < 1, "More than a lap off, a node goes to the lap nearest the moment planned: " + far + ", not " + (window + 100));
        double node = 3_140, forty = lap * 40 / 360;
        double on = KeptOnTime.moment(0, node, node, lap, passingAt(node - forty, lap));
        must(helper, Math.abs(on - (node - forty + lap)) < 1, "The craft put on past the place, the burn goes a lap on: " + on + ", not " + (node - forty + lap));
        double back = KeptOnTime.moment(0, node, node, lap, passingAt(node + forty, lap));
        must(helper, Math.abs(back - (node + forty)) < 1, "The craft put back, the burn comes later on the same lap: " + back + ", not " + (node + forty));
        double line = KeptOnTime.moment(0, still + 10, still + 10, lap, passingAt(still - 10, lap));
        must(helper, Double.isNaN(line) || Math.abs(line - (still + 10)) < still,
                "Standing just over a minute off and read just under it, a node keeps to its lap: moved " + Math.round(line - still - 10) + " ticks");
        double own = 0.3 * lap, half = KeptOnTime.moment(0, own, own + 0.5 * lap + 100, lap, passingAt(own, lap));
        must(helper, Double.isNaN(half) || Math.abs(half - own) < still,
                "On the coming lap a node keeps to its lap, though the moment planned is half a lap off: moved " + Math.round(half - own) + " ticks");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "node_laps")
    public static void a_burn_kept_on_time_is_never_moved_a_lap_as_a_warp_to_it_comes_down(GameTestHelper helper) {
        Race warped = race(400, true), waited = race(100, false);
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: node laps: warped to the burn %d times (100x-50x-10x-5x): read under its last minute while it stood over it in %d, "
                + "moved a lap in %d, the warp back up to 100x in %d, the burn within %.0f ticks of the passage otherwise; waited out at normal speed %d times: read under it in %d, "
                + "moved a lap in %d, the burn within %.0f ticks", warped.runs, warped.under, warped.laps, warped.upAgain, warped.off, waited.runs, waited.under, waited.laps, waited.off));
        must(helper, warped.under > 0 && waited.under > 0, "The readings must now and then come under the node's last minute while it stands over it, or this tries nothing: "
                + warped.under + " and " + waited.under);
        must(helper, warped.laps == 0, "As a warp to it comes down, a node kept on time must never be moved a lap: it was in " + warped.laps + " of " + warped.runs + " runs (" + warped.first + ")");
        must(helper, warped.upAgain == 0, "Once down to 10x, a warp to a node must not go back up to 100x: it did in " + warped.upAgain + " of " + warped.runs + " runs");
        must(helper, waited.laps == 0, "Waited out, a node kept on time must never be moved a lap: it was in " + waited.laps + " of " + waited.runs + " runs (" + waited.first + ")");
        must(helper, warped.off < 200 && waited.off < 200, "The burn must stay where the craft passes the place: " + Math.round(Math.max(warped.off, waited.off)) + " ticks off");
        helper.succeed();
    }

    private record Race(int runs, int under, int laps, int upAgain, double off, String first) {}

    private static Race race(int runs, boolean warp) {
        double seconds = LAP / 20, radius = 600_000, mu = 4 * Math.PI * Math.PI * radius * radius * radius / (seconds * seconds);
        Orbit truth = Orbit.of(mu, new Vec3(radius, 0, 0), new Vec3(0, 0, -Math.sqrt(mu / radius) * 1.001));
        double lap = 20 * truth.period(), still = 20 * KeptOnTime.STILL;
        Vec3 place = truth.at(2.0).normalize();
        double passage = 20 * truth.timeTo(2.0) + 3 * lap;
        int under = 0, laps = 0, upAgain = 0;
        double off = 0;
        String first = "";
        for (int run = 0; run < runs; run++) {
            var random = new Random(warp ? run : 1_000 + run);
            double now = passage - (warp ? AHEAD : 3 * still) - 100 * random.nextDouble(), node = passage, until = node - 20 * BEFORE;
            boolean wasUnder = false, slowed = false, wentUp = false;
            double far = 0, farLeft = 0;
            for (int tick = 0; tick < 20_000; tick++) {
                double left = until - now;
                if (left <= TimeWarp.ARRIVE) break;
                int level = warp ? Math.min(TimeWarp.byTarget(left), LOW_ORBIT_MOST) : 0;
                if (warp && level <= 2) slowed = true;
                else if (slowed && level == LOW_ORBIT_MOST) wentUp = true;
                if (far > still) break;
                double rate = TimeWarp.rails(level);
                now += rate;
                Orbit at = truth.after((now + (2 * random.nextDouble() - 1) * rate) / 20);
                Orbit read = Orbit.of(mu, at.at(at.anomaly()), at.velocityAt(at.anomaly()).scale(1 + (2 * random.nextDouble() - 1) * 1.0E-5));
                var passages = KeptOnTime.passages(read, now, place);
                if (node - now >= still && passages.applyAsDouble(node) < now + still) wasUnder = true;
                double moved = KeptOnTime.moment(now, node, passage, 20 * read.period(), passages);
                if (Double.isNaN(moved)) continue;
                if (Math.abs(moved - passage) > far) { far = Math.abs(moved - passage); farLeft = (node - now) / 20; }
                node = moved;
                until = node - 20 * BEFORE;
                if (warp && until - now < 2 * TimeWarp.ARRIVE) break;
            }
            if (wasUnder) under++;
            if (wentUp) upAgain++;
            if (far > still) {
                if (laps++ == 0) first = String.format(Locale.ROOT, "run %d: moved %.0f ticks, %.1f s before it", run, far, farLeft);
            } else off = Math.max(off, far);
        }
        return new Race(runs, under, laps, upAgain, off, first);
    }

    private static DoubleUnaryOperator passingAt(double passage, double lap) { return near -> passage + lap * Math.rint((near - passage) / lap); }
    private static void must(GameTestHelper helper, boolean holds, String why) { helper.assertTrue(holds, why); }

    private NodeLapGameTests() {}
}
