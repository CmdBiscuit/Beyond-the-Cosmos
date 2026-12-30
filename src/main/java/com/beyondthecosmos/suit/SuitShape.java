package com.beyondthecosmos.suit;

import java.util.List;

/** The space suit's shape: the boxes each of its four pieces is made of. */
public final class SuitShape {
    public enum Part { HEAD, BODY, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG }
    public enum Piece { HELMET, TORSO, LEGS, BOOTS }

    public record Box(String name, Piece piece, Part part, float x, float y, float z, int w, int h, int d, float grow, int u, int v) {}

    public static final int TEXTURE = 64;

    public static final List<Box> BOXES = List.of(
            new Box("shell", Piece.HELMET, Part.HEAD, -5, -9, -5, 10, 10, 10, 0, 0, 0),
            new Box("visor", Piece.HELMET, Part.HEAD, -4, -8, -5.75f, 8, 6, 1, 0, 40, 0),
            new Box("lamp", Piece.HELMET, Part.HEAD, 4.75f, -7.5f, -1, 1, 2, 2, 0, 40, 8),
            new Box("torso", Piece.TORSO, Part.BODY, -4, 0, -2, 8, 12, 4, 0.6f, 0, 20),
            new Box("pack", Piece.TORSO, Part.BODY, -4, 0.5f, 2.25f, 8, 10, 3, 0, 24, 20),
            new Box("controls", Piece.TORSO, Part.BODY, -2, 2.5f, -3.4f, 4, 3, 1, 0, 46, 20),
            new Box("pod_right", Piece.TORSO, Part.BODY, -5.5f, 8, 2.75f, 2, 3, 2, 0, 46, 25),
            new Box("pod_left", Piece.TORSO, Part.BODY, 3.5f, 8, 2.75f, 2, 3, 2, 0, 54, 25),
            new Box("right_arm", Piece.TORSO, Part.RIGHT_ARM, -3, -2, -2, 4, 12, 4, 0.5f, 0, 36),
            new Box("left_arm", Piece.TORSO, Part.LEFT_ARM, -1, -2, -2, 4, 12, 4, 0.5f, 16, 36),
            new Box("hips", Piece.LEGS, Part.BODY, -4, 9, -2, 8, 3, 4, 0.35f, 0, 52),
            new Box("right_leg", Piece.LEGS, Part.RIGHT_LEG, -2, 0, -2, 4, 12, 4, 0.3f, 32, 36),
            new Box("left_leg", Piece.LEGS, Part.LEFT_LEG, -2, 0, -2, 4, 12, 4, 0.3f, 48, 36),
            new Box("right_boot", Piece.BOOTS, Part.RIGHT_LEG, -2, 7, -2, 4, 5, 4, 0.7f, 24, 52),
            new Box("left_boot", Piece.BOOTS, Part.LEFT_LEG, -2, 7, -2, 4, 5, 4, 0.7f, 40, 52));

    public static float[] pivot(Part part) {
        return switch (part) {
            case HEAD, BODY -> new float[] {0, 0, 0};
            case RIGHT_ARM -> new float[] {-5, 2, 0};
            case LEFT_ARM -> new float[] {5, 2, 0};
            case RIGHT_LEG -> new float[] {-1.9f, 12, 0};
            case LEFT_LEG -> new float[] {1.9f, 12, 0};
        };
    }

    public enum Face { FRONT, BACK, RIGHT, LEFT, TOP, BOTTOM }

    public static int[] face(Box box, Face face) {
        int u = box.u(), v = box.v(), w = box.w(), h = box.h(), d = box.d();
        return switch (face) {
            case TOP -> new int[] {u + d, v, w, d};
            case BOTTOM -> new int[] {u + d + w, v, w, d};
            case RIGHT -> new int[] {u, v + d, d, h};
            case FRONT -> new int[] {u + d, v + d, w, h};
            case LEFT -> new int[] {u + d + w, v + d, d, h};
            case BACK -> new int[] {u + d + w + d, v + d, w, h};
        };
    }

    private SuitShape() {}
}
