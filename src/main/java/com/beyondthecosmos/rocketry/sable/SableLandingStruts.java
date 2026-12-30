package com.beyondthecosmos.rocketry.sable;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.LandingStrutBlock;
import com.beyondthecosmos.rocketry.LandingStrutBlockEntity;
import com.beyondthecosmos.rocketry.LandingStruts;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.sable.CraftCrash;
import com.beyondthecosmos.space.sable.CraftGravity;
import dev.ryanhcode.sable.api.physics.force.ForceGroups;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3dc;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Landing legs on Create Aeronautics crafts, on Sable's side. */
public final class SableLandingStruts {
    private static final int PASSES = 8;
    private static final double STIFFEST = 0.8;
    private static final double EASE = 0.2, EASE_MOST = 2;
    private static final double HOLD = 0.2, HOLD_MOST = 1;
    private static final double GRIP = 0.9;
    private static final double INSIDE = 0.05;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(SableLandingStruts::step);
        NeoForge.EVENT_BUS.addListener(SableLandingStruts::tick);
    }

    public static List<LandingStrutBlockEntity> together(BlockEntity entity) {
        if (entity.getLevel() == null || !(SableCompanion.INSTANCE.getContaining(entity) instanceof ServerSubLevel craft)) return List.of();
        List<LandingStrutBlockEntity> legs = new ArrayList<>();
        for (var leg : LandingStruts.loaded(entity.getLevel()))
            if (SableCompanion.INSTANCE.getContaining(leg) instanceof ServerSubLevel on && (on == craft || SableDocking.docked(on, craft))) legs.add(leg);
        return legs;
    }

    private record Contact(LandingStrutBlockEntity leg, Vector3d at, Vector3d local, Vector3d normal, double in, double travel, double grip,
                           @Nullable ServerSubLevel other, @Nullable Vector3d otherLocal, Vector3d groundSpeed) {}

    private static void step(ForgeSablePrePhysicsTickEvent event) {
        SubLevelPhysicsSystem system = event.getPhysicsSystem();
        ServerLevel level = system.getLevel();
        List<LandingStrutBlockEntity> legs = LandingStruts.loaded(level);
        if (legs.isEmpty()) return;
        Map<ServerSubLevel, List<LandingStrutBlockEntity>> byCraft = new IdentityHashMap<>();
        for (var leg : legs)
            if (!leg.broken && SableCompanion.INSTANCE.getContaining(leg) instanceof ServerSubLevel craft && !craft.isRemoved())
                byCraft.computeIfAbsent(craft, c -> new ArrayList<>()).add(leg);
        if (byCraft.isEmpty()) return;
        double seconds = event.getTimeStep();
        boolean space = level.dimension().equals(CelestialBodies.SPACE);
        Vector3d gravity = DimensionPhysicsData.getGravity(level);
        for (var entry : byCraft.entrySet()) craft(level, system, entry.getKey(), entry.getValue(), seconds, space, gravity);
    }

    private static void craft(ServerLevel level, SubLevelPhysicsSystem system, ServerSubLevel craft, List<LandingStrutBlockEntity> legs, double h,
                              boolean space, Vector3d gravity) {
        var handle = system.getPhysicsHandle(craft);
        var mass = craft.getMassTracker();
        boolean pushes = !space && handle != null && handle.isValid() && mass != null && !mass.isInvalid() && mass.getMass() > 0 && !CraftGravity.exempt(craft);
        var pose = craft.logicalPose();
        Quaterniond turn = new Quaterniond(pose.orientation());
        List<Contact> contacts = new ArrayList<>();
        for (var leg : legs) {
            double to = leg.target();
            leg.firstAngle();
            if (leg.extension() < 0) leg.firstSet(space || leg.angle() >= LandingStrutBlockEntity.FLAT ? to : nearest(level, craft, leg, to + 0.5, null));
            boolean swingingDown = false;
            if (leg.side()) {
                double angle = leg.angle(), toAngle = leg.targetAngle(), swing = LandingStrutBlockEntity.swingSpeed() * h;
                if (angle < toAngle) {
                    angle = Math.min(toAngle, angle + swing);
                    if (leg.stalled()) leg.stall(false);
                } else if (angle > toAngle && !leg.stalled()) angle = Math.max(toAngle, angle - swing);
                leg.swingTo(angle);
                swingingDown = angle > toAngle + 1.0E-6;
            }
            double e = leg.extension(), move = leg.size().speed() * h;
            if (e > to) {
                e = Math.max(to, e - move);
                if (leg.stalled()) leg.stall(false);
            } else if (e < to && !leg.stalled()) e = Math.min(to, e + move);
            leg.extendTo(e);
            Contact contact = pushes && e >= LandingStrutBlockEntity.LEAST && leg.angle() < LandingStrutBlockEntity.FLAT ? touch(level, system, craft, leg, e) : null;
            if (contact == null) {
                lift(leg);
                if (leg.stalled()) leg.stall(false);
                continue;
            }
            double share = contact.in() / leg.size().travel;
            if (to > e + 1.0E-6 || swingingDown) {
                if (!leg.stalled() && share > 0.85) leg.stall(true);
                else if (leg.stalled() && share < 0.7) leg.stall(false);
            } else if (leg.stalled()) leg.stall(false);
            contacts.add(contact);
        }
        if (contacts.isEmpty()) return;
        solve(level, system, craft, handle, mass, turn, contacts, h, gravity);
    }

    private static void lift(LandingStrutBlockEntity leg) {
        leg.grounded = false;
        leg.bottomed = false;
        leg.anchor = null;
        leg.anchorCraft = null;
        leg.anchorOnCraft = null;
        leg.force = 0;
        leg.load = 0;
    }

    private record Hit(double distance, Vector3d normal, BlockPos block, @Nullable ServerSubLevel other, @Nullable Vector3d otherLocal) {}

    private static double nearest(ServerLevel level, ServerSubLevel craft, LandingStrutBlockEntity leg, double most, @Nullable Hit[] out) {
        var pose = craft.logicalPose();
        Vector3d axisLocal = vector(leg.axis());
        Vector3d axis = new Quaterniond(pose.orientation()).transform(new Vector3d(axisLocal));
        Vec3 face = leg.root();
        Vec3[] across = leg.across();
        Vector3d u = vector(across[0]), w = vector(across[1]);
        double r = leg.size().pad * 0.7, best = most;
        double[][] offsets = {{0, 0}, {r, r}, {r, -r}, {-r, r}, {-r, -r}};
        Hit found = null;
        for (double[] o : offsets) {
            Vector3d fromLocal = new Vector3d(face.x, face.y, face.z).fma(o[0], u).fma(o[1], w).fma(-INSIDE, axisLocal);
            Vector3d from = pose.transformPosition(new Vector3d(fromLocal));
            Vector3d to = new Vector3d(from).fma(best + INSIDE, axis);
            ClipContext context = new ClipContext(new Vec3(from.x, from.y, from.z), new Vec3(to.x, to.y, to.z), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, CollisionContext.empty());
            ((ClipContextExtension) (Object) context).sable$setIgnoredSubLevel(craft);
            BlockHitResult hit = level.clip(context);
            if (hit.getType() == HitResult.Type.MISS) continue;
            Vec3 spot = hit.getLocation();
            Vector3d normal = new Vector3d(hit.getDirection().getStepX(), hit.getDirection().getStepY(), hit.getDirection().getStepZ());
            Vector3d at = new Vector3d(spot.x, spot.y, spot.z);
            ServerSubLevel other = SableCompanion.INSTANCE.getContaining(level, spot) instanceof ServerSubLevel on && on != craft && !on.isRemoved() ? on : null;
            Vector3d otherLocal = null;
            if (other != null) {
                otherLocal = new Vector3d(at);
                at = other.logicalPose().transformPosition(new Vector3d(at));
                new Quaterniond(other.logicalPose().orientation()).transform(normal);
            }
            if (-normal.dot(axis) < 0.2) continue;
            double distance = new Vector3d(at).sub(from).dot(axis) - INSIDE;
            if (distance < best || found == null) {
                best = Math.min(best, distance);
                found = new Hit(distance, normal, hit.getBlockPos(), other, otherLocal);
            }
        }
        if (out != null) out[0] = found;
        return found == null ? most : best;
    }

    @Nullable private static Contact touch(ServerLevel level, SubLevelPhysicsSystem system, ServerSubLevel craft, LandingStrutBlockEntity leg, double e) {
        Hit[] found = new Hit[1];
        nearest(level, craft, leg, e, found);
        Hit hit = found[0];
        if (hit == null || hit.distance() > e) return null;
        Vec3 face = leg.root(), way = leg.axis();
        double d = Math.max(-INSIDE, hit.distance());
        Vector3d local = new Vector3d(face.x + way.x * d, face.y + way.y * d, face.z + way.z * d);
        Vector3d at = craft.logicalPose().transformPosition(new Vector3d(local));
        BlockState ground = level.getBlockState(hit.block());
        double grip = Math.clamp(GRIP * (1 - ground.getBlock().getFriction()) / 0.4, 0.05, GRIP);
        Vector3d groundSpeed = new Vector3d();
        if (hit.other() != null) {
            var otherHandle = system.getPhysicsHandle(hit.other());
            var otherMass = hit.other().getMassTracker();
            if (otherHandle != null && otherHandle.isValid()) {
                otherHandle.getLinearVelocity(groundSpeed);
                if (otherMass != null && !otherMass.isInvalid()) {
                    Vector3d middle = hit.other().logicalPose().transformPosition(new Vector3d(otherMass.getCenterOfMass()));
                    groundSpeed.add(otherHandle.getAngularVelocity(new Vector3d()).cross(new Vector3d(at).sub(middle)));
                }
            }
        }
        return new Contact(leg, at, local, hit.normal(), e - d, leg.travel(), grip, hit.other(), hit.otherLocal(), groundSpeed);
    }

    private static void solve(ServerLevel level, SubLevelPhysicsSystem system, ServerSubLevel craft, RigidBodyHandle handle,
                              MassData mass, Quaterniond turn, List<Contact> all, double h, Vector3d gravity) {
        double invMass = mass.getInverseMass();
        Matrix3dc invInertia = mass.getInverseInertiaTensor();
        Vector3d middle = craft.logicalPose().transformPosition(new Vector3d(mass.getCenterOfMass()));
        Vector3d v = handle.getLinearVelocity(new Vector3d()).fma(h / 2, gravity);
        Vector3d spin = handle.getAngularVelocity(new Vector3d());
        List<Contact> contacts = new ArrayList<>();
        for (Contact c : all) {
            Vector3d r = new Vector3d(c.at()).sub(middle);
            double comingIn = -pointSpeed(v, spin, r, c.groundSpeed()).dot(c.normal());
            if (c.in() > c.travel() && comingIn > c.leg().size().breaksAt && CraftCrash.crashesIn(level)) {
                breakOff(level, c, comingIn);
                continue;
            }
            contacts.add(c);
        }
        int n = contacts.size();
        if (n == 0) return;
        Vector3d[] r = new Vector3d[n], normal = new Vector3d[n], t1 = new Vector3d[n], t2 = new Vector3d[n];
        double[] aN = new double[n], aT1 = new double[n], aT2 = new double[n], k = new double[n], c = new double[n];
        double[] springs = new double[n], damps = new double[n], bumps = new double[n], f1 = new double[n], f2 = new double[n];
        double[] ease = new double[n], hold1 = new double[n], hold2 = new double[n], comingIn = new double[n];
        boolean[] bottomed = new boolean[n];
        double stiffness = 0;
        for (int i = 0; i < n; i++) {
            Contact contact = contacts.get(i);
            r[i] = new Vector3d(contact.at()).sub(middle);
            normal[i] = new Vector3d(contact.normal()).normalize();
            t1[i] = across(normal[i]);
            t2[i] = new Vector3d(normal[i]).cross(t1[i]).normalize();
            aN[i] = feltMass(invMass, invInertia, turn, r[i], normal[i]);
            aT1[i] = feltMass(invMass, invInertia, turn, r[i], t1[i]);
            aT2[i] = feltMass(invMass, invInertia, turn, r[i], t2[i]);
            k[i] = contact.leg().spring();
            stiffness += k[i] * h * h * aN[i];
            comingIn[i] = -pointSpeed(v, spin, r[i], contact.groundSpeed()).dot(normal[i]);
            bottomed[i] = contact.in() >= contact.travel();
            ease[i] = bottomed[i] ? Math.min(EASE * (contact.in() - contact.travel()) / h, EASE_MOST) : 0;
        }
        double soften = stiffness > STIFFEST ? STIFFEST / stiffness : 1, together = 0;
        for (int i = 0; i < n; i++) {
            k[i] *= soften;
            together += k[i];
        }
        double perSpring = Math.sqrt(1 / (invMass * together));
        for (int i = 0; i < n; i++) {
            Contact contact = contacts.get(i);
            c[i] = 2 * contact.leg().dampingRatio() * k[i] * perSpring;
            springs[i] = k[i] * Math.min(contact.in(), contact.travel()) * h;
            push(v, spin, invMass, invInertia, turn, r[i], new Vector3d(normal[i]).mul(springs[i]));
            Vector3d planted = planted(contact);
            if (planted != null) {
                var onCraft = contact.leg().anchorOnCraft;
                Vector3d slip = (onCraft == null ? new Vector3d(contact.at()) : craft.logicalPose().transformPosition(new Vector3d(onCraft))).sub(planted);
                if (slip.length() > 0.5) contact.leg().anchor = null;
                else {
                    hold1[i] = Math.clamp(-HOLD * slip.dot(t1[i]) / h, -HOLD_MOST, HOLD_MOST);
                    hold2[i] = Math.clamp(-HOLD * slip.dot(t2[i]) / h, -HOLD_MOST, HOLD_MOST);
                }
            }
        }
        for (int pass = 0; pass < PASSES; pass++) {
            for (int i = 0; i < n; i++) {
                Vector3d ground = contacts.get(i).groundSpeed();
                double out = pointSpeed(v, spin, r[i], ground).dot(normal[i]);
                double more = (-c[i] * h * out - damps[i]) / (1 + c[i] * h * aN[i]);
                double damp = Math.max(damps[i] + more, -(springs[i] + bumps[i]));
                push(v, spin, invMass, invInertia, turn, r[i], new Vector3d(normal[i]).mul(damp - damps[i]));
                damps[i] = damp;
                if (bottomed[i]) {
                    out = pointSpeed(v, spin, r[i], ground).dot(normal[i]);
                    double bump = Math.max(0, bumps[i] + (ease[i] - out) / aN[i]);
                    push(v, spin, invMass, invInertia, turn, r[i], new Vector3d(normal[i]).mul(bump - bumps[i]));
                    bumps[i] = bump;
                }
                double most = contacts.get(i).grip() * Math.max(0, springs[i] + damps[i] + bumps[i]);
                Vector3d slide = pointSpeed(v, spin, r[i], ground);
                double g1 = f1[i] + (hold1[i] - slide.dot(t1[i])) / aT1[i], g2 = f2[i] + (hold2[i] - slide.dot(t2[i])) / aT2[i];
                double length = Math.sqrt(g1 * g1 + g2 * g2);
                if (length > most) {
                    g1 *= most / length;
                    g2 *= most / length;
                }
                push(v, spin, invMass, invInertia, turn, r[i], new Vector3d(t1[i]).mul(g1 - f1[i]).fma(g2 - f2[i], t2[i]));
                f1[i] = g1;
                f2[i] = g2;
            }
        }
        var group = craft.getOrCreateQueuedForceGroup(ForceGroups.PROPULSION.get());
        boolean any = false;
        for (int i = 0; i < n; i++) {
            Contact contact = contacts.get(i);
            LandingStrutBlockEntity leg = contact.leg();
            double along = springs[i] + damps[i] + bumps[i];
            Vector3d impulse = new Vector3d(normal[i]).mul(along).fma(f1[i], t1[i]).fma(f2[i], t2[i]);
            if (impulse.lengthSquared() > 0) {
                any = true;
                group.applyAndRecordPointForce(contact.local(), turn.transformInverse(new Vector3d(impulse)));
                if (contact.other() != null && contact.otherLocal() != null && !CraftGravity.exempt(contact.other())) {
                    var otherHandle = system.getPhysicsHandle(contact.other());
                    if (otherHandle != null && otherHandle.isValid()) {
                        Quaterniond otherTurn = new Quaterniond(contact.other().logicalPose().orientation());
                        contact.other().getOrCreateQueuedForceGroup(ForceGroups.PROPULSION.get())
                                .applyAndRecordPointForce(contact.otherLocal(), otherTurn.transformInverse(new Vector3d(impulse).negate()));
                        otherHandle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                    }
                }
            }
            double most = contact.grip() * Math.max(0, along);
            boolean sliding = Math.sqrt(f1[i] * f1[i] + f2[i] * f2[i]) >= most * 0.999 && most > 0;
            if (leg.anchor == null || sliding) plant(contact);
            if (!leg.grounded && comingIn[i] > 1.5) heard(level, contact.at(), Sound.TOUCHDOWN, leg.size());
            if (bottomed[i] && !leg.bottomed && comingIn[i] > 1.5) heard(level, contact.at(), Sound.BOTTOMED, leg.size());
            leg.grounded = true;
            leg.bottomed = bottomed[i];
            leg.force = Math.max(0, along) / h;
            leg.load = contact.in() / Math.max(1.0E-3, contact.travel());
        }
        if (any) handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
    }

    private static Vector3d vector(Vec3 v) { return new Vector3d(v.x, v.y, v.z); }
    private static Vector3d pointSpeed(Vector3d v, Vector3d spin, Vector3d r, Vector3d ground) {
        return new Vector3d(spin).cross(r).add(v).sub(ground);
    }
    private static double feltMass(double invMass, Matrix3dc invInertia, Quaterniond turn, Vector3d r, Vector3d d) {
        Vector3d arm = new Vector3d(r).cross(d);
        return invMass + arm.dot(turnedInverseInertia(invInertia, turn, arm));
    }
    private static Vector3d turnedInverseInertia(Matrix3dc invInertia, Quaterniond turn, Vector3d along) {
        Vector3d local = turn.transformInverse(new Vector3d(along));
        invInertia.transform(local);
        return turn.transform(local);
    }
    private static void push(Vector3d v, Vector3d spin, double invMass, Matrix3dc invInertia, Quaterniond turn, Vector3d r, Vector3d impulse) {
        v.fma(invMass, impulse);
        spin.add(turnedInverseInertia(invInertia, turn, new Vector3d(r).cross(impulse)));
    }
    private static Vector3d across(Vector3d normal) {
        Vector3d other = Math.abs(normal.y) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(1, 0, 0);
        return other.cross(normal).normalize();
    }

    @Nullable private static Vector3d planted(Contact contact) {
        LandingStrutBlockEntity leg = contact.leg();
        if (leg.anchor == null) return null;
        UUID on = contact.other() == null ? null : contact.other().getUniqueId();
        if (on == null ? leg.anchorCraft != null : !on.equals(leg.anchorCraft)) {
            leg.anchor = null;
            return null;
        }
        return contact.other() == null ? new Vector3d(leg.anchor) : contact.other().logicalPose().transformPosition(new Vector3d(leg.anchor));
    }
    private static void plant(Contact contact) {
        LandingStrutBlockEntity leg = contact.leg();
        leg.anchorOnCraft = new Vector3d(contact.local());
        if (contact.other() == null) {
            leg.anchor = new Vector3d(contact.at());
            leg.anchorCraft = null;
        } else {
            leg.anchor = contact.other().logicalPose().transformPositionInverse(new Vector3d(contact.at()));
            leg.anchorCraft = contact.other().getUniqueId();
        }
    }

    private enum Sound { TOUCHDOWN, BOTTOMED }
    private record Heard(ServerLevel level, Vector3d at, Sound sound, LandingStrutBlock.Size size) {}
    private record Broken(ServerLevel level, LandingStrutBlockEntity leg, Vector3d at, double speed) {}
    private static final List<Heard> HEARD = new ArrayList<>();
    private static final List<Broken> BROKEN = new ArrayList<>();
    public static int broken;

    private static void heard(ServerLevel level, Vector3d at, Sound sound, LandingStrutBlock.Size size) {
        if (HEARD.size() < 64) HEARD.add(new Heard(level, new Vector3d(at), sound, size));
    }
    private static void breakOff(ServerLevel level, Contact contact, double speed) {
        contact.leg().broken = true;
        lift(contact.leg());
        BROKEN.add(new Broken(level, contact.leg(), new Vector3d(contact.at()), speed));
    }

    private static void tick(ServerTickEvent.Post event) {
        if (!HEARD.isEmpty()) {
            for (Heard heard : List.copyOf(HEARD)) {
                float pitch = heard.size() == LandingStrutBlock.Size.SMALL ? 1.3f : heard.size() == LandingStrutBlock.Size.MEDIUM ? 1.0f : 0.75f;
                if (heard.sound() == Sound.TOUCHDOWN)
                    heard.level().playSound(null, heard.at().x, heard.at().y, heard.at().z, SoundEvents.NETHERITE_BLOCK_STEP, SoundSource.BLOCKS, 0.9f, pitch);
                else heard.level().playSound(null, heard.at().x, heard.at().y, heard.at().z, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.35f, pitch + 0.5f);
            }
            HEARD.clear();
        }
        if (BROKEN.isEmpty()) return;
        for (Broken lost : List.copyOf(BROKEN)) {
            LandingStrutBlockEntity leg = lost.leg();
            BlockPos pos = leg.getBlockPos();
            ServerLevel level = lost.level();
            BlockState state = level.getBlockState(pos);
            boolean there = state.getBlock() instanceof LandingStrutBlock;
            LandingStrutBlock.Size size = leg.size();
            if (there) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            broken++;
            Vector3d at = lost.at();
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, there ? state : leg.getBlockState()), at.x, at.y, at.z, 16, 0.3, 0.3, 0.3, 0.2);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_BREAK, SoundSource.BLOCKS, 0.8f, 0.8f);
            var message = Component.translatable("message.beyondthecosmos.leg_broke", leg.getBlockState().getBlock().getName(),
                    String.format(Locale.ROOT, "%.0f", lost.speed()), String.format(Locale.ROOT, "%.0f", size.breaksAt));
            for (ServerPlayer player : level.players())
                if (player.position().distanceToSqr(at.x, at.y, at.z) < 96 * 96) player.displayClientMessage(message, true);
            BeyondTheCosmos.LOGGER.info("Landing leg broke off: {} at {} came onto its bump stop at {} blocks a second (takes {})", size.id,
                    pos.toShortString(), String.format(Locale.ROOT, "%.1f", lost.speed()), size.breaksAt);
        }
        BROKEN.clear();
    }

    private SableLandingStruts() {}
}
