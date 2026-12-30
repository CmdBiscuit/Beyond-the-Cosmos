package com.beyondthecosmos.space;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3d;

public final class AeroShape {
    private static final double SMALLEST_CELL = 0.25;

    public record Box(long block, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {}

    public static final class Hit {
        public final long block;
        public final int face;
        public double area, x, y, z;
        Hit(long block, int face) { this.block = block; this.face = face; }
        public Direction direction() { return Direction.from3DDataValue(face); }
    }

    public static final class Shape {
        public final Vector3d flow, u, w;
        public final List<Hit> hits;
        public final double area, cell, u0, w0;
        public final int width, height;
        public final float[] front, back;
        public final float frontMost, backMost;
        Shape(Vector3d flow, Vector3d u, Vector3d w, List<Hit> hits, double area, double cell, double u0, double w0, int width, int height,
              float[] front, float[] back, float frontMost, float backMost) {
            this.flow = flow; this.u = u; this.w = w; this.hits = hits; this.area = area; this.cell = cell; this.u0 = u0; this.w0 = w0;
            this.width = width; this.height = height; this.front = front; this.back = back; this.frontMost = frontMost; this.backMost = backMost;
        }
    }

    public static List<Box> boxes(BlockGetter level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        int sx = maxX - minX + 1, sy = maxY - minY + 1, sz = maxZ - minZ + 1;
        List<Box> boxes = new ArrayList<>();
        if (sx <= 0 || sy <= 0 || sz <= 0 || (long) sx * sy * sz > 4_000_000) return boxes;
        BlockState[] states = new BlockState[sx * sy * sz];
        boolean[] full = new boolean[states.length];
        var pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < sx; x++) for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) {
            pos.set(minX + x, minY + y, minZ + z);
            BlockState state = level.getBlockState(pos);
            int i = (x * sy + y) * sz + z;
            states[i] = state;
            full[i] = !state.isAir() && state.isCollisionShapeFullBlock(level, pos);
        }
        for (int x = 0; x < sx; x++) for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) {
            int i = (x * sy + y) * sz + z;
            BlockState state = states[i];
            if (state.isAir()) continue;
            if (full[i] && x > 0 && x < sx - 1 && y > 0 && y < sy - 1 && z > 0 && z < sz - 1
                    && full[i - sy * sz] && full[i + sy * sz] && full[i - sz] && full[i + sz] && full[i - 1] && full[i + 1]) continue;
            pos.set(minX + x, minY + y, minZ + z);
            long key = pos.asLong();
            if (full[i]) {
                boxes.add(new Box(key, pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1));
                continue;
            }
            var shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            for (AABB box : shape.toAabbs())
                boxes.add(new Box(key, pos.getX() + box.minX, pos.getY() + box.minY, pos.getZ() + box.minZ,
                        pos.getX() + box.maxX, pos.getY() + box.maxY, pos.getZ() + box.maxZ));
        }
        return boxes;
    }

    public static Shape of(List<Box> boxes, Vector3d flowGiven, int most, boolean grid) {
        if (boxes.isEmpty() || flowGiven.lengthSquared() < 1.0E-12) return null;
        Vector3d flow = new Vector3d(flowGiven).normalize();
        Vector3d a = Math.abs(flow.x) < 0.9 ? new Vector3d(1, 0, 0) : new Vector3d(0, 1, 0);
        Vector3d u = new Vector3d(a).cross(flow).normalize(), w = new Vector3d(flow).cross(u).normalize();
        int n = boxes.size();
        double ox = 0, oy = 0, oz = 0;
        for (Box box : boxes) { ox += box.minX + box.maxX; oy += box.minY + box.maxY; oz += box.minZ + box.maxZ; }
        ox /= 2 * n; oy /= 2 * n; oz /= 2 * n;
        double[] lo = new double[n * 2], hi = new double[n * 2];
        double uMin = Double.POSITIVE_INFINITY, uMax = Double.NEGATIVE_INFINITY, wMin = Double.POSITIVE_INFINITY, wMax = Double.NEGATIVE_INFINITY;
        for (int b = 0; b < n; b++) {
            Box box = boxes.get(b);
            double mx = (box.minX + box.maxX) / 2 - ox, my = (box.minY + box.maxY) / 2 - oy, mz = (box.minZ + box.maxZ) / 2 - oz;
            double cu = mx * u.x + my * u.y + mz * u.z;
            double cw = mx * w.x + my * w.y + mz * w.z;
            double hu = ((box.maxX - box.minX) * Math.abs(u.x) + (box.maxY - box.minY) * Math.abs(u.y) + (box.maxZ - box.minZ) * Math.abs(u.z)) / 2;
            double hw = ((box.maxX - box.minX) * Math.abs(w.x) + (box.maxY - box.minY) * Math.abs(w.y) + (box.maxZ - box.minZ) * Math.abs(w.z)) / 2;
            lo[2 * b] = cu - hu; hi[2 * b] = cu + hu; lo[2 * b + 1] = cw - hw; hi[2 * b + 1] = cw + hw;
            uMin = Math.min(uMin, cu - hu); uMax = Math.max(uMax, cu + hu); wMin = Math.min(wMin, cw - hw); wMax = Math.max(wMax, cw + hw);
        }
        double cell = Math.max(SMALLEST_CELL, Math.max(uMax - uMin, wMax - wMin) / most);
        int width = (int) Math.ceil((uMax - uMin) / cell) + 1, height = (int) Math.ceil((wMax - wMin) / cell) + 1;
        float[] near = new float[width * height], far = new float[width * height];
        Arrays.fill(near, Float.POSITIVE_INFINITY);
        Arrays.fill(far, Float.NEGATIVE_INFINITY);
        int[] which = new int[width * height];
        byte[] face = new byte[width * height];
        Arrays.fill(which, -1);
        double[] f = {flow.x, flow.y, flow.z};
        for (int b = 0; b < n; b++) {
            Box box = boxes.get(b);
            double[] min = {box.minX - ox, box.minY - oy, box.minZ - oz}, max = {box.maxX - ox, box.maxY - oy, box.maxZ - oz};
            int i0 = Math.max(0, (int) Math.floor((lo[2 * b] - uMin) / cell)), i1 = Math.min(width - 1, (int) Math.floor((hi[2 * b] - uMin) / cell));
            int j0 = Math.max(0, (int) Math.floor((lo[2 * b + 1] - wMin) / cell)), j1 = Math.min(height - 1, (int) Math.floor((hi[2 * b + 1] - wMin) / cell));
            for (int j = j0; j <= j1; j++) {
                double cw = wMin + (j + 0.5) * cell;
                for (int i = i0; i <= i1; i++) {
                    double cu = uMin + (i + 0.5) * cell;
                    double px = cu * u.x + cw * w.x, py = cu * u.y + cw * w.y, pz = cu * u.z + cw * w.z;
                    double[] p = {px, py, pz};
                    double enter = Double.NEGATIVE_INFINITY, exit = Double.POSITIVE_INFINITY;
                    int axis = -1;
                    boolean miss = false;
                    for (int k = 0; k < 3; k++) {
                        if (Math.abs(f[k]) < 1.0E-12) {
                            if (p[k] < min[k] || p[k] > max[k]) { miss = true; break; }
                            continue;
                        }
                        double t1 = (min[k] - p[k]) / f[k], t2 = (max[k] - p[k]) / f[k];
                        double tin = Math.min(t1, t2), tout = Math.max(t1, t2);
                        if (tin > enter) { enter = tin; axis = k; }
                        if (tout < exit) exit = tout;
                    }
                    if (miss || axis < 0 || enter > exit) continue;
                    int c = i + j * width;
                    if (enter < near[c]) {
                        near[c] = (float) enter;
                        which[c] = b;
                        face[c] = (byte) faceIndex(axis, f[axis] > 0 ? -1 : 1);
                    }
                    if (exit > far[c]) far[c] = (float) exit;
                }
            }
        }
        var byFace = new Long2ObjectOpenHashMap<Hit>();
        List<Hit> hits = new ArrayList<>();
        double cellArea = cell * cell, area = 0;
        float frontMost = Float.POSITIVE_INFINITY, backMost = Float.NEGATIVE_INFINITY;
        for (int j = 0; j < height; j++) for (int i = 0; i < width; i++) {
            int c = i + j * width;
            if (which[c] < 0) continue;
            Box box = boxes.get(which[c]);
            long key = box.block() * 8 + face[c];
            Hit hit = byFace.get(key);
            if (hit == null) {
                hit = new Hit(box.block(), face[c]);
                byFace.put(key, hit);
                hits.add(hit);
            }
            double cu = uMin + (i + 0.5) * cell, cw = wMin + (j + 0.5) * cell, t = near[c];
            hit.area += cellArea;
            hit.x += (cu * u.x + cw * w.x + t * flow.x) * cellArea;
            hit.y += (cu * u.y + cw * w.y + t * flow.y) * cellArea;
            hit.z += (cu * u.z + cw * w.z + t * flow.z) * cellArea;
            area += cellArea;
            frontMost = Math.min(frontMost, near[c]);
            backMost = Math.max(backMost, far[c]);
        }
        for (Hit hit : hits) {
            hit.x = hit.x / hit.area + ox;
            hit.y = hit.y / hit.area + oy;
            hit.z = hit.z / hit.area + oz;
        }
        if (hits.isEmpty()) return null;
        double alongU = ox * u.x + oy * u.y + oz * u.z, alongW = ox * w.x + oy * w.y + oz * w.z, along = ox * flow.x + oy * flow.y + oz * flow.z;
        float[] front = null, back = null;
        if (grid) {
            front = near;
            back = far;
            for (int c = 0; c < front.length; c++) {
                if (which[c] < 0) { front[c] = Float.NaN; back[c] = Float.NaN; }
                else { front[c] += (float) along; back[c] += (float) along; }
            }
        }
        return new Shape(flow, u, w, hits, area, cell, uMin + alongU, wMin + alongW, width, height, front, back,
                (float) (frontMost + along), (float) (backMost + along));
    }

    private static int faceIndex(int axis, int sign) {
        return switch (axis) {
            case 0 -> sign > 0 ? Direction.EAST.get3DDataValue() : Direction.WEST.get3DDataValue();
            case 1 -> sign > 0 ? Direction.UP.get3DDataValue() : Direction.DOWN.get3DDataValue();
            default -> sign > 0 ? Direction.SOUTH.get3DDataValue() : Direction.NORTH.get3DDataValue();
        };
    }

    private AeroShape() {}
}
