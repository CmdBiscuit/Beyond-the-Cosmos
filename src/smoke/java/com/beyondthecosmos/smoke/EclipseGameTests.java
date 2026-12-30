package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.power.Sunlight;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.SunDisc;
import java.util.Locale;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** How much of the Sun shows past a world before it. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EclipseGameTests {
    private static final String BATCH = "power";

    private static double before(double apart, double wide, double sunWide) {
        double t = Math.clamp((apart - (wide - sunWide)) / (2 * sunWide), 0, 1);
        return t * t * (3 - 2 * t);
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void a_world_wider_than_the_sun_hides_it_as_before(GameTestHelper helper) {
        int compared = 0;
        for (double sunWide : new double[] {0.0005, 0.0049, 0.026, 0.3, 0.92}) {
            for (double times : new double[] {1, 1.000001, 1.3, 3, 40}) {
                double wide = Math.min(Math.PI / 2, sunWide * times);
                if (wide < sunWide) continue;
                for (int i = 0; i <= 400; i++) {
                    double apart = (wide + sunWide) * 1.1 * i / 400;
                    double now = SunDisc.shown(apart, wide, sunWide), was = before(apart, wide, sunWide);
                    helper.assertTrue(now == was, String.format(Locale.ROOT, "A world wider than the Sun must hide it as before: %.17g against %.17g (apart %.6g, it %.6g wide, the Sun %.6g)",
                            now, was, apart, wide, sunWide));
                    compared++;
                }
            }
        }
        System.out.println("COSMOS_TEST: eclipse: a world wider than the Sun: " + compared + " places, each as before to the last bit");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void a_world_narrower_than_the_sun_hides_only_its_share(GameTestHelper helper) {
        double sunWide = 0.026;
        StringBuilder said = new StringBuilder();
        for (double times : new double[] {0.0001, 0.01, 0.0857, 0.13, 0.5, 0.775, 0.999}) {
            double wide = sunWide * times, share = times * times;
            double middle = SunDisc.shown(0, wide, sunWide), inside = SunDisc.shown(sunWide - wide, wide, sunWide);
            double touching = SunDisc.shown(sunWide + wide, wide, sunWide), past = SunDisc.shown(sunWide + wide + 0.1 * sunWide, wide, sunWide);
            helper.assertTrue(Math.abs(middle - (1 - share)) < 1.0E-12, "Dead in the middle a world " + times + " of the Sun's width must hide its share " + share + ": " + (1 - middle));
            helper.assertTrue(Math.abs(inside - (1 - share)) < 1.0E-12, "Wholly before the Sun a world " + times + " of its width must hide its share " + share + ": " + (1 - inside));
            helper.assertTrue(touching == 1 && past == 1, "A world only touching the Sun's edge, or past it, must hide none of it: " + touching + ", " + past);
            double last = -1;
            for (int i = 0; i <= 400; i++) {
                double apart = (sunWide + wide) * 1.2 * i / 400, now = SunDisc.shown(apart, wide, sunWide);
                helper.assertTrue(now >= 1 - share - 1.0E-12 && now <= 1, "A world " + times + " of the Sun's width must hide between none and its share: " + (1 - now) + " at " + apart);
                helper.assertTrue(now >= last - 1.0E-15, "Further from the Sun's middle a world must hide no more of it: " + now + " after " + last + " at " + apart);
                last = now;
            }
            said.append(String.format(Locale.ROOT, "%.4f wide: %.6f shows dead in the middle (%.2f%% hidden, as it was %.2f%%); ", times, middle, 100 * (1 - middle),
                    100 * (1 - before(0, wide, sunWide))));
        }
        for (int i = 0; i <= 200; i++) {
            double apart = 2 * sunWide * 1.1 * i / 200;
            double narrower = SunDisc.shown(apart, sunWide * (1 - 1.0E-9), sunWide), wider = SunDisc.shown(apart, sunWide, sunWide);
            helper.assertTrue(Math.abs(narrower - wider) < 1.0E-6, "A world just narrower than the Sun must hide it as one just as wide: " + narrower + " against " + wider + " at " + apart);
        }
        System.out.println("COSMOS_TEST: eclipse: a world narrower than the Sun: " + said);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void worlds_on_the_sun_take_only_their_share_in_the_solar_system(GameTestHelper helper) {
        double time = helper.getLevel().getGameTime(), au = CelestialBodies.sunDistance();
        Vec3 sun = CelestialBodies.sunPosition(time);
        StringBuilder said = new StringBuilder();
        String[] names = {"Mercury from Earth's distance", "Mercury from Jupiter's distance", "Venus from Earth's distance", "Mars from Jupiter's distance"};
        CelestialBody[] planets = {CelestialBodies.MERCURY, CelestialBodies.MERCURY, CelestialBodies.VENUS, CelestialBodies.MARS};
        double[] out = {1, 5.2, 1, 5.2};
        int judged = 0;
        for (int i = 0; i < planets.length; i++) {
            String seen = onTheSun(helper, names[i], planets[i], out[i] * au - planets[i].center(time).distanceTo(sun), time, sun);
            said.append(seen == null ? names[i] + ": another world before the Sun from every place tried, not judged" : seen).append("; ");
            if (seen != null) judged++;
        }
        helper.assertTrue(judged >= 3, "At least three of the planets' looks must have been judged: " + said);
        long month = CelestialBodies.moonMonth();
        String moon = null;
        double behindMoon = 1_200_000 * CelestialBody.KSP_SCALE;
        for (int eighth = 0; eighth < 8 && moon == null; eighth++) {
            int at = eighth;
            moon = CelestialBodies.atMoonShift(month * at / 8.0, () -> onTheSun(helper, String.format(Locale.ROOT, "the Moon from %,.0f blocks behind it (moved on %d/8 of its month)", behindMoon, at),
                    CelestialBodies.MOON, behindMoon, time, sun));
        }
        helper.assertTrue(moon != null, "From behind the Moon, at one eighth of its month at least, no other world must stand before the Sun: " + said);
        said.append(moon).append("; ");
        Vec3 earth = CelestialBodies.EARTH.center(time), back = earth.add(earth.subtract(sun).normalize().scale(2.2 * CelestialBodies.EARTH.halfSize()));
        double behindEarth = Sunlight.eclipse(null, back, sun.subtract(back).normalize(), back.distanceTo(sun), CelestialBodies.sunHalfSize(), time);
        said.append(String.format(Locale.ROOT, "behind Earth %.5f", behindEarth));
        helper.assertTrue(behindEarth == 0, "Behind Earth, wider than the Sun, none of it must show: " + behindEarth);
        System.out.println("COSMOS_TEST: eclipse: in the Solar System at tick " + (long) time + ": " + said);
        helper.succeed();
    }

    private static String onTheSun(GameTestHelper helper, String name, CelestialBody body, double behind, double time, Vec3 sun) {
        Vec3 middle = body.center(time), way = middle.subtract(sun).normalize();
        Vec3 from = null;
        for (double scale : new double[] {1, 1.05, 0.95, 1.1, 0.9}) {
            Vec3 o = middle.add(way.scale(behind * scale));
            if (othersBefore(o, body, sun, time) == 0) { from = o; break; }
        }
        if (from == null) return null;
        double sunAway = from.distanceTo(sun), sunWide = Math.asin(Math.min(1, CelestialBodies.sunHalfSize() / sunAway));
        double wide = Math.asin(Math.min(1, body.halfSize() / from.distanceTo(middle)));
        helper.assertTrue(wide < sunWide, name + ": the world must look narrower than the Sun from there: " + wide + " against " + sunWide);
        double share = (wide / sunWide) * (wide / sunWide);
        double shows = Sunlight.eclipse(null, from, sun.subtract(from).normalize(), sunAway, CelestialBodies.sunHalfSize(), time);
        helper.assertTrue(Math.abs(shows - (1 - share)) < 1.0E-6, name + ": all but the world's own share of the Sun's disc (" + share + ") must show: " + shows);
        return String.format(Locale.ROOT, "%s: %.5f shows (its disc %.5f of the Sun's; the plain sum leaves %.4f)", name, shows, share,
                before(Math.acos(Math.clamp(middle.subtract(from).normalize().dot(sun.subtract(from).normalize()), -1, 1)), wide, sunWide));
    }

    private static int othersBefore(Vec3 from, CelestialBody but, Vec3 sun, double time) {
        double sunAway = from.distanceTo(sun), sunWide = Math.asin(Math.min(1, CelestialBodies.sunHalfSize() / sunAway));
        Vec3 toSun = sun.subtract(from).normalize();
        int found = 0;
        for (CelestialBody body : CelestialBodies.ALL) {
            if (body == but) continue;
            Vec3 way = body.center(time).subtract(from);
            double away = way.length();
            if (away < 1.0E-6 || away >= sunAway) continue;
            double apart = Math.acos(Math.clamp(way.scale(1 / away).dot(toSun), -1, 1)), wide = Math.asin(Math.min(1, body.halfSize() / away));
            if (apart < wide + sunWide) found++;
        }
        return found;
    }

    private EclipseGameTests() {}
}
