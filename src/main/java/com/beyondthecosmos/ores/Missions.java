package com.beyondthecosmos.ores;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** The lost missions' shapes. */
public final class Missions {
    public enum Kind {
        OLD_LANDER("old_lander", 0, 0, 3),
        BURIED_HABITAT("buried_habitat", 2, 0, 7),
        CRUSHED_LANDER("crushed_lander", 1, 0, 5),
        SCORCHED_OBSERVATORY("scorched_observatory", 0, 0, 4),
        FROZEN_LANDER("frozen_lander", 3, 0, 5),
        CLOUD_STATION("cloud_station", 0, 236, 0),
        MINING_RIG("mining_rig", 3, 0, 0),
        METEORITE_CRATER("meteorite_crater", 3, 0, 6),
        VOLCANO_LANDER("volcano_lander", 0, 0, 4),
        CRYOBOT_STATION("cryobot_station", 14, 0, 4),
        FIELD_STATION("field_station", 0, 0, 4),
        VALHALLA_BASE("valhalla_base", 1, 0, 4),
        AIRBAG_LANDER("airbag_lander", 0, 0, 3);

        public final String id;
        public final int sink;
        public final int floatY;
        public final int slope;
        Kind(String id, int sink, int floatY, int slope) { this.id = id; this.sink = sink; this.floatY = floatY; this.slope = slope; }
        public boolean floating() { return floatY != 0; }
        public static Kind of(String id) {
            for (Kind kind : values()) if (kind.id.equals(id)) return kind;
            throw new IllegalArgumentException("no lost mission " + id);
        }
        public Layout layout() { return LAYOUTS.get(this); }
    }

    public static final class Layout {
        public final int width, height, depth;
        private final char[] cells;
        public final Map<Character, String> legend = new HashMap<>();
        Layout(int width, int height, int depth) {
            this.width = width; this.height = height; this.depth = depth;
            cells = new char[width * height * depth];
            Arrays.fill(cells, ' ');
            legend.put('C', "minecraft:chest[facing=north]");
        }
        public char at(int x, int y, int z) {
            if (x < 0 || y < 0 || z < 0 || x >= width || y >= height || z >= depth) return ' ';
            return cells[(y * depth + z) * width + x];
        }
        void set(int x, int y, int z, char c) {
            if (x < 0 || y < 0 || z < 0 || x >= width || y >= height || z >= depth) return;
            cells[(y * depth + z) * width + x] = c;
        }
        Layout key(char c, String state) { legend.put(c, state); return this; }
        void layer(int y, String... rows) {
            for (int z = 0; z < rows.length; z++) for (int x = 0; x < rows[z].length(); x++) {
                char c = rows[z].charAt(x);
                if (c != ' ') set(x, y, z, c);
            }
        }
        void box(int x0, int y0, int z0, int x1, int y1, int z1, char c) {
            for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) set(x, y, z, c);
        }
        void ball(double cx, double cy, double cz, double rx, double ry, double rz, char c, boolean shell) {
            for (int y = 0; y < height; y++) for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
                double d = sq((x - cx) / rx) + sq((y - cy) / ry) + sq((z - cz) / rz);
                if (d > 1) continue;
                if (shell) {
                    double in = sq((x - cx) / Math.max(0.5, rx - 1)) + sq((y - cy) / Math.max(0.5, ry - 1)) + sq((z - cz) / Math.max(0.5, rz - 1));
                    if (in <= 1) continue;
                }
                set(x, y, z, c);
            }
        }
        void cylinder(double cx, double cz, double r, int y0, int y1, char c, boolean shell) {
            for (int y = y0; y <= y1; y++) for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
                double d = Math.sqrt(sq(x - cx) + sq(z - cz));
                if (d > r + 0.3 || (shell && d < r - 0.7)) continue;
                set(x, y, z, c);
            }
        }
        void scatter(char from, char to, double share, int salt) {
            for (int y = 0; y < height; y++) for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++)
                if (at(x, y, z) == from && hash(x, y, z, salt) < share) set(x, y, z, to);
        }
        private static double sq(double v) { return v * v; }
    }

    private static final Map<Kind, Layout> LAYOUTS = new EnumMap<>(Kind.class);
    static { for (Kind kind : Kind.values()) LAYOUTS.put(kind, build(kind)); }

    public static double hash(int x, int y, int z, int salt) {
        long h = x * 73856093L ^ y * 19349663L ^ z * 83492791L ^ salt * 2654435761L;
        h ^= h >>> 13; h *= 0x5bd1e995L; h ^= h >>> 15;
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }

    private static Layout build(Kind kind) {
        return switch (kind) {
            case OLD_LANDER -> oldLander();
            case BURIED_HABITAT -> buriedHabitat();
            case CRUSHED_LANDER -> crushedLander();
            case SCORCHED_OBSERVATORY -> scorchedObservatory();
            case FROZEN_LANDER -> frozenLander();
            case CLOUD_STATION -> cloudStation();
            case MINING_RIG -> miningRig();
            case METEORITE_CRATER -> meteorite();
            case VOLCANO_LANDER -> volcanoLander();
            case CRYOBOT_STATION -> cryobotStation();
            case FIELD_STATION -> fieldStation();
            case VALHALLA_BASE -> valhallaBase();
            case AIRBAG_LANDER -> airbagLander();
        };
    }

    private static Layout meteorite() {
        var l = new Layout(15, 6, 15).key('M', "beyondthecosmos:meteoric_iron").key('R', "minecraft:raw_iron_block")
                .key('K', "minecraft:blackstone").key('T', "minecraft:tuff");
        l.ball(7, 2, 7, 1.8, 1.6, 1.8, 'M', false);
        l.scatter('M', 'R', 0.18, 41);
        l.ball(7, 1, 7, 3.2, 1.6, 3.2, 'T', true);
        l.box(0, 3, 0, 14, 5, 14, ' ');
        l.ball(7, 2, 7, 1.8, 1.6, 1.8, 'M', false);
        l.scatter('T', 'K', 0.4, 42);
        for (int z = 0; z < 15; z++) for (int x = 0; x < 15; x++) for (int y = 3; y < 6; y++) if (l.at(x, y, z) == 'M' && y > 3) l.set(x, y, z, ' ');
        return l;
    }
    public static final int CRATER_RADIUS = 6, CRATER_DEPTH = 3;

    private static Layout oldLander() {
        var l = new Layout(9, 6, 9)
                .key('Y', "minecraft:yellow_concrete").key('G', "minecraft:light_gray_concrete").key('I', "minecraft:iron_block")
                .key('b', "minecraft:iron_bars").key('t', "minecraft:iron_trapdoor[half=bottom]").key('h', "minecraft:iron_trapdoor[half=top]")
                .key('T', "beyondthecosmos:basic_thruster[facing=down]").key('r', "minecraft:lightning_rod[facing=up]")
                .key('e', "minecraft:end_rod[facing=up]").key('w', "minecraft:white_wool").key('R', "minecraft:red_wool")
                .key('d', "minecraft:daylight_detector").key('B', "minecraft:blue_wool");
        l.box(0, 0, 0, 8, 5, 8, '.');
        l.layer(0, "....b....", ".t.....t.", ".........", ".........", ".........", ".........", ".........", ".t.....t.", "...ddd.r.");
        l.layer(1, "....b....", ".b.....b.", ".........", ".........", "....T....", ".........", ".........", ".b.....b.", ".......r.");
        l.layer(2, "....b....", ".b.....b.", "..bYCYb..", "..YIIIY..", "..YIIIY..", "..YIIIY..", "..bYYYb..", ".b.....b.", ".........");
        l.layer(3, "....b....", ".........", "...GGG...", "..GGhGG..", "..GGGGG..", "..GGGGG..", "...GGG...", ".........", ".........");
        l.layer(4, "....bBwR.", ".........", ".........", "..r......", ".........", "......e..", ".........", ".........", ".........");
        l.layer(5, "....bwRw.", ".........", ".........", "..r......", ".........", ".........", ".........", ".........", ".........");
        return l;
    }

    private static Layout buriedHabitat() {
        var l = new Layout(17, 8, 14)
                .key('W', "minecraft:white_concrete").key('F', "minecraft:light_gray_concrete").key('g', "minecraft:glass")
                .key('s', "beyondthecosmos:martian_sand").key('I', "minecraft:iron_block").key('k', "minecraft:black_concrete")
                .key('d', "minecraft:daylight_detector").key('b', "minecraft:iron_bars").key('e', "minecraft:end_rod[facing=up]")
                .key('D', "minecraft:iron_door[half=lower,facing=south]").key('U', "minecraft:iron_door[half=upper,facing=south]")
                .key('1', "minecraft:red_bed[part=foot,facing=north]").key('2', "minecraft:red_bed[part=head,facing=north]")
                .key('c', "minecraft:crafting_table").key('f', "minecraft:furnace[facing=east]").key('L', "minecraft:lantern[hanging=true]")
                .key('a', "minecraft:barrel[facing=up]").key('O', "minecraft:orange_concrete");
        l.ball(5, 1, 5, 5.4, 6.2, 5.4, 'W', true);
        l.ball(5, 1, 5, 4.4, 5.2, 4.4, '.', false);
        l.box(0, 0, 0, 10, 0, 10, ' ');
        l.box(1, 1, 1, 9, 1, 9, 'F');
        for (int z = 0; z < 11; z++) for (int x = 0; x < 11; x++) if (l.at(x, 4, z) == 'W' && (x + z) % 3 != 0) l.set(x, 4, z, 'g');
        l.box(4, 2, 10, 6, 4, 12, 'W');
        l.box(5, 2, 9, 5, 3, 12, '.');
        l.set(5, 2, 12, 'D'); l.set(5, 3, 12, 'U');
        l.box(4, 1, 10, 6, 1, 12, 'F');
        l.set(3, 2, 3, '2'); l.set(3, 2, 4, '1'); l.set(7, 2, 3, '2'); l.set(7, 2, 4, '1');
        l.set(5, 2, 2, 'C'); l.set(6, 2, 2, 'a'); l.set(2, 2, 6, 'c'); l.set(2, 2, 7, 'f'); l.set(5, 6, 5, 'L');
        for (int z = 0; z < 12; z++) for (int x = 0; x < 6; x++) {
            double out = Math.sqrt(Math.pow(x - 5, 2) + Math.pow(z - 5, 2)) - 5.4;
            if (out <= 0) continue;
            double depth = 3.4 - out * 1.3 - (z < 2 || z > 9 ? 1 : 0) + (hash(x, 0, z, 7) - 0.5);
            for (int y = 2; y < 2 + Math.round(depth); y++) if (l.at(x, y, z) == ' ' || l.at(x, y, z) == '.') l.set(x, y, z, 's');
        }
        for (int x : new int[] {12, 14, 16}) { l.set(x, 2, 4, 'k'); l.set(x, 2, 8, 'k'); }
        l.box(12, 3, 5, 16, 3, 7, 'W');
        l.box(12, 3, 4, 16, 3, 4, 'O');
        l.box(13, 4, 5, 16, 4, 7, 'd');
        l.set(12, 4, 6, 'b'); l.set(12, 5, 6, 'b'); l.set(12, 6, 6, 'e');
        for (int z = 3; z <= 9; z++) for (int x = 11; x <= 16; x++) if (l.at(x, 2, z) == ' ') l.set(x, 2, z, 's');
        return l;
    }

    private static Layout crushedLander() {
        var l = new Layout(9, 8, 9)
                .key('I', "minecraft:iron_block").key('K', "minecraft:blackstone").key('X', "minecraft:basalt")
                .key('A', "minecraft:damaged_anvil[facing=north]").key('a', "minecraft:chipped_anvil[facing=east]")
                .key('r', "minecraft:lightning_rod[facing=east]").key('R', "minecraft:lightning_rod[facing=up]")
                .key('c', "minecraft:chain[axis=x]").key('t', "minecraft:iron_trapdoor[half=bottom]");
        l.cylinder(4, 4, 3.6, 0, 1, 'I', true);
        l.cylinder(4, 4, 2.4, 0, 0, 'K', false);
        l.ball(4, 4, 4, 2.9, 2.6, 2.9, 'I', true);
        l.ball(4, 4, 4, 1.9, 1.6, 1.9, '.', false);
        l.set(4, 3, 4, 'C');
        for (int y = 3; y <= 5; y++) { l.set(1, y, 4, '.'); l.set(2, y, 4, 'I'); l.set(1, y, 3, '.'); }
        l.scatter('I', 'K', 0.3, 11);
        l.scatter('I', 'X', 0.12, 12);
        l.set(4, 7, 4, 'R'); l.set(5, 7, 4, 'r'); l.set(6, 7, 4, 'c');
        l.set(7, 1, 2, 'A'); l.set(1, 1, 6, 'a'); l.set(7, 1, 6, 't');
        return l;
    }

    private static Layout scorchedObservatory() {
        var l = new Layout(16, 10, 11)
                .key('S', "minecraft:smooth_stone").key('P', "minecraft:polished_blackstone").key('K', "minecraft:blackstone")
                .key('F', "minecraft:iron_block").key('g', "minecraft:glass").key('G', "minecraft:black_stained_glass")
                .key('T', "minecraft:iron_block").key('d', "minecraft:daylight_detector").key('k', "minecraft:smooth_stone_slab")
                .key('b', "minecraft:iron_bars").key('t', "minecraft:iron_trapdoor[half=bottom]").key('L', "minecraft:lantern[hanging=false]")
                .key('q', "minecraft:polished_blackstone_pressure_plate");
        l.box(0, 0, 0, 10, 9, 10, '.');
        l.ball(5, 3, 5, 4.6, 4.6, 4.6, 'g', true);
        for (int y = 0; y <= 3; y++) for (int z = 0; z < 11; z++) for (int x = 0; x < 11; x++) if (l.at(x, y, z) == 'g') l.set(x, y, z, '.');
        l.scatter('g', '.', 0.55, 23);
        l.scatter('g', 'G', 0.35, 24);
        l.cylinder(5, 5, 4.6, 0, 3, 'S', true);
        l.cylinder(5, 5, 4.2, 0, 0, 'F', false);
        l.scatter('S', 'P', 0.45, 21);
        l.scatter('S', 'K', 0.15, 22);
        l.box(5, 1, 9, 5, 2, 10, '.');
        l.box(5, 1, 5, 5, 3, 5, 'T');
        for (int i = 0; i <= 4; i++) { l.set(5 + i, 4 + i, 5 - i, 'T'); l.set(6 + i, 4 + i, 5 - i, 'T'); }
        l.set(2, 1, 4, 'k'); l.set(2, 1, 5, 'C'); l.set(2, 1, 6, 'k'); l.set(8, 1, 7, 'L');
        for (int z = 2; z <= 8; z++) for (int x = 11; x <= 15; x++) {
            l.set(x, 0, z, 't');
            l.set(x, 1, z, hash(x, 1, z, 25) < 0.45 ? 'q' : 'd');
        }
        l.box(11, 0, 5, 11, 0, 5, 'b');
        return l;
    }

    private static Layout frozenLander() {
        var l = new Layout(7, 10, 7)
                .key('W', "minecraft:white_concrete").key('B', "minecraft:light_blue_concrete").key('I', "minecraft:iron_block")
                .key('i', "minecraft:packed_ice").key('u', "minecraft:blue_ice").key('c', "minecraft:chain[axis=y]")
                .key('b', "minecraft:iron_bars").key('r', "minecraft:lightning_rod[facing=up]").key('e', "minecraft:end_rod[facing=up]")
                .key('t', "minecraft:iron_trapdoor[half=bottom]").key('d', "minecraft:daylight_detector");
        l.set(3, 0, 3, 'I'); l.set(3, 1, 3, 'c'); l.set(3, 2, 3, 'c');
        l.set(3, 3, 3, 'c');
        l.set(1, 3, 1, 't'); l.set(5, 3, 1, 't'); l.set(3, 3, 5, 't');
        l.set(1, 4, 1, 'b'); l.set(5, 4, 1, 'b'); l.set(3, 4, 5, 'b');
        l.box(2, 4, 2, 4, 5, 4, 'W');
        l.box(2, 5, 2, 4, 5, 4, 'B');
        l.set(3, 4, 2, 'C');
        l.set(3, 4, 3, 'c');
        l.box(2, 6, 2, 4, 6, 4, 'd');
        l.set(4, 7, 4, 'r'); l.set(4, 8, 4, 'r'); l.set(2, 7, 2, 'e');
        for (int y = 3; y <= 4; y++) for (int z = 0; z < 7; z++) for (int x = 0; x < 7; x++) {
            if (l.at(x, y, z) != ' ') continue;
            double d = Math.sqrt(Math.pow(x - 3, 2) + Math.pow(z - 3, 2));
            if (d < 3.4 - (y - 3) * 1.4 + (hash(x, y, z, 31) - 0.5)) l.set(x, y, z, hash(x, y, z, 32) < 0.3 ? 'u' : 'i');
        }
        return l;
    }

    private static Layout cloudStation() {
        var l = new Layout(13, 16, 13)
                .key('w', "minecraft:white_wool").key('o', "minecraft:orange_wool").key('I', "minecraft:iron_block")
                .key('P', "minecraft:smooth_stone").key('b', "minecraft:iron_bars").key('c', "minecraft:chain[axis=y]")
                .key('W', "minecraft:white_concrete").key('g', "minecraft:glass_pane").key('L', "minecraft:lantern[hanging=true]")
                .key('a', "minecraft:barrel[facing=up]").key('u', "minecraft:copper_block").key('x', "minecraft:exposed_copper")
                .key('h', "minecraft:hopper[facing=down]").key('k', "minecraft:smooth_stone_slab[type=top]");
        l.ball(6, 12, 6, 6.2, 3.6, 6.2, 'w', true);
        for (int z = 0; z < 13; z++) for (int x = 0; x < 13; x++) if (l.at(x, 12, z) == 'w') l.set(x, 12, z, 'o');
        for (int y = 5; y <= 9; y++) { l.set(2, y, 2, 'c'); l.set(10, y, 2, 'c'); l.set(2, y, 10, 'c'); l.set(10, y, 10, 'c'); }
        l.box(1, 3, 1, 11, 3, 11, 'P');
        for (int i = 1; i <= 11; i++) { l.set(i, 3, 1, 'I'); l.set(i, 3, 11, 'I'); l.set(1, 3, i, 'I'); l.set(11, 3, i, 'I'); }
        for (int i = 1; i <= 11; i++) { l.set(i, 4, 1, 'b'); l.set(i, 4, 11, 'b'); l.set(1, 4, i, 'b'); l.set(11, 4, i, 'b'); }
        l.set(6, 4, 11, '.');
        l.box(3, 4, 3, 7, 6, 7, 'W');
        l.box(4, 4, 4, 6, 6, 6, '.');
        l.box(3, 7, 3, 7, 7, 7, 'I');
        l.set(5, 4, 7, '.'); l.set(5, 5, 7, '.');
        l.set(3, 5, 5, 'g'); l.set(7, 5, 5, 'g'); l.set(5, 5, 3, 'g');
        l.set(4, 4, 4, 'C'); l.set(6, 4, 4, 'a'); l.set(5, 6, 5, 'L');
        l.set(9, 4, 4, 'u'); l.set(9, 5, 4, 'x'); l.set(9, 4, 6, 'u'); l.set(9, 5, 6, 'x'); l.set(9, 4, 8, 'u');
        l.set(6, 2, 6, 'c'); l.set(6, 1, 6, 'c'); l.set(6, 0, 6, 'h');
        return l;
    }

    private static Layout miningRig() {
        var l = new Layout(9, 12, 7)
                .key('W', "minecraft:white_concrete").key('O', "minecraft:orange_concrete").key('I', "minecraft:iron_block")
                .key('b', "minecraft:iron_bars").key('c', "minecraft:chain[axis=y]").key('a', "minecraft:barrel[facing=up]")
                .key('L', "minecraft:lantern[hanging=true]").key('t', "minecraft:iron_trapdoor[half=bottom]").key('g', "minecraft:glass_pane");
        l.set(2, 0, 3, 'I'); l.set(2, 1, 3, 'c'); l.set(2, 2, 3, 'c');
        l.box(0, 3, 0, 8, 3, 6, 't');
        for (int y = 4; y <= 10; y++) {
            int in = (y - 4) / 3;
            l.set(in, y, 1 + in, 'b'); l.set(4 - in, y, 1 + in, 'b'); l.set(in, y, 5 - in, 'b'); l.set(4 - in, y, 5 - in, 'b');
            l.set(2, y, 3, 'c');
        }
        l.box(1, 11, 2, 3, 11, 4, 'I');
        l.box(5, 4, 1, 8, 6, 4, 'W');
        l.box(5, 6, 1, 8, 6, 4, 'O');
        l.box(6, 4, 2, 7, 5, 3, '.');
        l.set(6, 4, 4, '.'); l.set(6, 5, 4, '.');
        l.set(8, 5, 2, 'g');
        l.set(7, 4, 2, 'C'); l.set(6, 5, 2, 'L');
        l.set(5, 4, 5, 'a'); l.set(8, 4, 5, 'a'); l.set(8, 5, 5, 'a');
        return l;
    }

    private static Layout volcanoLander() {
        var l = new Layout(11, 7, 11)
                .key('W', "minecraft:white_concrete").key('G', "minecraft:light_gray_concrete").key('Y', "minecraft:yellow_concrete")
                .key('K', "minecraft:blackstone").key('X', "minecraft:basalt").key('o', "minecraft:orange_terracotta")
                .key('s', "beyondthecosmos:sulphur_regolith").key('b', "minecraft:iron_bars").key('t', "minecraft:iron_trapdoor[half=bottom]")
                .key('d', "minecraft:daylight_detector").key('r', "minecraft:lightning_rod[facing=up]").key('h', "minecraft:hopper[facing=down]")
                .key('c', "minecraft:chain[axis=y]").key('D', "minecraft:brown_terracotta");
        l.box(0, 0, 0, 10, 6, 10, '.');
        l.set(2, 0, 2, 't'); l.set(8, 0, 2, 't'); l.set(5, 0, 8, 't');
        l.set(3, 1, 3, 'b'); l.set(7, 1, 3, 'b'); l.set(5, 1, 7, 'b');
        l.box(3, 2, 3, 7, 2, 7, 'Y');
        l.box(3, 3, 3, 7, 3, 7, 'W');
        l.set(7, 0, 8, 'C');
        l.box(4, 4, 4, 6, 4, 6, 'd');
        l.set(4, 4, 4, 'r'); l.set(4, 5, 4, 'r');
        l.set(8, 3, 5, 'b'); l.set(9, 2, 5, 'b'); l.set(9, 1, 5, 'c'); l.set(9, 0, 5, 'h');
        l.set(0, 0, 8, 'D'); l.set(1, 0, 7, 'D'); l.set(1, 0, 8, 'o'); l.set(1, 0, 9, 'D'); l.set(2, 0, 8, 'D');
        l.scatter('W', 'K', 0.25, 51);
        l.scatter('Y', 'o', 0.2, 52);
        l.scatter('G', 'X', 0.15, 53);
        for (int z = 2; z <= 8; z++) for (int x = 0; x <= 2; x++) {
            double depth = 2.2 - (2 - x) * 0.9 + (hash(x, 0, z, 54) - 0.5) * 0.6;
            for (int y = 0; y < Math.round(depth); y++) if (l.at(x, y, z) == '.') l.set(x, y, z, 's');
        }
        return l;
    }

    private static Layout cryobotStation() {
        var l = new Layout(11, 21, 9)
                .key('W', "minecraft:white_concrete").key('I', "minecraft:iron_block").key('b', "minecraft:iron_bars")
                .key('c', "minecraft:chain[axis=y]").key('R', "minecraft:lightning_rod[facing=down]").key('r', "minecraft:lightning_rod[facing=up]")
                .key('l', "minecraft:ladder[facing=south]").key('d', "minecraft:daylight_detector").key('a', "minecraft:barrel[facing=up]")
                .key('L', "minecraft:lantern[hanging=true]").key('g', "minecraft:glass_pane").key('u', "minecraft:blue_ice");
        l.box(0, 14, 0, 10, 20, 8, '.');
        l.set(8, 0, 4, 'R'); l.set(8, 1, 4, 'I');
        l.box(7, 6, 3, 9, 13, 5, '.');
        for (int y = 2; y <= 17; y++) l.set(8, y, 4, 'c');
        for (int y = 6; y <= 13; y++) l.set(8, y, 3, 'l');
        l.set(7, 6, 4, 'u'); l.set(9, 6, 4, 'u'); l.set(8, 6, 5, 'u');
        for (int y = 14; y <= 17; y++) { l.set(6, y, 4, 'b'); l.set(10, y, 4, 'b'); }
        l.box(6, 18, 4, 10, 18, 4, 'b');
        l.set(8, 18, 4, 'I');
        l.box(0, 14, 1, 4, 16, 5, 'W');
        l.box(1, 14, 2, 3, 15, 4, '.');
        l.set(2, 14, 5, '.'); l.set(2, 15, 5, '.');
        l.set(4, 15, 3, 'g');
        l.box(0, 17, 1, 4, 17, 5, 'd');
        l.set(1, 18, 2, 'r'); l.set(1, 19, 2, 'r');
        l.set(3, 14, 4, 'C'); l.set(1, 14, 2, 'a'); l.set(2, 16, 3, 'L');
        l.set(5, 14, 1, 'a');
        return l;
    }

    private static Layout fieldStation() {
        var l = new Layout(14, 7, 9)
                .key('W', "minecraft:white_concrete").key('G', "minecraft:light_gray_concrete").key('B', "minecraft:blue_concrete")
                .key('b', "minecraft:iron_bars").key('e', "minecraft:end_rod[facing=east]").key('d', "minecraft:daylight_detector")
                .key('g', "minecraft:glass_pane").key('a', "minecraft:barrel[facing=up]").key('c', "minecraft:crafting_table")
                .key('L', "minecraft:lantern[hanging=true]").key('r', "minecraft:lightning_rod[facing=up]");
        l.box(0, 0, 0, 13, 6, 8, '.');
        l.box(0, 0, 1, 4, 2, 5, 'W');
        l.box(1, 0, 2, 3, 1, 4, '.');
        l.box(0, 3, 1, 4, 3, 5, 'G');
        l.box(0, 2, 1, 4, 2, 1, 'B'); l.box(0, 2, 5, 4, 2, 5, 'B');
        l.set(2, 0, 5, '.'); l.set(2, 1, 5, '.');
        l.set(0, 1, 3, 'g'); l.set(4, 1, 3, 'g');
        l.set(1, 0, 4, 'C'); l.set(3, 0, 2, 'a'); l.set(1, 0, 2, 'c'); l.set(2, 2, 3, 'L');
        l.set(3, 4, 2, 'r'); l.set(3, 5, 2, 'r');
        l.set(7, 0, 3, 'b'); l.set(7, 1, 3, 'b'); l.set(10, 0, 3, 'b'); l.set(10, 1, 3, 'b');
        l.box(5, 2, 3, 12, 2, 3, 'b');
        l.set(13, 2, 3, 'e');
        l.set(8, 0, 7, 'b'); l.set(8, 1, 7, 'b');
        l.box(7, 2, 6, 9, 2, 8, 'd');
        l.scatter('W', 'G', 0.15, 61);
        return l;
    }

    private static Layout valhallaBase() {
        var l = new Layout(17, 7, 13)
                .key('W', "minecraft:white_concrete").key('F', "minecraft:gray_concrete").key('g', "minecraft:glass")
                .key('u', "minecraft:copper_block").key('x', "minecraft:exposed_copper").key('S', "minecraft:sea_lantern")
                .key('I', "minecraft:iron_block").key('P', "minecraft:smooth_stone").key('Y', "minecraft:yellow_concrete")
                .key('i', "minecraft:packed_ice").key('r', "minecraft:lightning_rod[facing=up]").key('a', "minecraft:barrel[facing=up]")
                .key('L', "minecraft:lantern[hanging=false]");
        l.box(0, 1, 0, 16, 6, 12, '.');
        for (int x = 0; x <= 8; x++) for (int y = 0; y <= 5; y++) for (int z = 0; z <= 6; z++) {
            double d = Math.sqrt(Math.pow(y - 2.5, 2) + Math.pow(z - 3, 2));
            if (d > 2.5) continue;
            boolean end = x == 0 || x == 8;
            l.set(x, y, z, end || d > 1.5 ? 'W' : '.');
        }
        for (int x = 1; x <= 7; x++) l.set(x, 1, 3, 'F');
        for (int x = 1; x <= 7; x += 2) { l.set(x, 3, 1, 'g'); l.set(x, 3, 5, 'g'); }
        l.set(4, 2, 4, '.'); l.set(4, 3, 4, '.'); l.set(4, 2, 5, '.'); l.set(4, 3, 5, '.');
        l.set(2, 2, 3, 'C'); l.set(6, 2, 3, 'a'); l.set(5, 2, 2, 'L');
        l.set(4, 6, 3, 'r');
        l.set(9, 2, 3, 'I'); l.set(10, 2, 3, 'I');
        l.ball(12.5, 1, 3, 2.4, 2.6, 2.4, 'u', true);
        l.ball(12.5, 1, 3, 1.4, 1.6, 1.4, '.', false);
        l.set(12, 1, 3, 'S'); l.set(13, 1, 3, 'S');
        l.scatter('u', 'x', 0.35, 71);
        l.set(1, 1, 9, 'i'); l.set(1, 2, 9, 'i'); l.set(3, 1, 9, 'i'); l.set(3, 2, 9, 'i');
        for (int z = 6; z <= 12; z++) for (int x = 9; x <= 16; x++) {
            double d = Math.sqrt(Math.pow(x - 12.5, 2) + Math.pow(z - 9, 2));
            if (d <= 3.4) l.set(x, 0, z, (x == 12 || x == 13 || z == 9) && d <= 2.6 ? 'Y' : 'P');
        }
        return l;
    }

    private static Layout airbagLander() {
        var l = new Layout(13, 5, 13)
                .key('G', "minecraft:light_gray_concrete").key('W', "minecraft:white_concrete").key('d', "minecraft:daylight_detector")
                .key('w', "minecraft:white_wool").key('v', "minecraft:light_gray_wool").key('b', "minecraft:iron_bars")
                .key('e', "minecraft:end_rod[facing=up]").key('k', "minecraft:black_concrete");
        l.box(0, 0, 0, 12, 4, 12, '.');
        l.box(5, 0, 5, 7, 0, 7, 'G');
        l.set(6, 1, 6, 'C');
        l.set(6, 1, 7, 'b'); l.set(6, 2, 7, 'b'); l.set(6, 3, 7, 'e');
        l.box(5, 0, 2, 7, 0, 4, 'd');
        l.box(8, 0, 7, 10, 0, 9, 'd');
        l.box(2, 0, 7, 4, 0, 9, 'd');
        for (int[] bag : new int[][] {{3, 4}, {9, 4}, {6, 10}}) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            int x = bag[0] + dx, z = bag[1] + dz;
            if (l.at(x, 0, z) != '.') continue;
            l.set(x, 0, z, hash(x, 0, z, 81) < 0.6 ? 'w' : 'v');
            if (dx == 0 && dz == 0 || hash(x, 1, z, 82) < 0.3) l.set(x, 1, z, hash(x, 1, z, 83) < 0.5 ? 'w' : 'v');
        }
        for (int x : new int[] {10, 12}) for (int z = 0; z <= 2; z++) l.set(x, 0, z, 'k');
        l.box(10, 1, 0, 12, 1, 2, 'W');
        l.box(10, 2, 0, 12, 2, 2, 'd');
        return l;
    }

    public static String key(Kind kind) { return kind.id.toLowerCase(Locale.ROOT); }

    private Missions() {}
}
