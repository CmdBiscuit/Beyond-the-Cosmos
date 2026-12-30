package com.beyondthecosmos.rocketry.sable;

import com.beyondthecosmos.fuel.FuelGauges;
import com.beyondthecosmos.fuel.FuelSupply;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.Coupling;
import com.beyondthecosmos.rocketry.DecouplerBlock;
import com.beyondthecosmos.rocketry.DecouplerBlockEntity;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.sable.CraftGravity;
import com.beyondthecosmos.space.sable.CraftTruePlace;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.constraint.FreeConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.PhysicsConstraintHandle;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePostPhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.Vector3f;

/** Coupling on Sable's side: working out a craft's stages, and firing them. */
public final class SableCoupling {
    public static final double LEVEL = 1.5;

    private record Piece(Set<BlockPos> blocks, BoundingBox3i box) {}

    @Nullable private static ServerSubLevel craftOf(BlockEntity entity) {
        return entity.getLevel() != null && SableCompanion.INSTANCE.getContaining(entity) instanceof ServerSubLevel craft && !craft.isRemoved() ? craft : null;
    }
    private static List<DecouplerBlockEntity> armedOn(ServerSubLevel craft) {
        List<DecouplerBlockEntity> armed = new ArrayList<>();
        for (var decoupler : Coupling.decouplers(craft.getLevel()))
            if (!decoupler.fired() && SableCompanion.INSTANCE.getContaining(decoupler) == craft) armed.add(decoupler);
        return armed;
    }

    private static boolean crosses(Map<BlockPos, Direction> cut, BlockPos from, BlockPos to) {
        Direction out = cut.get(from);
        if (out != null && (to.getX() - from.getX()) * out.getStepX() + (to.getY() - from.getY()) * out.getStepY() + (to.getZ() - from.getZ()) * out.getStepZ() > 0) return true;
        Direction in = cut.get(to);
        return in != null && (from.getX() - to.getX()) * in.getStepX() + (from.getY() - to.getY()) * in.getStepY() + (from.getZ() - to.getZ()) * in.getStepZ() > 0;
    }
    private static List<BlockPos> across(BlockPos at, Direction out) {
        BlockPos face = at.relative(out);
        List<BlockPos> blocks = new ArrayList<>(5);
        blocks.add(face);
        for (Direction side : Direction.values()) if (side.getAxis() != out.getAxis()) blocks.add(face.relative(side));
        return blocks;
    }
    @Nullable private static List<Piece> pieces(ServerLevel level, Map<BlockPos, Direction> cut, List<BlockPos> seeds) {
        List<Piece> pieces = new ArrayList<>();
        for (BlockPos seed : seeds) {
            if (indexOf(pieces, seed) >= 0 || level.getBlockState(seed).isAir()) continue;
            var gathered = SubLevelAssemblyHelper.gatherConnectedBlocks(seed, level, PanelAssembly.MOST_BLOCKS,
                    (from, fromState, to, toState, side) -> !crosses(cut, from, to));
            if (gathered.assemblyState() != SubLevelAssemblyHelper.GatherResult.State.SUCCESS || gathered.blocks() == null) return null;
            pieces.add(new Piece(gathered.blocks(), gathered.boundingBox()));
        }
        return pieces;
    }
    private static int indexOf(List<Piece> pieces, BlockPos at) {
        for (int k = 0; k < pieces.size(); k++) if (pieces.get(k).blocks().contains(at)) return k;
        return -1;
    }

    public static List<List<DecouplerBlockEntity>> stages(ControlPanelBlockEntity panel) {
        Layout layout = layout(panel);
        return layout == null ? List.of() : layout.stages();
    }
    private record Layout(List<Piece> pieces, List<List<DecouplerBlockEntity>> stages, List<BitSet> drops) {}
    @Nullable private static Layout layout(ControlPanelBlockEntity panel) {
        ServerSubLevel craft = craftOf(panel);
        if (craft == null) return null;
        ServerLevel level = craft.getLevel();
        List<DecouplerBlockEntity> armed = armedOn(craft);
        if (armed.isEmpty()) return null;
        Map<BlockPos, Direction> cut = new HashMap<>();
        List<BlockPos> seeds = new ArrayList<>();
        seeds.add(panel.getBlockPos());
        for (var decoupler : armed) {
            cut.put(decoupler.getBlockPos().immutable(), decoupler.facing());
            seeds.add(decoupler.getBlockPos());
            seeds.addAll(across(decoupler.getBlockPos(), decoupler.facing()));
        }
        List<Piece> pieces = pieces(level, cut, seeds);
        int kept = pieces == null ? -1 : indexOf(pieces, panel.getBlockPos());
        if (kept < 0) return null;
        record Joint(DecouplerBlockEntity decoupler, int back, int front) {}
        List<Joint> joints = new ArrayList<>();
        for (var decoupler : armed) {
            int back = indexOf(pieces, decoupler.getBlockPos());
            BitSet fronts = new BitSet();
            for (BlockPos past : across(decoupler.getBlockPos(), decoupler.facing())) {
                int front = indexOf(pieces, past);
                if (front >= 0 && front != back) fronts.set(front);
            }
            for (int front = fronts.nextSetBit(0); front >= 0; front = fronts.nextSetBit(front + 1)) joints.add(new Joint(decoupler, back, front));
        }
        int[] depth = new int[pieces.size()];
        Arrays.fill(depth, -1);
        depth[kept] = 0;
        ArrayDeque<Integer> queue = new ArrayDeque<>(List.of(kept));
        while (!queue.isEmpty()) {
            int piece = queue.poll();
            for (Joint joint : joints) {
                int other = joint.back() == piece ? joint.front() : joint.front() == piece ? joint.back() : -1;
                if (other >= 0 && depth[other] < 0) {
                    depth[other] = depth[piece] + 1;
                    queue.add(other);
                }
            }
        }
        Vector3f nose = panel.nose();
        double[] height = new double[pieces.size()];
        for (int k = 0; k < pieces.size(); k++) {
            double sum = 0;
            for (BlockPos at : pieces.get(k).blocks()) sum += at.getX() * nose.x + at.getY() * nose.y + at.getZ() * nose.z;
            height[k] = sum / Math.max(1, pieces.get(k).blocks().size());
        }
        boolean[] gone = new boolean[pieces.size()];
        List<List<DecouplerBlockEntity>> stages = new ArrayList<>();
        List<BitSet> drops = new ArrayList<>();
        while (true) {
            int deepest = 0;
            for (int k = 0; k < pieces.size(); k++) if (!gone[k] && depth[k] > deepest) deepest = depth[k];
            if (deepest == 0) break;
            double lowest = Double.POSITIVE_INFINITY;
            for (int k = 0; k < pieces.size(); k++) if (!gone[k] && depth[k] == deepest) lowest = Math.min(lowest, height[k]);
            BitSet chosen = new BitSet();
            for (int k = 0; k < pieces.size(); k++) if (!gone[k] && depth[k] == deepest && height[k] <= lowest + LEVEL) chosen.set(k);
            Set<DecouplerBlockEntity> stage = Collections.newSetFromMap(new LinkedHashMap<>());
            for (Joint joint : joints) {
                boolean back = chosen.get(joint.back()), front = chosen.get(joint.front());
                if (back == front || gone[back ? joint.front() : joint.back()]) continue;
                stage.add(joint.decoupler());
            }
            for (int k = chosen.nextSetBit(0); k >= 0; k = chosen.nextSetBit(k + 1)) gone[k] = true;
            if (!stage.isEmpty()) {
                stages.add(new ArrayList<>(stage));
                drops.add(chosen);
            }
        }
        return new Layout(pieces, stages, drops);
    }
    public static int[] plan(ControlPanelBlockEntity panel) { return plan(stages(panel)); }
    private static int[] plan(List<List<DecouplerBlockEntity>> stages) {
        int[] plan = new int[stages.size()];
        for (int k = 0; k < plan.length; k++) {
            int stack = 0, radial = 0;
            for (var decoupler : stages.get(k)) if (decoupler.kind() == DecouplerBlock.Kind.STACK) stack++; else radial++;
            plan[k] = Math.min(stack, 0xFFFF) | Math.min(radial, 0x7FFF) << 16;
        }
        return plan;
    }

    public static int[][] instruments(ControlPanelBlockEntity panel) {
        Layout layout = layout(panel);
        if (layout == null) return new int[][] {new int[0], new int[0]};
        int[] fuel = new int[layout.stages().size()];
        for (int k = 0; k < fuel.length; k++) {
            List<BlockPos> blocks = new ArrayList<>();
            BitSet drops = layout.drops().get(k);
            for (int piece = drops.nextSetBit(0); piece >= 0; piece = drops.nextSetBit(piece + 1)) blocks.addAll(layout.pieces().get(piece).blocks());
            fuel[k] = FuelGauges.pack(FuelSupply.among(panel.getLevel(), blocks));
        }
        return new int[][] {plan(layout.stages()), fuel};
    }

    private static final int MOST_DOCKED = 32;
    @Nullable public static Coupling.Reach reach(BlockEntity part, boolean whole) {
        ServerSubLevel craft = craftOf(part);
        if (craft == null) return null;
        ServerLevel level = craft.getLevel();
        Set<BlockPos> own = pieceOf(level, craft, part.getBlockPos(), whole);
        if (own == null) return null;
        Set<BlockPos> all = new HashSet<>(own);
        ArrayDeque<Set<BlockPos>> open = new ArrayDeque<>();
        open.add(own);
        var ports = Coupling.ports(level);
        int followed = 0;
        while (!open.isEmpty() && followed < MOST_DOCKED) {
            Set<BlockPos> piece = open.poll();
            for (var port : ports) {
                if (!port.docked() || !piece.contains(port.getBlockPos())) continue;
                var partner = Coupling.port(level, port.partner());
                if (partner == null || all.contains(partner.getBlockPos())) continue;
                ServerSubLevel there = craftOf(partner);
                Set<BlockPos> across = there == null ? null : pieceOf(level, there, partner.getBlockPos(), whole);
                if (across == null) continue;
                all.addAll(across);
                open.add(across);
                followed++;
            }
        }
        return new Coupling.Reach(own, all);
    }
    @Nullable private static Set<BlockPos> pieceOf(ServerLevel level, ServerSubLevel craft, BlockPos seed, boolean whole) {
        Map<BlockPos, Direction> cut = new HashMap<>();
        if (!whole) for (var decoupler : armedOn(craft)) cut.put(decoupler.getBlockPos().immutable(), decoupler.facing());
        var gathered = SubLevelAssemblyHelper.gatherConnectedBlocks(seed, level, PanelAssembly.MOST_BLOCKS,
                (from, fromState, to, toState, side) -> !crosses(cut, from, to));
        if (gathered.assemblyState() != SubLevelAssemblyHelper.GatherResult.State.SUCCESS || gathered.blocks() == null) return null;
        return gathered.blocks();
    }
    public static boolean waits(ThrusterBlockEntity engine, Set<BlockPos> own) {
        ServerSubLevel craft = craftOf(engine);
        if (craft == null) return false;
        ServerLevel level = craft.getLevel();
        Direction exhaust = engine.exhaust();
        BlockPos from = engine.getBlockPos();
        for (var decoupler : armedOn(craft)) {
            if (decoupler.kind() != DecouplerBlock.Kind.STACK) continue;
            BlockPos at = decoupler.getBlockPos();
            boolean mine = own.contains(at), joins = false;
            for (BlockPos past : across(at, decoupler.facing())) {
                boolean pastMine = own.contains(past);
                if (mine ? !pastMine && !level.getBlockState(past).isAir() : pastMine) { joins = true; break; }
            }
            if (!joins) continue;
            int along = (at.getX() - from.getX()) * exhaust.getStepX() + (at.getY() - from.getY()) * exhaust.getStepY()
                    + (at.getZ() - from.getZ()) * exhaust.getStepZ();
            if (along > 0) return true;
        }
        return false;
    }

    public static Component stage(ControlPanelBlockEntity panel) {
        ServerSubLevel craft = craftOf(panel);
        if (craft == null) return Component.translatable("message.beyondthecosmos.stage_no_craft");
        var stages = stages(panel);
        if (stages.isEmpty()) return Component.translatable("message.beyondthecosmos.stage_none");
        Fired fired = fire(craft, stages.getFirst(), panel.getBlockPos());
        int left = stages.size() - 1;
        if (fired.pieces() == 0) return Component.translatable("message.beyondthecosmos.stage_held", left);
        if (left == 0) return Component.translatable("message.beyondthecosmos.stage_dropped_last", fired.pieces(), fired.blocks());
        return Component.translatable("message.beyondthecosmos.stage_dropped", fired.pieces(), fired.blocks(), left);
    }

    public static boolean fire(DecouplerBlockEntity decoupler) {
        ServerSubLevel craft = craftOf(decoupler);
        if (craft == null) return false;
        fire(craft, List.of(decoupler), null);
        return true;
    }

    public record Fired(int pieces, int blocks) {}
    private record Shot(BlockPos at, Direction out, DecouplerBlock.Kind kind) {}

    public static Fired fire(ServerSubLevel craft, List<DecouplerBlockEntity> decouplers, @Nullable BlockPos keep) {
        ServerLevel level = craft.getLevel();
        List<Shot> shots = new ArrayList<>();
        for (var decoupler : decouplers)
            if (!decoupler.isRemoved() && !decoupler.fired() && SableCompanion.INSTANCE.getContaining(decoupler) == craft)
                shots.add(new Shot(decoupler.getBlockPos().immutable(), decoupler.facing(), decoupler.kind()));
        if (shots.isEmpty()) return new Fired(0, 0);
        FuelSupply.shake();
        var pose = craft.logicalPose();
        Map<BlockPos, Direction> cut = new HashMap<>();
        for (Shot shot : shots) {
            var state = level.getBlockState(shot.at());
            if (state.hasProperty(DecouplerBlock.FIRED)) level.setBlock(shot.at(), state.setValue(DecouplerBlock.FIRED, true), Block.UPDATE_ALL);
            Vector3d at = pose.transformPosition(new Vector3d(shot.at().getX() + 0.5, shot.at().getY() + 0.5, shot.at().getZ() + 0.5));
            Vector3d out = pose.transformNormal(new Vector3d(shot.out().getStepX(), shot.out().getStepY(), shot.out().getStepZ()));
            Coupling.effects(level, new Vec3(at.x, at.y, at.z), new Vec3(out.x, out.y, out.z), shot.kind());
            cut.put(shot.at(), shot.out());
        }
        List<BlockPos> seeds = new ArrayList<>();
        if (keep != null) seeds.add(keep);
        for (Shot shot : shots) {
            seeds.add(shot.at());
            seeds.addAll(across(shot.at(), shot.out()));
        }
        List<Piece> pieces = pieces(level, cut, seeds);
        if (pieces == null || pieces.size() < 2) return new Fired(0, 0);
        int kept = keep == null ? -1 : indexOf(pieces, keep);
        if (kept < 0) kept = withPanel(level, pieces);
        if (kept < 0) kept = largest(pieces);
        boolean exempt = CraftGravity.exempt(craft);
        double whole = massOf(craft);
        Map<UUID, Integer> standing = new HashMap<>();
        for (var held : DeckSpot.on(craft.getUniqueId(), level.getServer().getTickCount()).entrySet()) {
            int on = pieceUnder(pieces, held.getValue());
            if (on >= 0 && on != kept) standing.put(held.getKey(), on);
        }
        List<Made> made = new ArrayList<>();
        ServerSubLevel[] crafts = new ServerSubLevel[pieces.size()];
        crafts[kept] = craft;
        int dropped = 0, blocks = 0;
        for (int k = 0; k < pieces.size(); k++) {
            if (k == kept) continue;
            Piece piece = pieces.get(k);
            Vector3d push = new Vector3d(), at = new Vector3d();
            double parting = 0;
            int faces = 0;
            for (Shot shot : shots) {
                boolean behind = piece.blocks().contains(shot.at()), ahead = false;
                if (!behind) for (BlockPos past : across(shot.at(), shot.out())) if (piece.blocks().contains(past)) { ahead = true; break; }
                if (!behind && !ahead) continue;
                double sign = behind ? -1 : 1;
                push.add(sign * shot.out().getStepX(), sign * shot.out().getStepY(), sign * shot.out().getStepZ());
                at.add(shot.at().getX() + 0.5 + 0.5 * shot.out().getStepX(), shot.at().getY() + 0.5 + 0.5 * shot.out().getStepY(),
                        shot.at().getZ() + 0.5 + 0.5 * shot.out().getStepZ());
                parting = Math.max(parting, shot.kind().parting);
                faces++;
            }
            cutEngines(level, piece);
            BlockPos anchor = middleOf(piece);
            ServerSubLevel newCraft = SubLevelAssemblyHelper.assembleBlocks(level, anchor, piece.blocks(), piece.box());
            dropped++;
            blocks += piece.blocks().size();
            if (newCraft == null || newCraft.isRemoved()) continue;
            crafts[k] = newCraft;
            if (exempt) CraftGravity.exempt(newCraft, true);
            BlockPos middle = newCraft.getPlot().getCenterBlock();
            Vector3d moved = new Vector3d(middle.getX() - anchor.getX(), middle.getY() - anchor.getY(), middle.getZ() - anchor.getZ());
            for (var stands : standing.entrySet())
                if (stands.getValue() == k) DeckSpot.moved(level.getServer(), stands.getKey(), craft.getUniqueId(), newCraft.getUniqueId(), moved);
            if (faces > 0 && push.lengthSquared() > 1.0E-6) made.add(new Made(newCraft, moved, at.div(faces), push.normalize(), parting));
        }
        part(craft, whole, made);
        keepApart(level, pieces, crafts, kept, made);
        return new Fired(dropped, blocks);
    }

    private record Made(ServerSubLevel craft, Vector3d moved, Vector3d at, Vector3d way, double speed) {}

    private static void part(ServerSubLevel kept, double whole, List<Made> made) {
        if (made.isEmpty()) return;
        RigidBodyHandle keptHandle = RigidBodyHandle.of(kept);
        MassData keptMass = kept.getMassTracker();
        if (keptHandle == null || !keptHandle.isValid() || keptMass == null || keptMass.isInvalid()) return;
        double[] mass = new double[made.size()];
        double together = 0;
        Vector3d sum = new Vector3d();
        for (int k = 0; k < made.size(); k++) {
            mass[k] = massOf(made.get(k).craft());
            if (!(mass[k] > 0)) continue;
            together += mass[k];
            sum.add(new Vector3d(made.get(k).way()).mul(mass[k] * made.get(k).speed()));
        }
        double own = whole - together;
        if (!(own > 0.05 * whole)) own = massOf(kept);
        if (!(own > 0)) return;
        Vector3d share = sum.div((1 + together / own) * own);
        Quaterniondc frame = new Quaterniond(kept.logicalPose().orientation());
        Vector3d keptSpeed = new Vector3d(), keptSpin = new Vector3d();
        for (int k = 0; k < made.size(); k++) {
            Made piece = made.get(k);
            RigidBodyHandle handle = RigidBodyHandle.of(piece.craft());
            MassData pieceMass = piece.craft().getMassTracker();
            if (!(mass[k] > 0) || handle == null || !handle.isValid() || pieceMass == null || pieceMass.isInvalid()) continue;
            Vector3d impulse = new Vector3d(piece.way()).mul(piece.speed()).sub(share).mul(mass[k]);
            Vector3d speed = new Vector3d(impulse).div(mass[k]);
            Vector3d spin = spinFrom(pieceMass, new Vector3d(piece.at()).add(piece.moved()), impulse);
            handle.addLinearAndAngularVelocity(frame.transform(speed), frame.transform(spin));
            keptSpeed.sub(impulse);
            keptSpin.add(spinFrom(keptMass, piece.at(), new Vector3d(impulse).negate()));
        }
        keptHandle.addLinearAndAngularVelocity(frame.transform(keptSpeed.div(own)), frame.transform(keptSpin));
        CraftTruePlace.retake(kept);
    }

    public static final double CLEAR = 0.25;
    public static final double CLEAR_FAR_OUT = 4;
    private static final double STEPS_CLEAR = 3;
    public static final double LEAST_APART = 0.15;
    public static final double MOST_APART = 2;
    public static final double MOST_APART_FAR_OUT = 4;
    public static final double CLOSING = 0.05;
    public static int closedIn;

    private static final class Parting {
        final ServerLevel level;
        final PhysicsConstraintHandle joint;
        final ServerSubLevel a, b;
        final double clear;
        final boolean tillClear;
        double held;
        Parting(ServerLevel level, PhysicsConstraintHandle joint, ServerSubLevel a, ServerSubLevel b, double clear, boolean tillClear) {
            this.level = level;
            this.joint = joint;
            this.a = a;
            this.b = b;
            this.clear = clear;
            this.tillClear = tillClear;
        }
    }
    private static final List<Parting> PARTING = new ArrayList<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener(SableCoupling::stepped);
        NeoForge.EVENT_BUS.addListener(SableCoupling::unloaded);
        NeoForge.EVENT_BUS.addListener(SableCoupling::stopped);
    }
    private static void unloaded(LevelEvent.Unload event) { PARTING.removeIf(parting -> parting.level == event.getLevel()); }
    private static void stopped(ServerStoppedEvent event) { PARTING.clear(); }
    private static void stepped(ForgeSablePostPhysicsTickEvent event) {
        if (PARTING.isEmpty()) return;
        var level = event.getPhysicsSystem().getLevel();
        double seconds = event.getTimeStep();
        PARTING.removeIf(parting -> {
            if (parting.level != level) return false;
            parting.held += seconds;
            boolean held = parting.joint.isValid();
            if (held && (parting.tillClear || parting.held < (parting.clear > 1 ? MOST_APART_FAR_OUT : MOST_APART))
                    && (parting.held < LEAST_APART || !clearOf(parting.a, parting.b, parting.clear) && !closing(parting))) return false;
            if (held) parting.joint.remove();
            return true;
        });
    }
    private static boolean closing(Parting parting) {
        if (parting.tillClear || parting.a.isRemoved() || parting.b.isRemoved()) return false;
        RigidBodyHandle a = RigidBodyHandle.of(parting.a), b = RigidBodyHandle.of(parting.b);
        if (a == null || !a.isValid() || b == null || !b.isValid()) return false;
        Vector3d apart = new Vector3d(parting.b.logicalPose().position()).sub(parting.a.logicalPose().position());
        double far = apart.length();
        if (!(far > 1.0E-3)) return false;
        double nearing = -b.getLinearVelocity(new Vector3d()).sub(a.getLinearVelocity(new Vector3d())).dot(apart) / far;
        if (!(nearing > CLOSING)) return false;
        closedIn++;
        return true;
    }
    private static boolean clearOf(ServerSubLevel a, ServerSubLevel b, double clear) {
        if (a.isRemoved() || b.isRemoved()) return true;
        var boxA = box(a);
        var boxB = box(b);
        return boxA == null || boxB == null || !boxA.expand(clear, boxA).intersects(boxB);
    }
    private static dev.ryanhcode.sable.companion.math.@Nullable BoundingBox3d box(ServerSubLevel craft) {
        var blocks = craft.getPlot().getBoundingBox();
        if (blocks == null || blocks == BoundingBox3i.EMPTY || blocks.volume() <= 0) return null;
        return new dev.ryanhcode.sable.companion.math.BoundingBox3d(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX() + 1, blocks.maxY() + 1, blocks.maxZ() + 1)
                .transform(craft.logicalPose(), new dev.ryanhcode.sable.companion.math.BoundingBox3d());
    }
    public static boolean keptApart(ServerSubLevel a, ServerSubLevel b) {
        for (Parting parting : PARTING)
            if ((parting.a == a && parting.b == b || parting.a == b && parting.b == a) && parting.joint.isValid()) return true;
        return false;
    }

    private static void keepApart(ServerLevel level, List<Piece> pieces, ServerSubLevel[] crafts, int kept, List<Made> made) {
        boolean pushed = false;
        for (Made piece : made) pushed |= piece.speed() > 0;
        if (!pushed || crafts[kept] == null) return;
        double clear = clearAt(crafts[kept].logicalPose().position(), true);
        Set<Long> joined = new HashSet<>();
        for (int k = 0; k < pieces.size(); k++) {
            if (k == kept || crafts[k] == null) continue;
            for (BlockPos at : pieces.get(k).blocks())
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    int other = indexOf(pieces, at.offset(dx, dy, dz));
                    if (other < 0 || other == k || crafts[other] == null) continue;
                    if (joined.add((long) Math.min(k, other) << 32 | Math.max(k, other))) apart(level, crafts[k], crafts[other], clear, false);
                }
        }
    }
    public static void keepApartTillClear(ServerLevel level, ServerSubLevel a, ServerSubLevel b) {
        if (!keptApart(a, b)) apart(level, a, b, clearAt(a.logicalPose().position(), false), true);
    }
    private static double clearAt(Vector3dc place, boolean fired) {
        double far = Math.max(Math.abs(place.x()), Math.max(Math.abs(place.y()), Math.abs(place.z())));
        double step = Math.ulp((float) far), clear = Math.max(CLEAR, STEPS_CLEAR * step);
        return fired ? Math.max(clear, Math.min(CLEAR_FAR_OUT, 32 * step)) : clear;
    }
    private static void apart(ServerLevel level, ServerSubLevel a, ServerSubLevel b, double clear, boolean tillClear) {
        if (a.isRemoved() || b.isRemoved()) return;
        var container = SubLevelContainer.getContainer(level);
        if (container == null) return;
        try {
            var joint = container.physicsSystem().getPipeline().addConstraint(a, b, new FreeConstraintConfiguration(plotMiddle(a), plotMiddle(b), new Quaterniond()));
            if (joint == null) return;
            joint.setContactsEnabled(false);
            PARTING.add(new Parting(level, joint, a, b, clear, tillClear));
        } catch (RuntimeException refused) {
        }
    }
    private static Vector3d plotMiddle(ServerSubLevel craft) {
        BlockPos middle = craft.getPlot().getCenterBlock();
        return new Vector3d(middle.getX() + 0.5, middle.getY() + 0.5, middle.getZ() + 0.5);
    }
    private static Vector3d spinFrom(MassData mass, Vector3d at, Vector3d impulse) {
        Vector3d turn = new Vector3d(at).sub(mass.getCenterOfMass()).cross(impulse);
        Vector3d spin = mass.getInverseInertiaTensor().transform(turn, new Vector3d());
        return Double.isFinite(spin.x) && Double.isFinite(spin.y) && Double.isFinite(spin.z) ? spin : new Vector3d();
    }
    private static double massOf(ServerSubLevel craft) {
        var mass = craft.getMassTracker();
        return mass == null || mass.isInvalid() ? Double.NaN : mass.getMass();
    }
    private static void cutEngines(ServerLevel level, Piece piece) {
        for (BlockPos at : piece.blocks()) {
            if (!(level.getBlockEntity(at) instanceof ThrusterBlockEntity thruster)) continue;
            var panel = RocketNetworks.panel(level, thruster.network());
            if (panel == null || !piece.blocks().contains(panel.getBlockPos())) thruster.cut();
        }
    }
    private static int pieceUnder(List<Piece> pieces, Vector3d spot) {
        int under = indexOf(pieces, BlockPos.containing(spot.x, spot.y - 0.5, spot.z));
        if (under >= 0) return under;
        for (Direction side : Direction.values()) {
            if (side == Direction.DOWN) continue;
            int by = indexOf(pieces, BlockPos.containing(spot.x + 0.5 * side.getStepX(), spot.y + 0.5 * side.getStepY(), spot.z + 0.5 * side.getStepZ()));
            if (by >= 0) return by;
        }
        return -1;
    }

    private static int withPanel(ServerLevel level, List<Piece> pieces) {
        int any = -1;
        for (int k = 0; k < pieces.size(); k++) for (BlockPos at : pieces.get(k).blocks()) {
            if (!(level.getBlockState(at).getBlock() instanceof ControlPanelBlock)) continue;
            if (level.getBlockEntity(at) instanceof ControlPanelBlockEntity panel && panel.pilot() != null) return k;
            if (any < 0) any = k;
        }
        return any;
    }
    private static int largest(List<Piece> pieces) {
        int best = 0;
        for (int k = 1; k < pieces.size(); k++) if (pieces.get(k).blocks().size() > pieces.get(best).blocks().size()) best = k;
        return best;
    }
    private static BlockPos middleOf(Piece piece) {
        double x = 0, y = 0, z = 0;
        for (BlockPos at : piece.blocks()) { x += at.getX(); y += at.getY(); z += at.getZ(); }
        int n = piece.blocks().size();
        x /= n; y /= n; z /= n;
        BlockPos best = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (BlockPos at : piece.blocks()) {
            double d = (at.getX() - x) * (at.getX() - x) + (at.getY() - y) * (at.getY() - y) + (at.getZ() - z) * (at.getZ() - z);
            if (d < nearest) { nearest = d; best = at; }
        }
        return best;
    }

    public static Component describe(DecouplerBlockEntity decoupler) {
        ServerSubLevel craft = craftOf(decoupler);
        if (craft == null) return Component.translatable("message.beyondthecosmos.decoupler_no_craft");
        ControlPanelBlockEntity panel = panelOn(craft);
        if (panel == null) return Component.translatable("message.beyondthecosmos.decoupler_no_panel");
        var stages = stages(panel);
        for (int k = 0; k < stages.size(); k++)
            if (stages.get(k).contains(decoupler)) return Component.translatable("message.beyondthecosmos.decoupler_stage", k + 1, stages.size());
        return Component.translatable("message.beyondthecosmos.decoupler_no_stage");
    }
    @Nullable static ControlPanelBlockEntity panelOn(ServerSubLevel craft) {
        ControlPanelBlockEntity any = null;
        for (var panel : RocketNetworks.panels(craft.getLevel())) {
            if (SableCompanion.INSTANCE.getContaining(panel) != craft) continue;
            if (panel.pilot() != null) return panel;
            if (any == null) any = panel;
        }
        return any;
    }

    public static boolean together(BlockEntity part, ControlPanelBlockEntity panel) {
        var panelCraft = SableCompanion.INSTANCE.getContaining(panel);
        if (panelCraft == null) return true;
        var partCraft = SableCompanion.INSTANCE.getContaining(part);
        if (partCraft == panelCraft) return true;
        return partCraft instanceof ServerSubLevel a && panelCraft instanceof ServerSubLevel b && SableDocking.docked(a, b);
    }
    public static ControlPanelBlockEntity flying(ControlPanelBlockEntity panel) {
        if (panel.pilot() != null || !(SableCompanion.INSTANCE.getContaining(panel) instanceof ServerSubLevel craft)) return panel;
        Set<ServerSubLevel> group = SableDocking.group(craft);
        if (group.size() < 2) return panel;
        for (var other : RocketNetworks.panels(craft.getLevel()))
            if (other.pilot() != null && SableCompanion.INSTANCE.getContaining(other) instanceof ServerSubLevel otherCraft && group.contains(otherCraft)) return other;
        return panel;
    }
    public static List<ControlPanelBlockEntity> flownBy(ControlPanelBlockEntity panel) {
        if (!(SableCompanion.INSTANCE.getContaining(panel) instanceof ServerSubLevel craft)) return List.of(panel);
        Set<ServerSubLevel> group = SableDocking.group(craft);
        if (group.size() < 2) return List.of(panel);
        List<ControlPanelBlockEntity> flown = new ArrayList<>();
        flown.add(panel);
        for (var other : RocketNetworks.panels(craft.getLevel()))
            if (other != panel && SableCompanion.INSTANCE.getContaining(other) instanceof ServerSubLevel otherCraft && group.contains(otherCraft) && flying(other) == panel)
                flown.add(other);
        return flown;
    }

    private SableCoupling() {}
}
