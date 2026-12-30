package com.beyondthecosmos.client.space;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The shape of a bolt of lightning, and how it is drawn. */
final class BoltShape {
    interface Sink { void vertex(float x, float y, float z, float red, float green, float blue, float alpha); }
    interface Seen { float through(double x, double y, double z); }

    static final int PIECE = 10;
    private static final double CORE = 0.45;

    static float[] pieces(double ex, double ey, double ez, long seed) {
        Random random = new Random(seed);
        List<float[]> pieces = new ArrayList<>();
        List<double[]> channel = crooked(new double[3], new double[] {ex, ey, ez}, 7, 0.19, random);
        double whole = 0;
        double[] along = new double[channel.size()];
        for (int i = 1; i < channel.size(); i++) { whole += distance(channel.get(i), channel.get(i - 1)); along[i] = whole; }
        for (int i = 1; i < channel.size(); i++) pieces.add(piece(channel.get(i - 1), channel.get(i), 0.5 * (along[i - 1] + along[i]) / whole, 1, 0, i > 1));
        int forks = 5 + random.nextInt(6);
        for (int f = 0; f < forks; f++) {
            int from = 4 + (int) ((channel.size() - 12) * Math.pow(random.nextDouble(), 1.4));
            double[] at = channel.get(from), going = normal(minus(channel.get(Math.min(from + 6, channel.size() - 1)), at));
            double left = whole - along[from], reach = Math.min(left, whole * 0.5) * (0.2 + 0.5 * random.nextDouble());
            fork(pieces, at, slanted(going, 0.35 + 0.5 * random.nextDouble(), random), reach, along[from] / whole, 0.42f, random, 1);
        }
        float[] all = new float[pieces.size() * PIECE];
        for (int i = 0; i < pieces.size(); i++) System.arraycopy(pieces.get(i), 0, all, i * PIECE, PIECE);
        return all;
    }

    private static void fork(List<float[]> pieces, double[] from, double[] way, double reach, double startsAt, float bright, Random random, int depth) {
        if (reach < 12) return;
        List<double[]> path = crooked(from, plus(from, way, reach), reach > 120 ? 5 : 4, 0.22, random);
        for (int i = 1; i < path.size(); i++) {
            float fade = bright * (1 - 0.7f * (i - 1) / path.size());
            pieces.add(piece(path.get(i - 1), path.get(i), startsAt + 0.12 * i / path.size(), fade, 1, i > 1));
        }
        if (depth < 2 && reach > 60 && random.nextDouble() < 0.6) {
            int at = 2 + random.nextInt(path.size() - 4);
            fork(pieces, path.get(at), slanted(way, 0.3 + 0.5 * random.nextDouble(), random), reach * (0.3 + 0.3 * random.nextDouble()), startsAt + 0.06, bright * 0.6f, random, depth + 1);
        }
    }

    private static float[] piece(double[] a, double[] b, double along, float bright, int fork, boolean carries) {
        return new float[] {(float) a[0], (float) a[1], (float) a[2], (float) b[0], (float) b[1], (float) b[2], (float) along, bright, fork, carries ? 1 : 0};
    }

    private static List<double[]> crooked(double[] from, double[] to, int halvings, double share, Random random) {
        List<double[]> points = new ArrayList<>(List.of(from, to));
        for (int level = 0; level < halvings; level++) {
            List<double[]> next = new ArrayList<>(points.size() * 2);
            for (int i = 0; i + 1 < points.size(); i++) {
                double[] a = points.get(i), b = points.get(i + 1), along = minus(b, a);
                double length = length(along);
                double[] aside = {random.nextGaussian(), random.nextGaussian(), random.nextGaussian()};
                if (length > 1.0e-6) aside = plus(aside, along, -dot(aside, along) / (length * length));
                next.add(a);
                next.add(plus(new double[] {0.5 * (a[0] + b[0]), 0.5 * (a[1] + b[1]), 0.5 * (a[2] + b[2])}, aside, length * share * 0.6));
            }
            next.add(points.get(points.size() - 1));
            points = next;
        }
        return points;
    }

    private static double[] slanted(double[] way, double angle, Random random) {
        double[] any = {random.nextGaussian(), random.nextGaussian(), random.nextGaussian()};
        double[] aside = plus(any, way, -dot(any, way));
        if (length(aside) < 1.0e-3) aside = plus(new double[] {0, 1, 0}, way, -way[1]);
        aside = normal(aside);
        return normal(new double[] {way[0] * Math.cos(angle) + aside[0] * Math.sin(angle), way[1] * Math.cos(angle) + aside[1] * Math.sin(angle),
                way[2] * Math.cos(angle) + aside[2] * Math.sin(angle)});
    }

    static boolean draw(float[] pieces, double sx, double sy, double sz, double reached, float channel, float forks, float pixelAngle, double shell,
                        Seen seen, Sink sink) {
        boolean any = false, had = false;
        float seenB = 1;
        for (int i = 0, n = 0; i < pieces.length; i += PIECE, n++) {
            boolean fork = pieces[i + 8] > 0.5f, carries = pieces[i + 9] > 0.5f && i > 0;
            float light = (fork ? forks : channel) * pieces[i + 7];
            if (pieces[i + 6] > reached || light < 0.004f) { had = false; continue; }
            double[] a = {sx + pieces[i], sy + pieces[i + 1], sz + pieces[i + 2]}, b = {sx + pieces[i + 3], sy + pieces[i + 4], sz + pieces[i + 5]};
            float seenA = had && carries ? seenB : seen.through(a[0], a[1], a[2]);
            if (!(had && carries) || n % 3 == 0) seenB = seen.through(b[0], b[1], b[2]);
            had = true;
            if (Math.max(seenA, seenB) * light < 0.004f) continue;
            boolean next = i + PIECE < pieces.length && pieces[i + PIECE + 9] > 0.5f;
            double[] before = carries ? new double[] {sx + pieces[i - PIECE], sy + pieces[i - PIECE + 1], sz + pieces[i - PIECE + 2]} : a;
            double[] after = next ? new double[] {sx + pieces[i + PIECE + 3], sy + pieces[i + PIECE + 4], sz + pieces[i + PIECE + 5]} : b;
            double[] sideA = cross(minus(b, before), a), sideB = cross(minus(after, a), b);
            if (length(sideA) < 1.0e-9 || length(sideB) < 1.0e-9) continue;
            sideA = normal(sideA); sideB = normal(sideB);
            double farA = length(a), farB = length(b);
            float lightA = light * seenA * (float) Math.exp(-farA / 2600), lightB = light * seenB * (float) Math.exp(-farB / 2600);
            double thin = fork ? 0.6 : 1;
            double coreA = Math.max(CORE * thin, farA * pixelAngle * 0.8), coreB = Math.max(CORE * thin, farB * pixelAngle * 0.8);
            double pullA = farA > shell ? shell / farA : 1, pullB = farB > shell ? shell / farB : 1;
            double[] pa = scaled(a, pullA), pb = scaled(b, pullB);
            double bloomA = 1 + 0.4 * Math.min(lightA, 3), bloomB = 1 + 0.4 * Math.min(lightB, 3);
            ribbon(sink, pa, pb, sideA, sideB, -coreA * pullA, coreA * pullA, -coreB * pullB, coreB * pullB, 1f, 0.98f, 1f,
                    Math.min(1, lightA), Math.min(1, lightA), Math.min(1, lightB), Math.min(1, lightB));
            for (int side = -1; side <= 1; side += 2) {
                double nearA = coreA * 3.5 * bloomA * pullA * side, nearB = coreB * 3.5 * bloomB * pullB * side;
                ribbon(sink, pa, pb, sideA, sideB, coreA * pullA * side, nearA, coreB * pullB * side, nearB, 0.72f, 0.8f, 1f,
                        Math.min(1, lightA * 0.55f), 0, Math.min(1, lightB * 0.55f), 0);
                double wideA = coreA * 14 * bloomA * pullA * side, wideB = coreB * 14 * bloomB * pullB * side;
                ribbon(sink, pa, pb, sideA, sideB, 0, wideA, 0, wideB, 0.5f, 0.56f, 1f,
                        Math.min(0.6f, lightA * 0.14f), 0, Math.min(0.6f, lightB * 0.14f), 0);
            }
            any = true;
        }
        return any;
    }

    private static void ribbon(Sink sink, double[] a, double[] b, double[] sideA, double[] sideB, double a0, double a1, double b0, double b1,
                               float red, float green, float blue, float lightA0, float lightA1, float lightB0, float lightB1) {
        corner(sink, a, sideA, a0, red, green, blue, lightA0);
        corner(sink, a, sideA, a1, red, green, blue, lightA1);
        corner(sink, b, sideB, b1, red, green, blue, lightB1);
        corner(sink, b, sideB, b0, red, green, blue, lightB0);
    }
    private static void corner(Sink sink, double[] at, double[] side, double aside, float red, float green, float blue, float light) {
        sink.vertex((float) (at[0] + side[0] * aside), (float) (at[1] + side[1] * aside), (float) (at[2] + side[2] * aside), red, green, blue, light);
    }

    private static double[] minus(double[] a, double[] b) { return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
    private static double[] plus(double[] a, double[] b, double times) { return new double[] {a[0] + b[0] * times, a[1] + b[1] * times, a[2] + b[2] * times}; }
    private static double[] scaled(double[] a, double times) { return new double[] {a[0] * times, a[1] * times, a[2] * times}; }
    private static double[] cross(double[] a, double[] b) { return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    private static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    private static double length(double[] a) { return Math.sqrt(dot(a, a)); }
    private static double distance(double[] a, double[] b) { return length(minus(a, b)); }
    private static double[] normal(double[] a) { double l = length(a); return l < 1.0e-12 ? new double[] {0, 1, 0} : scaled(a, 1 / l); }

    private BoltShape() {}
}
