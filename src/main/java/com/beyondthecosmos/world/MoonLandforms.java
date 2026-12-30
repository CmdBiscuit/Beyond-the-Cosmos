package com.beyondthecosmos.world;

/** The Moon's landforms on its body-space latitude and longitude. */
public final class MoonLandforms {
    public enum Region { HIGHLANDS, MARIA, MOUNTAINS, RAYED_HIGHLANDS, RAYED_MARIA, POLAR_ICE }

    public record Field(double height, Region region, double lat, double lon, double craters, double mare, double ridges,
                        double domes, double ice, double tone, double titanium, double ray, double rim, double mafic) {}

    public static final double DATUM = 76;
    public static final double HALF_SIZE = 240, SURFACE_SCALE = 25.6;
    public static final double BLOCKS_PER_DEGREE = 2 * HALF_SIZE * SURFACE_SCALE / 90;
    private static final double KM_PER_DEGREE = 30.32;
    static final double LOCAL = 9, BROAD = 6.5;
    private static final double LOWEST = -84;

    private static final Spot[] BASINS = spots(new double[][] {
            {33.0, -16.5, 19.0, 16, 8, 0.6, 0, 0.9},
            {26.5, 18.5, 12.5, 16, 16, 0, 0, 0.7},
            {17.0, 59.0, 11.5, 24, 22, 0, 0, 0.45},
            {-15.5, 34.5, 14.5, 10, 18, 0.62, 0, 0.55},
            {-24.0, -39.0, 9.5, 14, 14, 0, 0, 0.65},
            {-19.4, -92.8, 15.5, 20, 30, 0.66, 0.51, 0.3},
            {-1.5, 87.0, 7.0, 16, 14, 0, 0, 0.65},
            {26.0, 147.0, 7.5, 22, 20, 0.5, 0, 0.45},
            {2.6, -129.2, 9.4, 22, 22, 0.55, 0, 0.45},
            {-4.0, -157.4, 7.2, 20, 20, 0.48, 0, 0.45},
            {-36.1, -151.8, 8.9, 20, 20, 0.5, 0, 0.5},
            {5.7, 140.9, 5.2, 22, 18, 0.45, 0, 0.4},
            {51.3, -122.6, 8.7, 16, 14, 0, 0, 0.6},
            {58.7, -146.1, 5.7, 18, 14, 0.5, 0, 0.5},
            {-75.0, 132.4, 5.1, 24, 18, 0.5, 0, 0.35},
            {-57.9, 135.8, 5.2, 20, 16, 0.5, 0, 0.5},
            {-56.7, 163.6, 5.1, 18, 16, 0.5, 0, 0.5},
            {18.4, 175.0, 5.2, 16, 14, 0.5, 0, 0.5},
            {32.6, -95.3, 5.1, 16, 14, 0, 0, 0.5},
            {57.0, 82.0, 7.5, 18, 16, 0.55, 0, 0.6},
            {-33.7, 163.5, 9.0, 12, 10, 0, 0, 0.75},
            {-45.0, 94.0, 14.0, 10, 8, 0, 0, 0.8},
            {-4.0, 52.0, 10.0, 8, 8, 0, 0, 0.85},
            {8.0, 30.0, 12.0, 6, 6, 0, 0, 0.9},
            {-21.0, -15.0, 11.0, 6, 6, 0, 0, 0.9},
    }, 2.2);
    private static final int IMBRIUM = 0, SERENITATIS = 1, CRISIUM = 2, NECTARIS = 3, HUMORUM = 4;
    private static final Spot SOUTH_POLE_AITKEN = spots(new double[][] {{-53.0, -169.0, 41.0}}, 1.25)[0];
    private static final Spot FAR_SIDE_HIGHLANDS = spots(new double[][] {{6.0, -158.0, 48.0}}, 1)[0];

    private static final double[][] MARIA = {
            {33.0, -16.5, 18.0, 16.5, 0, -16, 0.15, 0.45},
            {23.5, -27.0, 8.0, 5.5, 0, -14, 0.5, 0},
            {26.0, 0.8, 3.6, 3.0, 0, -14, -0.1, 0},
            {44.6, -31.0, 3.8, 3.5, 0, -14, 0.1, 0},
            {22.0, -48.0, 13.0, 15.5, 10, -10, 0.45, 0},
            {5.0, -43.0, 10.0, 8.0, 0, -9, 0.35, 0},
            {36.0, -50.0, 9.0, 8.0, 0, -10, 0.3, 0},
            {20.0, -65.0, 7.0, 14.0, 0, -10, 0.4, 0},
            {44.0, -60.0, 10.0, 7.0, 0, -10, 0.25, 0},
            {-2.5, -57.0, 6.0, 6.0, 0, -9, 0.3, 0},
            {51.0, -50.0, 8.0, 4.0, 15, -10, 0.05, 0},
            {7.5, -30.0, 8.0, 5.5, 0, -8, 0.1, 0},
            {-10.0, -22.5, 5.5, 5.0, 0, -8, 0.2, 0},
            {-19.0, -14.0, 9.0, 7.0, 0, -10, 0, 0},
            {-26.0, -21.5, 5.0, 4.0, 0, -10, 0, 0},
            {-32.0, -28.0, 3.5, 2.0, 10, -9, -0.1, 0},
            {-24.4, -38.6, 6.2, 6.2, 0, -18, 0.1, 0},
            {28.0, 17.5, 10.6, 10.2, 0, -18, -0.35, 0},
            {37.0, 29.0, 5.5, 3.5, 20, -11, -0.1, 0},
            {45.0, 27.0, 2.5, 2.2, 0, -10, 0, 0},
            {10.0, 26.0, 8.0, 7.5, 0, -12, 0.9, 0},
            {5.0, 37.0, 7.5, 6.0, 0, -12, 0.85, 0},
            {17.0, 33.0, 4.5, 3.5, 0, -12, 0.6, 0},
            {-3.0, 24.5, 4.0, 3.0, 0, -12, 0.6, 0},
            {-15.2, 35.5, 5.4, 5.6, 0, -14, -0.1, 0},
            {-21.0, 33.5, 2.4, 2.0, 0, -13, 0, 0},
            {-3.0, 51.0, 5.5, 5.0, 0, -10, 0.1, 0},
            {-10.0, 53.0, 5.5, 6.0, 0, -10, 0.1, 0},
            {-15.0, 48.5, 4.0, 4.0, 0, -10, 0, 0},
            {17.0, 59.0, 9.8, 8.0, 0, -26, 0.2, 0},
            {22.6, 67.7, 1.5, 1.2, 0, -10, 0, 0},
            {6.8, 68.4, 3.0, 2.0, 0, -9, 0, 0},
            {1.1, 65.1, 2.2, 2.0, 0, -9, 0, 0},
            {13.3, 3.6, 4.2, 3.6, 0, -8, -0.1, 0},
            {2.4, 1.7, 4.5, 3.2, 0, -6, 0, 0},
            {11.0, -8.5, 3.5, 2.5, 0, -7, 0, 0},
            {1.3, 87.5, 5.6, 5.6, 0, -20, 0.2, 0},
            {13.3, 86.1, 5.0, 4.0, 0, -10, 0, 0},
            {-39.0, 93.0, 9.0, 8.0, 0, -14, 0.1, 0},
            {56.8, 81.5, 3.5, 3.2, 0, -16, 0, 0},
            {-19.4, -92.8, 4.6, 4.6, 0, -18, 0.1, 0},
            {-15.0, -87.0, 3.5, 1.6, 60, -10, 0, 0},
            {-23.0, -86.0, 3.0, 1.5, -60, -10, 0, 0},
            {-10.0, -84.0, 2.5, 1.3, 70, -10, 0, 0},
            {27.3, 147.9, 3.6, 3.0, 20, -22, 0.4, 0},
            {-33.7, 163.5, 3.5, 3.0, 0, -26, 0.3, 0},
            {-36.0, -152.0, 3.5, 3.0, 0, -28, 0.2, 0},
    };
    private static final double[] PATCHY = new double[MARIA.length];
    static {
        PATCHY[31] = 0.6; PATCHY[37] = 0.5; PATCHY[38] = 0.75; PATCHY[45] = 0.6;
    }
    private static final Spot[] MARE_SPOTS;
    static {
        double[][] places = new double[MARIA.length][];
        for (int i = 0; i < MARIA.length; i++) places[i] = new double[] {MARIA[i][0], MARIA[i][1], Math.max(MARIA[i][2], MARIA[i][3])};
        MARE_SPOTS = spots(places, 1.6);
    }
    private static final int SERENITATIS_MARE = 17;
    private static final double[][] FRIGORIS = {{52.0, -42.0}, {55.0, -28.0}, {56.5, -12.0}, {56.0, 4.0}, {57.5, 18.0}, {59.0, 32.0}, {60.0, 42.0}};
    private static final double FRIGORIS_WIDTH = 3.4;

    private static final double[][][] RANGES = {
            {{14.6, -12.0}, {16.8, -7.0}, {19.2, -3.5}, {21.5, 0.0}, {24.0, 2.2}, {26.6, 4.2}},
            {{34.0, 7.5}, {37.5, 9.5}, {41.0, 9.5}, {43.5, 8.0}},
            {{43.0, -4.5}, {45.5, -1.0}, {47.5, 2.0}, {49.5, 5.0}},
            {{14.0, -31.0}, {14.8, -26.0}, {15.0, -21.0}, {14.6, -17.0}},
            {{44.83, -25.74}, {47.32, -27.74}, {48.3, -31.5}, {47.32, -35.26}, {44.83, -37.26}, {42.0, -36.57}, {40.29, -33.97}},
            {{16.0, 8.0}, {18.5, 11.0}, {19.5, 14.5}, {19.0, 17.5}},
            {{24.0, 34.0}, {27.0, 37.0}, {30.0, 40.0}},
            {{-9.0, 41.0}, {-12.0, 41.3}, {-15.5, 41.0}, {-18.5, 41.5}},
            {{-5.0, -28.5}, {-8.0, -28.0}, {-10.0, -27.0}},
    };
    private static final double[][] RANGE_SHAPE = {
            {1.6, 46, 1}, {1.5, 42, 1}, {2.0, 30, -1}, {1.1, 24, 1}, {1.2, 24, 1}, {1.3, 22, 1}, {2.0, 20, 0}, {1.0, 18, -1}, {0.6, 12, 0}};
    private static final Spot[] MASSIFS = spots(new double[][] {
            {45.7, -8.9, 0.6, 22, 0}, {40.6, -1.1, 0.55, 20, 0}, {48.3, -20.0, 1.0, 16, 0}, {47.1, -13.5, 1.3, 14, 0},
            {35.2, -5.0, 0.8, 12, 0}, {25.3, -4.6, 1.4, 12, 0}, {27.8, -25.5, 0.4, 10, 0}, {19.9, -2.9, 0.9, 18, 0},
            {26.5, 4.7, 0.8, 16, 0}, {21.7, 0.4, 0.7, 12, 0}, {-84.6, 31.0, 2.2, 46, 0}, {-86.0, 2.0, 1.4, 36, 0},
            {29.1, -54.2, 1.0, 10, 0}, {27.0, -41.0, 0.9, 10, 0}, {36.6, -40.7, 0.33, 14, 1}, {36.1, -39.5, 0.4, 12, 1},
            {40.8, -58.1, 1.2, 9, 1},
    }, 1);
    private static final Spot MARIUS_HILLS = spots(new double[][] {{13.3, -55.6, 2.6}}, 1)[0];

    private static final double[][] CRATERS = {
            {-43.31, -11.36, 85, 1.0, 1.0, 34, 0, 1}, {9.62, -20.08, 93, 0.95, 0.85, 17, 0, 1},
            {8.12, -38.01, 31, 1.0, 0.75, 20, 0, 1}, {23.73, -47.49, 40, 1.0, 0.8, 14, 0, 1},
            {16.1, 46.8, 28, 1.0, 0.7, 20, 0, 0}, {73.4, -10.1, 50, 0.95, 0.6, 14, 0, 1},
            {61.8, 50.3, 31, 0.95, 0.5, 14, 0, 1}, {8.4, -77.6, 43, 1.0, 0.65, 15, 0, 1},
            {-24.5, -63.7, 19, 1.0, 0.55, 18, 0, 0}, {-2.0, 47.0, 13, 1.0, 0.6, 34, 0, 0},
            {-31.8, 51.6, 8, 1.0, 0.5, 28, 0, 0}, {-33.5, 59.0, 11, 1.0, 0.5, 26, 0, 0},
            {35.9, 102.8, 22, 1.0, 0.85, 26, 0, 0}, {22.4, -163.1, 71, 1.0, 0.75, 14, 0, 1},
            {18.4, -113.5, 64, 0.95, 0.6, 12, 0, 1}, {-5.0, 123.1, 30, 1.0, 0.6, 16, 0, 1},
            {-10.3, -164.5, 49, 0.95, 0.5, 12, 0, 1}, {-61.4, -50.3, 64, 0.95, 0.4, 10, 0, 1},
            {2.8, 17.3, 18, 0.95, 0.4, 10, 0, 0}, {31.8, -67.7, 20, 0.95, 0.4, 9, 0, 0},
            {20.5, -20.6, 20, 0.95, 0.4, 9, 0, 0}, {-19.9, 57.1, 33, 1.0, 0.45, 12, 0, 1},
            {-8.9, 61.1, 132, 0.85, 0.3, 6, 0, 1}, {-11.4, 26.4, 100, 0.85, 0.25, 5, 0, 1},
            {33.9, 1.2, 55, 0.9, 0.3, 7, 0, 1}, {30.7, 1.5, 39, 0.9, 0.25, 6, 0, 1},
            {26.7, -13.1, 33, 0.85, 0.2, 6, 0, 1}, {16.3, 16.0, 26, 0.9, 0.3, 7, 0, 0},
            {14.5, 9.1, 39, 0.9, 0.2, 6, 0, 1}, {5.0, 120.5, 76, 0.9, 0.3, 6, 0, 1},
            {-20.7, -22.2, 61, 0.85, 0.15, 5, 0, 1}, {14.47, -11.32, 58, 0.7, 0, 0, 0, 1},
            {-58.4, -14.4, 225, 0.3, 0, 0, 0, 0}, {-50.5, -6.2, 194, 0.2, 0, 0, 0, 0},
            {-49.6, -21.8, 145, 0.3, 0, 0, 0, 1}, {-32.5, -5.2, 256, 0.1, 0, 0, 2, 0},
            {-33.1, 0.7, 128, 0.35, 0, 0, 0, 1}, {-41.1, 6.0, 126, 0.3, 0, 0, 2, 0},
            {-41.8, 14.0, 114, 0.4, 0, 0, 0, 1}, {-44.9, 41.0, 199, 0.15, 0, 0, 0, 0},
            {-9.3, -1.9, 154, 0.3, 0, 0, 2, 0}, {-13.4, -3.2, 108, 0.4, 0, 0, 2, 1},
            {-18.2, -1.9, 96, 0.6, 0, 0, 0, 1}, {-11.2, 4.0, 136, 0.3, 0, 0, 0, 1},
            {-5.1, 5.2, 138, 0.15, 0, 0, 2, 0}, {-25.5, -1.9, 115, 0.3, 0, 0, 0, 0},
            {-28.4, -1.0, 108, 0.25, 0, 0, 0, 0}, {-29.9, -13.5, 106, 0.3, 0, 0, 1, 0},
            {-17.6, -40.1, 110, 0.5, 0, 0, 2, 1}, {-44.4, -55.3, 206, 0.25, 0, 0, 1, 0},
            {-66.5, -69.1, 303, 0.15, 0, 0, 0, 2}, {-5.5, -68.3, 172, 0.3, 0, 0, 1, 2},
            {-3.0, -74.6, 139, 0.3, 0, 0, 1, 0}, {2.2, -67.6, 115, 0.35, 0, 0, 2, 1},
            {51.6, -9.4, 101, 0.5, 0, 0, 1, 0}, {29.7, -4.0, 81, 0.6, 0, 0, 1, 0},
            {50.2, 17.4, 87, 0.7, 0, 0, 0, 1}, {44.3, 16.3, 67, 0.7, 0, 0, 0, 1},
            {31.9, 29.9, 95, 0.4, 0, 0, 2, 0}, {46.7, 44.4, 87, 0.6, 0, 0, 0, 1},
            {46.7, 39.1, 69, 0.6, 0, 0, 0, 1}, {53.6, 57.0, 123, 0.4, 0, 0, 1, 0},
            {27.6, 55.5, 125, 0.4, 0, 0, 0, 1}, {39.2, 60.5, 125, 0.3, 0, 0, 0, 0},
            {63.5, -63.0, 142, 0.6, 0, 0, 0, 1}, {62.0, -42.0, 165, 0.15, 0, 0, 2, 0},
            {-27.2, 80.9, 207, 0.4, 0, 0, 2, 1}, {-25.1, 60.4, 177, 0.5, 0, 0, 0, 1},
            {-16.4, 61.6, 131, 0.2, 0, 0, 0, 0}, {-36.0, 60.6, 135, 0.2, 0, 0, 0, 1},
            {-21.5, 33.2, 124, 0.3, 0, 0, 1, 0}, {-29.7, 32.2, 88, 0.6, 0, 0, 0, 1},
            {-13.2, 24.0, 98, 0.4, 0, 0, 0, 1}, {-18.1, 23.4, 99, 0.3, 0, 0, 0, 0},
            {-70.6, -5.5, 114, 0.5, 0, 0, 0, 1}, {-76.7, -16.9, 78, 0.4, 0, 0, 0, 1},
            {-60.5, -27.5, 110, 0.4, 0, 0, 0, 1}, {-63.6, -21.4, 117, 0.4, 0, 0, 0, 1},
            {-49.6, -60.2, 84, 0.5, 0, 0, 3, 0}, {-52.7, -57.0, 121, 0.3, 0, 0, 0, 0},
            {9.0, 15.4, 90, 0.2, 0, 0, 1, 0}, {35.7, 79.1, 177, 0.3, 0, 0, 2, 1},
            {8.5, 84.6, 137, 0.4, 0, 0, 1, 1},
            {-89.67, 129.78, 21, 0.8, 0, 0, 0, 0}, {-88.5, -87.1, 32, 0.7, 0, 0, 0, 0},
            {-88.1, 44.9, 51, 0.4, 0, 0, 0, 1}, {-87.3, 77.0, 39, 0.4, 0, 0, 0, 0},
            {-87.4, -5.0, 51, 0.3, 0, 0, 0, 0}, {-85.3, -42.1, 98, 0.3, 0, 0, 0, 1},
            {-88.3, -152.0, 33, 0.4, 0, 0, 0, 0}, {-84.4, 85.6, 103, 0.5, 0, 0, 0, 1},
            {-81.9, 48.4, 103, 0.3, 0, 0, 0, 1}, {-85.2, 53.5, 73, 0.3, 0, 0, 0, 1},
            {88.6, 33.0, 73, 0.3, 0, 0, 0, 0}, {86.0, -89.9, 104, 0.3, 0, 0, 0, 0},
            {85.2, -155.4, 177, 0.2, 0, 0, 0, 0}, {82.1, 174.3, 109, 0.4, 0, 0, 0, 1},
            {85.3, 9.8, 94, 0.2, 0, 0, 0, 0}, {89.1, 118.2, 15, 0.6, 0, 0, 0, 0},
            {80.9, 95.3, 104, 0.3, 0, 0, 0, 1},
            {-20.4, 129.1, 185, 0.7, 0, 0, 1, 1}, {-5.9, 179.4, 93, 0.6, 0, 0, 0, 1},
            {-20.2, 149.2, 265, 0.2, 0, 0, 0, 2}, {-38.3, 179.2, 245, 0.2, 0, 0, 1, 0},
            {-44.8, 175.9, 180, 0.2, 0, 0, 1, 0}, {-69.7, -172.0, 143, 0.6, 0, 0, 0, 2},
            {-75.2, -133.6, 190, 0.4, 0, 0, 0, 1}, {-19.3, 122.6, 183, 0.2, 0, 0, 0, 0},
            {-11.9, 104.6, 224, 0.15, 0, 0, 0, 0}, {-17.9, 108.2, 151, 0.25, 0, 0, 0, 1},
            {45.3, 151.4, 219, 0.2, 0, 0, 0, 0}, {50.8, 163.9, 248, 0.25, 0, 0, 0, 0},
            {41.6, -118.1, 214, 0.25, 0, 0, 0, 0}, {18.5, -149.3, 180, 0.3, 0, 0, 0, 0},
            {55.3, 103.8, 162, 0.4, 0, 0, 2, 2}, {61.1, 90.2, 214, 0.25, 0, 0, 0, 0},
            {70.1, 121.2, 212, 0.2, 0, 0, 0, 0}, {-27.0, 172.0, 233, 0.2, 0, 0, 0, 0},
            {-35.0, 147.0, 143, 0.3, 0, 0, 1, 1}, {5.7, -159.0, 43, 0.5, 0, 0, 0, 0},
    };
    private static final int ARISTARCHUS = 3, PROCLUS = 4, MESSIER_A = 9;
    private static final Spot[] CRATER_SPOTS;
    static {
        double[][] places = new double[CRATERS.length][];
        for (int i = 0; i < CRATERS.length; i++) places[i] = new double[] {CRATERS[i][0], CRATERS[i][1], CRATERS[i][2] / 2 / KM_PER_DEGREE};
        CRATER_SPOTS = spots(places, 2.4);
    }
    private static final double[][] LATTICES = {{0.12, 0.6, 0.9, 3.6, 901}, {0.045, 0.62, 0.28, 0.9, 907}, {0.02, 0.55, 0.12, 0.28, 911}};
    private static final int TRIES = 3;
    private static final double SHELL = 0.15;

    private static final double[][][] RILLES = {
            {{24.6, -49.2}, {25.6, -50.0}, {26.4, -50.6}, {27.2, -51.3}, {27.9, -52.3}, {27.7, -53.4}, {27.0, -54.2}, {26.3, -54.9}, {25.6, -55.4}},
            {{24.4, 2.4}, {25.0, 2.9}, {25.6, 3.5}, {26.1, 3.2}, {26.6, 3.0}, {27.3, 2.6}},
            {{48.2, -0.6}, {49.4, 2.6}, {50.6, 6.2}},
            {{6.6, 9.6}, {6.0, 12.0}, {5.4, 15.0}, {4.9, 17.4}},
            {{7.4, 4.5}, {7.8, 6.3}, {8.6, 8.4}},
            {{-9.5, -58.5}, {-15.0, -61.5}, {-19.5, -64.5}},
    };
    private static final double[][] RILLE_SHAPE = {{14, 5, 12, 0}, {4, 3, 5, 0}, {20, 20, 18, 1}, {8, 8, 6, 1}, {4, 3, 5, 0}, {4, 4, 4, 1}};
    private static final double[][] RUPES_RECTA = {{-21.0, -8.5}, {-23.6, -7.2}};
    private static final Spot[] MANTLES = spots(new double[][] {
            {26.0, -51.0, 2.8, 0.6, 16}, {11.0, -8.0, 2.6, 0.45, 0}, {20.0, 10.5, 1.8, 0.35, 0}, {20.2, 30.8, 1.2, 0.4, 0},
            {13.0, -3.8, 1.6, 0.35, 0}, {-12.5, -4.4, 0.25, 0.5, 0}, {-14.2, -2.4, 0.25, 0.5, 0}, {-13.5, -1.8, 0.2, 0.5, 0},
    }, 1.4);
    private static final Spot REINER_GAMMA = spots(new double[][] {{7.5, -59.0, 2.2}}, 1.2)[0];

    private MoonLandforms() {}

    public static double[] direction(double lat, double lon) {
        double a = Math.toRadians(lon), phi = Math.toRadians(lat);
        return new double[] {-Math.cos(phi) * Math.cos(a), Math.sin(phi), Math.cos(phi) * Math.sin(a)};
    }

    private static final class Ground {
        double height, mare, titanium, tone, ray, rim, ridges, domes, ice, mafic;
        boolean massif;
    }

    public static Field at(double x, double y, double z) {
        double lat = Math.toDegrees(Math.asin(clamp(y, -1, 1))), lon = Math.toDegrees(Math.atan2(z, -x));
        double broad = noise(x * 3, y * 3, z * 3, 11), medium = noise(x * 12, y * 12, z * 12, 23), fine = noise(x * 60, y * 60, z * 60, 17);
        var g = new Ground();
        globe(x, y, z, broad, medium, fine, g);
        for (int i = 0; i < BASINS.length; i++) basin(i, x, y, z, medium, g);
        maria(x, y, z, lat, lon, medium, fine, g);
        ranges(x, y, z, lat, lon, g);
        craters(x, y, z, lat, g);
        rays(x, y, z, g);
        rilles(x, y, z, lat, lon, g);
        mantles(x, y, z, g);

        Region region = g.mare > 0.5 ? (g.ray > 0.45 ? Region.RAYED_MARIA : Region.MARIA) : (g.ray > 0.45 ? Region.RAYED_HIGHLANDS : Region.HIGHLANDS);
        if (g.massif) region = Region.MOUNTAINS;
        if (g.ice > 0.5) region = Region.POLAR_ICE;
        double craters = clamp(1 - 0.5 * g.mare, 0, 1);
        return new Field(clamp(g.height, LOWEST - 30, 100), region, lat, lon, craters, clamp(g.mare, 0, 1), clamp(g.ridges, 0, 1),
                clamp(g.domes, 0, 1), g.ice, clamp(g.tone, -1, 1), clamp(g.titanium, -1, 1), clamp(g.ray, 0, 1), clamp(g.rim, 0, 1),
                clamp(g.mafic, 0, 1));
    }

    private static void globe(double x, double y, double z, double broad, double medium, double fine, Ground g) {
        g.height = 2.0 * BROAD * x + (broad - 0.5) * 16 + (medium - 0.5) * 8 + (fine - 0.5) * 3;
        double far = FAR_SIDE_HIGHLANDS.degrees(x, y, z);
        if (far < FAR_SIDE_HIGHLANDS.data[2]) g.height += 5.0 * BROAD * smooth((FAR_SIDE_HIGHLANDS.data[2] - far) / 34);
        double s = SOUTH_POLE_AITKEN.degrees(x, y, z) / SOUTH_POLE_AITKEN.data[2] + (medium - 0.5) * 0.06;
        if (s < 1.25) {
            if (s < 1) g.height -= 6.5 * BROAD * Math.pow(1 - s * s, 0.7);
            g.height += 1.6 * BROAD * bump(s, 1.08, 0.2);
            g.mafic = Math.max(g.mafic, smooth((0.95 - s) / 0.3));
            g.tone -= 0.12 * smooth((0.95 - s) / 0.3);
        }
    }

    private static void basin(int i, double x, double y, double z, double medium, Ground g) {
        Spot b = BASINS[i];
        double d = b.degrees(x, y, z);
        double[] v = b.data;
        if (d > v[2] * 2.2) return;
        double r = d / v[2] + (medium - 0.5) * 0.05;
        if (r < 1) {
            double wall = r < 0.86 ? 1 : terrace((1 - r) / 0.14, 4);
            g.height += (-v[3] - g.height * 0.4) * wall;
        }
        double rugged = smooth((noise(x * 34, y * 34, z * 34, 41 + i) - v[7] * 0.55) / 0.22);
        double rim = bump(r, 1.0, 0.13) * (0.3 + 0.7 * rugged);
        g.height += v[4] * rim + (r > 1 ? v[4] * 0.3 * smooth((2.2 - r) / 1.2) : 0);
        g.rim = Math.max(g.rim, rim);
        if (rim > 0.55 && v[4] >= 14) g.massif = true;
        for (int k = 5; k <= 6; k++) {
            if (v[k] <= 0) continue;
            double ring = bump(r, v[k], 0.07) * (0.35 + 0.65 * smooth((noise(x * 60, y * 60, z * 60, 47 + i + k) - 0.35) / 0.3));
            g.height += v[4] * 0.8 * ring;
            g.rim = Math.max(g.rim, ring);
            if (ring > 0.5 && v[4] >= 14) g.massif = true;
        }
    }

    private static void maria(double x, double y, double z, double lat, double lon, double medium, double fine, Ground g) {
        double warpEast = (noise(x * 7, y * 7, z * 7, 64) - 0.5) * 3.2 + (noise(x * 19, y * 19, z * 19, 65) - 0.5) * 1.3,
                warpNorth = (noise(x * 7, y * 7, z * 7, 66) - 0.5) * 3.2 + (noise(x * 19, y * 19, z * 19, 67) - 0.5) * 1.3;
        double shore = (noise(x * 34, y * 34, z * 34, 62) - 0.5) * 0.22 + (noise(x * 95, y * 95, z * 95, 63) - 0.5) * 0.08;
        double best = 0, level = 0, weight = 0, titanium = 0;
        for (int i = 0; i < MARIA.length; i++) {
            Spot s = MARE_SPOTS[i];
            if (s.x * x + s.y * y + s.z * z < s.cosReach) continue;
            double[] m = MARIA[i], o = s.offsets(x, y, z);
            double push = Math.min(1, Math.max(m[2], m[3]) / 6);
            double oe = o[0] + warpEast * push, on = o[1] + warpNorth * push;
            double turn = Math.toRadians(m[4]), u = oe * Math.cos(turn) + on * Math.sin(turn), w = -oe * Math.sin(turn) + on * Math.cos(turn);
            double e = Math.sqrt(sq(u / m[2]) + sq(w / m[3])) + shore;
            if (PATCHY[i] > 0) e += PATCHY[i] * (0.55 - noise(x * 40, y * 40, z * 40, 67 + i)) * 1.4;
            double flood = smooth((1.06 - e) / 0.1);
            if (flood <= 0) continue;
            best = Math.max(best, flood);
            level += m[5] * flood;
            titanium += (m[6] - m[7] * u / m[2]) * flood;
            weight += flood;
        }
        double[] band = lineOffset(lon, lat, FRIGORIS);
        double across = band[0] + warpNorth * 0.6, width = FRIGORIS_WIDTH * (0.65 + 0.7 * noise(band[1] * 9, 0, 0, 68));
        double frigoris = smooth((1.06 - Math.abs(across) / width - shore) / 0.1) * smooth(Math.min(band[1], 1 - band[1]) / 0.04);
        if (frigoris > 0) {
            best = Math.max(best, frigoris);
            level += -9 * frigoris;
            titanium += -0.2 * frigoris;
            weight += frigoris;
        }
        if (best <= 0) return;
        level /= weight;
        g.height += (level + (fine - 0.5) * 1.5 - g.height) * best * 0.95;
        g.mare = Math.max(g.mare, best);
        g.titanium = titanium / weight + (noise(x * 22, y * 22, z * 22, 69) - 0.5) * 0.7;
        double sr = MARE_SPOTS[SERENITATIS_MARE].degrees(x, y, z) / 10.4;
        if (sr < 1.1) {
            double ring = smooth((sr - 0.72) / 0.12);
            g.titanium += 1.1 * ring;
            g.tone -= 0.1 * ring;
        }
        g.ridges = Math.max(g.ridges, best * 0.75);
        for (int i : new int[] {IMBRIUM, SERENITATIS, CRISIUM, NECTARIS, HUMORUM}) {
            double r = BASINS[i].degrees(x, y, z) / BASINS[i].data[2];
            double ring = bump(r, i == IMBRIUM ? 0.5 : 0.68, 0.035) * smooth((noise(x * 50, y * 50, z * 50, 71 + i) - 0.25) / 0.25);
            g.height += 4 * ring * best;
            g.ridges = Math.max(g.ridges, best * ring);
        }
    }

    private static void ranges(double x, double y, double z, double lat, double lon, Ground g) {
        for (int i = 0; i < RANGES.length; i++) {
            double[] shape = RANGE_SHAPE[i], offset = lineOffset(lon, lat, RANGES[i]);
            double across = offset[0], along = offset[1];
            if (Math.abs(across) > shape[0] * 1.6) continue;
            double width = shape[0] * (shape[2] != 0 && Math.signum(across) == shape[2] ? 0.55 : 1);
            double a = Math.abs(across) / width;
            if (a >= 1) continue;
            double crest = smooth(Math.min(along, 1 - along) / 0.1);
            double peaks = 0.45 + 0.55 * smooth((noise(x * 70, y * 70, z * 70, 81 + i) - 0.3) / 0.35);
            double rise = shape[1] * Math.pow(1 - a, 1.4) * peaks * crest;
            g.height += rise;
            g.mare *= 1 - smooth(rise / 6);
            g.rim = Math.max(g.rim, (1 - a) * crest);
            if (rise > shape[1] * 0.3) g.massif = true;
        }
        for (Spot m : MASSIFS) {
            double d = m.degrees(x, y, z);
            if (d >= m.data[2]) continue;
            double t = 1 - d / m.data[2], rise;
            if (m.data[4] > 0) rise = m.data[3] * smooth(t / 0.8);
            else {
                rise = m.data[3] * Math.pow(t, 1.3) * (0.7 + 0.3 * noise(x * 120, y * 120, z * 120, 85));
                if (rise > m.data[3] * 0.3) g.massif = true;
                g.rim = Math.max(g.rim, t);
            }
            g.height += rise;
            g.mare *= 1 - smooth(rise / 6);
        }
        double hills = MARIUS_HILLS.degrees(x, y, z);
        if (hills < MARIUS_HILLS.data[2]) {
            g.domes = Math.max(g.domes, smooth((MARIUS_HILLS.data[2] - hills) / 1.2));
            g.height += 4 * g.domes;
        }
    }

    private static void craters(double x, double y, double z, double lat, Ground g) {
        double erased = 0;
        for (int i = 0; i < CRATERS.length; i++) {
            Spot c = CRATER_SPOTS[i];
            double d = c.degrees(x, y, z);
            if (d > c.data[2] * 2.4) continue;
            double[] v = CRATERS[i];
            crater(d, c.data[2], v[3], (int) v[6], (int) v[7], v[0], lat, x, y, z, 0, g);
            erased = Math.max(erased, smooth((1.25 - d / c.data[2]) / 0.25) * smooth((v[3] - 0.6) / 0.3));
            if (i == ARISTARCHUS && d < c.data[2] * 1.6) g.tone += 0.45 * smooth((1.6 - d / c.data[2]) / 0.6);
        }
        for (double[] lattice : LATTICES) {
            double cell = lattice[0];
            int seed = (int) lattice[4];
            int ax = (int) Math.floor(x / cell), ay = (int) Math.floor(y / cell), az = (int) Math.floor(z / cell);
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++) for (int t = 0; t < TRIES; t++) {
                int a = ax + i, b = ay + j, e = az + k, s = seed + 16 * t;
                if (hash(a, b, e, s) > lattice[1]) continue;
                double qx = (a + hash(a, b, e, s + 1)) * cell, qy = (b + hash(a, b, e, s + 2)) * cell, qz = (e + hash(a, b, e, s + 3)) * cell;
                double length = Math.sqrt(qx * qx + qy * qy + qz * qz);
                if (Math.abs(length - 1) > cell * SHELL) continue;
                qx /= length; qy /= length; qz /= length;
                double size = hash(a, b, e, s + 4), radius = lattice[2] + (lattice[3] - lattice[2]) * size * size * size;
                double dot = x * qx + y * qy + z * qz;
                if (dot < Math.cos(Math.toRadians(radius * 2.4))) continue;
                double d = Math.toDegrees(Math.acos(Math.min(1, dot)));
                double fresh = hash(a, b, e, s + 5), centreLat = Math.toDegrees(Math.asin(clamp(qy, -1, 1)));
                double bury = Math.max(fresh > 0.78 ? 0 : g.mare * 0.9, erased);
                crater(d, radius, 0.15 + 0.85 * fresh, 0, -1, centreLat, lat, x, y, z, bury, g);
            }
        }
    }

    private static void crater(double d, double radius, double fresh, int floor, int middle, double centreLat, double lat,
                               double x, double y, double z, double bury, Ground g) {
        double r = d / radius, diameter = 2 * radius * KM_PER_DEGREE;
        double depth = (diameter < 15 ? 0.196 * diameter : 1.044 * Math.pow(diameter, 0.301)) * LOCAL;
        double rimHeight = (diameter < 15 ? 0.036 * Math.pow(diameter, 1.014) : 0.236 * Math.pow(diameter, 0.399)) * LOCAL;
        double age = 0.45 + 0.55 * fresh;
        depth = Math.min(depth * age * (1 - bury), Math.max(0, g.height - LOWEST));
        rimHeight *= (0.5 + 0.5 * fresh) * (1 - bury * 0.7);
        if (floor == 3) depth = rimHeight * 0.4;
        double floorShare = clamp(0.12 + diameter / 320, 0.12, 0.62);
        if (r < 1) {
            double t = r < floorShare ? 0 : (r - floorShare) / (1 - floorShare);
            double rise = diameter < 18 ? r * r : terrace(Math.pow(t, 0.8), 2 + (int) Math.min(4, diameter / 35));
            g.height -= depth * (1 - rise);
            if (floor == 0 && r < floorShare && diameter >= 18) g.height += (noise(x * 160, y * 160, z * 160, 87) - 0.5) * depth * 0.08;
        }
        g.height += rimHeight * (bump(r, 1.0, 0.16) + (r > 1 ? 0.35 * smooth((2.3 - r) / 1.3) : 0));
        double rimShare = bump(r, 1.0, 0.13) * (0.4 + 0.6 * fresh) * (1 - bury);
        g.rim = Math.max(g.rim, rimShare);
        if (diameter > 60 && rimShare > 0.6 && fresh > 0.5) g.massif = true;
        if (middle < 0) middle = diameter > 160 ? 2 : diameter > 22 ? 1 : 0;
        if (middle == 1 && r < 0.22) {
            double peak = depth * 0.5 * smooth((0.22 - r) / 0.16) * (0.6 + 0.4 * noise(x * 300, y * 300, z * 300, 89));
            g.height += peak;
            if (peak > depth * 0.2 && depth > 14) g.massif = true;
        }
        if (middle == 2) {
            double ring = bump(r, 0.48, 0.08) * (0.5 + 0.5 * smooth((noise(x * 90, y * 90, z * 90, 91) - 0.3) / 0.3));
            g.height += depth * 0.35 * ring;
            g.rim = Math.max(g.rim, ring * (1 - bury));
            if (ring > 0.5 && depth > 14) g.massif = true;
        }
        if (floor == 1 || floor == 3) {
            double flooded = smooth((floorShare + 0.1 - r) / 0.1);
            g.mare = Math.max(g.mare, flooded);
            g.titanium = Math.max(g.titanium, 0.1 * flooded);
        }
        if (floor == 2 && r < floorShare + 0.1) g.tone += 0.04;
        if (r < 2.0) {
            double young = smooth((fresh - 0.92) / 0.07);
            double blanket = smooth((2.0 - r) / 0.9) * young;
            g.tone += 0.25 * blanket + (r < 1 ? 0.12 * young : 0);
            g.ray = Math.max(g.ray, 0.7 * blanket * (r > 1.0 ? 1 : 0.55));
        }
        double polar = smooth((Math.abs(centreLat) - 80) / 6);
        if (polar > 0 && r < 0.8 && depth > 6) {
            double equatorward = (Math.abs(centreLat) - Math.abs(lat)) / Math.max(radius, 0.01);
            double shadowed = smooth((equatorward - (1 - 2 * polar)) / 0.25 + 0.5);
            g.ice = Math.max(g.ice, smooth((0.8 - r) / 0.1) * shadowed);
        }
    }

    private static void rays(double x, double y, double z, Ground g) {
        for (int i = 0; i < CRATERS.length; i++) {
            double[] v = CRATERS[i];
            if (v[4] <= 0) continue;
            Spot c = CRATER_SPOTS[i];
            double radius = c.data[2], r = c.degreesFar(x, y, z) / radius;
            if (r < 1.2 || r > v[5]) continue;
            double bearing = c.bearing(x, y, z);
            double split = 4 + r * 0.45;
            double streak = Math.max(smooth((noise(Math.cos(bearing) * split, Math.sin(bearing) * split, i * 3.7, 79) - 0.52) / 0.16),
                    0.6 * smooth((noise(Math.cos(bearing) * split * 2.6, Math.sin(bearing) * split * 2.6, i * 5.3, 81) - 0.6) / 0.12));
            double broken = 0.35 + 0.65 * smooth((noise(Math.cos(bearing) * 30, Math.sin(bearing) * 30, r * 0.35, 83) - 0.25) / 0.35);
            double fade = Math.pow(1 - r / v[5], 1.5);
            double halo = 0.75 * smooth((3.6 - r) / 2.4);
            streak = Math.max(streak * broken, halo);
            broken = 1;
            if (i == PROCLUS) fade *= smooth((Math.cos(bearing - Math.PI) - 0.2) / -0.5);
            if (i == MESSIER_A) {
                streak = Math.max(smooth((Math.cos(bearing - Math.PI) - 0.996) / 0.003), smooth((Math.cos(bearing - Math.PI + 0.12) - 0.997) / 0.002));
                broken = 1;
            }
            double ray = v[4] * streak * broken * fade * smooth((r - 1.2) / 0.8);
            g.ray = Math.max(g.ray, ray);
            g.tone += 0.55 * ray;
        }
        double d = REINER_GAMMA.degrees(x, y, z);
        if (d < REINER_GAMMA.data[2] * 1.2) {
            double[] o = REINER_GAMMA.offsets(x, y, z);
            double u = (o[0] * 0.8 + o[1] * 0.6) / 2.2, w = (-o[0] * 0.6 + o[1] * 0.8) / 0.55;
            double body = smooth((1 - Math.sqrt(sq(u) + sq(w * (u > 0 ? 1 : 1 + 2 * u * u)))) / 0.25);
            double lanes = smooth((Math.abs(Math.sin(w * 2.6 + u * 4)) - 0.25) / 0.3);
            double swirl = body * lanes;
            g.ray = Math.max(g.ray, 0.8 * swirl);
            g.tone += 0.5 * swirl;
        }
    }

    private static void rilles(double x, double y, double z, double lat, double lon, Ground g) {
        for (int i = 0; i < RILLES.length; i++) {
            double[] shape = RILLE_SHAPE[i], offset = lineOffset(lon, lat, RILLES[i]);
            double across = Math.abs(offset[0]) * BLOCKS_PER_DEGREE, along = offset[1];
            double half = shape[0] + (shape[1] - shape[0]) * along;
            if (across >= half) continue;
            double ends = smooth(Math.min(along, 1 - along) / 0.05);
            double cut = shape[3] > 0 ? (across < half * 0.7 ? 1 : smooth((half - across) / (half * 0.3))) : smooth(1 - across / half);
            g.height -= shape[2] * cut * ends;
            g.rim = Math.max(g.rim, 0.5 * smooth((across - half * 0.6) / (half * 0.3)) * ends);
        }
        double[] offset = lineOffset(lon, lat, RUPES_RECTA);
        double across = offset[0] * BLOCKS_PER_DEGREE, along = offset[1];
        double height = 8 * smooth(Math.min(along, 1 - along) / 0.12);
        if (across > 0 && across < 400) g.height += height * (1 - smooth(across / 400));
        else if (across <= 0 && across > -6) g.height += height * terrace(1 + across / 6, 3);
    }

    private static void mantles(double x, double y, double z, Ground g) {
        for (Spot m : MANTLES) {
            double d = m.degrees(x, y, z);
            if (d >= m.data[2] * 1.3) continue;
            double t = smooth((m.data[2] * 1.3 - d) / (m.data[2] * 0.6)) * (0.75 + 0.25 * noise(x * 80, y * 80, z * 80, 93));
            if (m.data[4] > 0) {
                double block = smooth((m.data[2] - d) / (m.data[2] * 0.25));
                g.height += (m.data[4] - 2 + g.height * -0.3) * block;
            }
            g.mare = Math.max(g.mare, t);
            g.tone -= m.data[3] * t;
            g.titanium -= 0.4 * t;
        }
    }

    private static double[] lineOffset(double lon, double lat, double[][] line) {
        double cos = Math.cos(Math.toRadians(lat)), total = 0;
        double[] lengths = new double[line.length - 1];
        for (int k = 0; k + 1 < line.length; k++) {
            lengths[k] = Math.hypot(wrap(line[k + 1][1] - line[k][1]) * cos, line[k + 1][0] - line[k][0]);
            total += lengths[k];
        }
        double best = Double.MAX_VALUE, side = 1, along = 0, before = 0;
        for (int k = 0; k + 1 < line.length; k++) {
            double vx = wrap(line[k + 1][1] - line[k][1]) * cos, vy = line[k + 1][0] - line[k][0];
            double px = wrap(lon - line[k][1]) * cos, py = lat - line[k][0];
            double t = clamp((px * vx + py * vy) / (vx * vx + vy * vy), 0, 1);
            double distance = Math.hypot(px - vx * t, py - vy * t);
            if (distance < best) {
                best = distance;
                side = vx * py - vy * px >= 0 ? 1 : -1;
                along = (before + lengths[k] * t) / total;
            }
            before += lengths[k];
        }
        return new double[] {best * side, along};
    }

    private record Spot(double x, double y, double z, double ex, double ez, double nx, double ny, double nz, double cosReach, double[] data) {
        double degrees(double px, double py, double pz) {
            double dot = px * x + py * y + pz * z;
            return dot < cosReach ? 180 : Math.toDegrees(Math.acos(Math.min(1, dot)));
        }
        double degreesFar(double px, double py, double pz) {
            return Math.toDegrees(Math.acos(clamp(px * x + py * y + pz * z, -1, 1)));
        }
        double bearing(double px, double py, double pz) {
            return Math.atan2(px * nx + py * ny + pz * nz, px * ex + pz * ez);
        }
        double[] offsets(double px, double py, double pz) {
            double d = degreesFar(px, py, pz), b = bearing(px, py, pz);
            return new double[] {d * Math.cos(b), d * Math.sin(b)};
        }
    }
    private static Spot[] spots(double[][] list, double reach) {
        var spots = new Spot[list.length];
        for (int i = 0; i < list.length; i++) {
            double lat = Math.toRadians(list[i][0]), lon = Math.toRadians(list[i][1]);
            double[] d = direction(list[i][0], list[i][1]);
            spots[i] = new Spot(d[0], d[1], d[2], Math.sin(lon), Math.cos(lon), Math.sin(lat) * Math.cos(lon), Math.cos(lat),
                    -Math.sin(lat) * Math.sin(lon), Math.cos(Math.toRadians(Math.min(180, list[i][2] * reach + 0.5))), list[i]);
        }
        return spots;
    }

    static double terrace(double t, int steps) { return Math.floor(clamp(t, 0, 1) * steps + 1.0E-9) / steps; }
    static double bump(double value, double center, double halfWidth) {
        double t = Math.max(0, 1 - Math.abs(value - center) / halfWidth);
        return t * t;
    }
    static double smooth(double t) { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
    static double wrap(double a) { a %= 360; if (a > 180) a -= 360; if (a < -180) a += 360; return a; }
    private static double sq(double v) { return v * v; }
    static double hash(int x, int y, int z, int seed) {
        int h = x * 374761393 + y * 668265263 + z * 2147483647 + seed * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xffffffffL) / 4294967295.0;
    }
    static double noise(double x, double y, double z, int seed) {
        int a = (int) Math.floor(x), b = (int) Math.floor(y), c = (int) Math.floor(z);
        double u = smooth(x - a), v = smooth(y - b), w = smooth(z - c);
        return lerp(lerp(lerp(hash(a, b, c, seed), hash(a + 1, b, c, seed), u), lerp(hash(a, b + 1, c, seed), hash(a + 1, b + 1, c, seed), u), v),
                lerp(lerp(hash(a, b, c + 1, seed), hash(a + 1, b, c + 1, seed), u), lerp(hash(a, b + 1, c + 1, seed), hash(a + 1, b + 1, c + 1, seed), u), v), w);
    }
    static double lerp(double a, double b, double t) { return a + (b - a) * t; }
}
