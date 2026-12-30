package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.compat.FlywheelSpaceSun;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.client.space.PackSkyLayer;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceSunShadows;
import com.beyondthecosmos.client.space.SpaceSunlight;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosCommand;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.sable.CraftGravity;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.joml.Vector3d;

final class SpaceLightSmoke {
    private static int step = -1, ticks, mark, view;
    private static final List<String> FAILURES = new ArrayList<>();
    private static volatile String serverFailure;
    private static Vec3 sun;
    private static BlockPos plain, shaded, lamp, craftAt, golemAt;
    private static Vec3 perp, side;
    private static final List<View> VIEWS = new ArrayList<>();
    private static final Map<String, Double> SEEN = new LinkedHashMap<>();
    private static boolean pack;
    private static double[] probeAt;

    private record View(String name, Vec3 eye, Vec3 target, Vec3 probe, AABB box) {
        View(String name, Vec3 eye, Vec3 target, Vec3 probe) { this(name, eye, target, probe, null); }
    }
    private static double[] boxAt;
    private static final boolean CREATE = ModList.get().isLoaded("create");
    private static BlockPos cogAt, craftCogAt;
    private static Direction cogToward;
    private static volatile String cogSpeeds = "not read";
    private record Ring(Vec3 centre, Vec3 axis) {
        List<Vec3> points() {
            Vec3 u = axis.cross(Math.abs(axis.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), v = axis.cross(u).normalize();
            var out = new ArrayList<Vec3>();
            for (int k = 0; k < 8; k++) {
                double a = Math.toRadians(22.5 + 45 * k);
                out.add(centre.add(u.scale(0.5 * Math.cos(a))).add(v.scale(0.5 * Math.sin(a))));
            }
            return out;
        }
    }
    private static final Map<String, Ring> RINGS = new HashMap<>();
    private static List<double[]> ringAt;
    private static Vec3 particleAt, particleShadedAt;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (serverFailure != null) { fail(serverFailure); serverFailure = null; }
        var player = game.player;
        if (player == null || game.level == null) return false;
        int t = mark > 0 ? ticks - mark : -1;
        switch (step) {
            case -1 -> {
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next("far out from Earth: a scene built across the Sun's beams");
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 0 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    long time = p.level().getGameTime();
                    Vec3 middle = CelestialBodies.EARTH.center(time), from = CosmosCommand.before(CelestialBodies.EARTH, 20, time).subtract(middle);
                    Vec3 flat = new Vec3(from.x, 0, from.z).normalize().scale(CelestialBodies.EARTH.halfSize() * 20);
                    farPlace = new Vec3(middle.x + flat.x, 140, middle.z + flat.z);
                    floatAt(p, new Vec3(middle.x + flat.x, 100, middle.z + flat.z));
                });
                if (!arrived(0)) break;
                if (t == 60) {
                    pack = ShaderPacks.inUse();
                    say("in space; shader pack %s; this mod's light %s; the Sun drawn toward %s; %.2f of it shows past the worlds; planetshine %.4f from %s",
                            pack ? "on (" + ShaderPacks.packName() + ")" : "off", SpaceSunlight.on() ? "on" : "off", fmt(currentSun(game)),
                            SpaceSunlight.sunShare(), SpaceSunlight.shineLevel(), SpaceSunlight.shineFrom());
                    if (!pack && !SpaceSunlight.on()) fail("With no shader pack this mod's light must be on in space");
                    if (pack && SpaceSunlight.on()) fail("Under a shader pack this mod's light must be off (the pack lights space)");
                    if (!pack && SpaceSunlight.sunShare() < 0.99) fail("Far out from Earth all of the Sun must show: " + SpaceSunlight.sunShare());
                    if (!pack && SpaceSunlight.shineLevel() > 0.002) fail("Far out from Earth there must be next to no planetshine: " + SpaceSunlight.shineLevel());
                    if (pack) say("the pack's planetshine (PackSkyLayer): %s", shineOf(PackSkyLayer.shine()));
                    if (pack && PackSkyLayer.shine().level() > 0.002) fail("Far out from Earth the pack must get next to no planetshine: " + shineOf(PackSkyLayer.shine()));
                    if (CREATE) {
                        String backend = flywheelBackend();
                        say("Flywheel (Create's moving parts): backend %s; its shader carries this light: %s", backend, FlywheelSpaceSun.patched());
                        if (!pack && !backend.startsWith("on")) fail("Flywheel must draw Create's moving parts here (its backend is " + backend + ")");
                        if (!pack && !FlywheelSpaceSun.patched()) fail("Flywheel's shader must carry the light in space");
                    } else say("Create is not installed: no machines in the scene (Flywheel's shader patched: %s)", FlywheelSpaceSun.patched());
                    build(player.position());
                }
                if (t == 80 && CREATE) CosmosClientSmoke.server(p -> {
                    BlockPos a = craftCogAt, b = craftCogAt.relative(cogToward, -6);
                    var source = p.server.createCommandSourceStack().withLevel(p.serverLevel()).withPermission(4).withSuppressedOutput();
                    p.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                            Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
                            Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ())));
                });
                if (t == 80) CosmosClientSmoke.server(SpaceLightSmoke::pinCraft);
                if (t == 110 && CREATE) CosmosClientSmoke.server(SpaceLightSmoke::cogsTurning);
                if (t == 120) { view = 0; lookTicks = 0; next("each part looked at face on"); }
            }
            case 1 -> {
                if (looks(game)) {
                    judgeScene();
                    next("close over Earth's day side: planetshine on the face toward Earth");
                }
            }
            case 2 -> {
                if (nearEarth(game, 1)) next("over Earth's night side, in its shadow: everything black");
            }
            case 3 -> {
                if (nearEarth(game, -1)) next("a closed cabin made a craft, the player in it: its inside dark standing still and at 100 blocks a second");
            }
            case 4 -> {
                if (cabin(game)) next("done");
            }
            case 5 -> {
                return finish(game);
            }
            default -> {}
        }
        return false;
    }

    private static Vec3 currentSun(Minecraft game) {
        if (SpaceSunlight.on()) {
            var s = SpaceSunlight.sun();
            return new Vec3(s.x, s.y, s.z);
        }
        double time = game.level.getGameTime();
        Vec3 eye = SpaceFrame.toTrue(game.player.position(), time);
        return CosmosClientSmoke.nightSunAt(PackSkyLayer.edition(), time, game.level.getDayTime(), eye);
    }

    private static void build(Vec3 at) {
        Minecraft game = Minecraft.getInstance();
        sun = currentSun(game);
        Vec3 up = Math.abs(sun.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        perp = sun.cross(up).normalize();
        side = sun.cross(perp).normalize();
        BlockPos origin = BlockPos.containing(at);
        plain = BlockPos.containing(at.add(perp.scale(14)));
        shaded = BlockPos.containing(at.add(perp.scale(-14)));
        lamp = BlockPos.containing(at.add(side.scale(14)));
        craftAt = BlockPos.containing(at.add(side.scale(-14)));
        golemAt = BlockPos.containing(at.add(perp.scale(-14)).add(side.scale(-10)));
        cogAt = BlockPos.containing(at.add(perp.scale(-7)).add(side.scale(-7)));
        craftCogAt = BlockPos.containing(at.add(perp.scale(7)).add(side.scale(-7)));
        particleAt = at.add(perp.scale(-3)).add(side.scale(-3));
        Vec3 s = sun;
        Direction away = faceAway(s), toward = away.getOpposite();
        cogToward = toward;
        particleShadedAt = Vec3.atLowerCornerOf(shaded).add(1.5, 1.5, 1.5).add(s.scale(2.5)).add(perp.scale(3));
        say("the scene: player at %s, the Sun toward %s (its face %s, away %s); cubes at %s (plain), %s (behind a plate), %s (a lamp), %s (a craft), a golem at %s",
                origin.toShortString(), fmt(s), toward, away, plain.toShortString(), shaded.toShortString(), lamp.toShortString(), craftAt.toShortString(), golemAt.toShortString());
        CosmosClientSmoke.server(p -> {
            ServerLevel level = p.serverLevel();
            BlockState white = Blocks.WHITE_CONCRETE.defaultBlockState();
            p.getInventory().setItem(p.getInventory().selected, new ItemStack(Items.WHITE_CONCRETE));
            cube(level, plain, white);
            cube(level, shaded, white);
            cube(level, lamp, white);
            cube(level, craftAt, white);
            Vec3 c = Vec3.atLowerCornerOf(shaded).add(1.5, 1.5, 1.5).add(s.scale(9));
            Vec3 a = s.cross(Math.abs(s.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), b = s.cross(a).normalize();
            for (double u = -5.5; u <= 5.5; u += 0.4) for (double v = -5.5; v <= 5.5; v += 0.4) {
                if (u * u + v * v > 30.25) continue;
                level.setBlockAndUpdate(BlockPos.containing(c.add(a.scale(u)).add(b.scale(v))), Blocks.BLACK_CONCRETE.defaultBlockState());
            }
            Direction tangent = away.getAxis() == Direction.Axis.Y ? Direction.EAST : Direction.UP;
            BlockPos glow = centre(lamp).relative(away, 3).relative(tangent, 2);
            level.setBlockAndUpdate(glow, Blocks.GLOWSTONE.defaultBlockState());
            IronGolem golem = EntityType.IRON_GOLEM.create(level);
            if (golem != null) {
                golem.moveTo(golemAt.getX() + 0.5, golemAt.getY(), golemAt.getZ() + 0.5, 0, 0);
                golem.setNoAi(true);
                golem.setNoGravity(true);
                golem.setInvulnerable(true);
                level.addFreshEntity(golem);
            } else serverFailure = "The golem could not be made";
            var source = p.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
            p.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                    craftAt.getX(), craftAt.getY(), craftAt.getZ(), craftAt.getX() + 2, craftAt.getY() + 2, craftAt.getZ() + 2));
            if (CREATE) {
                machine(p, level, cogAt, toward);
                machine(p, level, craftCogAt, toward);
            }
        });
        VIEWS.clear();
        RINGS.clear();
        VIEWS.add(face("plain-sunward", plain, toward));
        VIEWS.add(awayFace("plain-away", plain, away));
        VIEWS.add(face("shaded-sunward", shaded, toward));
        VIEWS.add(face("lamp-away", lamp, away));
        VIEWS.add(face("craft-sunward", craftAt, toward));
        VIEWS.add(awayFace("craft-away", craftAt, away));
        Vec3 axle = Vec3.atLowerCornerOf(toward.getNormal());
        Vec3 lateral = axle.cross(Math.abs(axle.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        if (CREATE) for (String kind : List.of("cog", "craftcog")) {
            Vec3 mid = Vec3.atCenterOf(kind.equals("cog") ? cogAt : craftCogAt);
            ringView(kind + "-sunward", mid.add(axle.scale(3)).add(lateral.scale(2)), mid, new Ring(mid.add(axle.scale(0.1)), axle));
            ringView(kind + "-away", mid.subtract(axle.scale(3)).add(lateral.scale(1.5)), mid, new Ring(mid.subtract(axle.scale(0.1)), axle));
            ringView(kind + "-away-before", mid.subtract(axle.scale(3)).add(lateral.scale(1.5)), mid, new Ring(mid.subtract(axle.scale(0.1)), axle));
        }
        if (pack && CREATE) {
            Vec3 across = s.subtract(axle.scale(s.dot(axle)));
            Vec3 aside = across.lengthSqr() < 1.0E-6 ? lateral : across.normalize().scale(-1);
            Vec3 onFace = Vec3.atCenterOf(cogAt).subtract(axle.scale(0.1)).add(aside.scale(0.4));
            VIEWS.add(new View("cog-away-sunline", onFace.subtract(s.scale(2.5)), onFace, onFace));
        }
        if (CREATE) {
            Vec3 machineMid = Vec3.atCenterOf(craftCogAt).subtract(axle.scale(2.5));
            Vec3 machineEye = machineMid.add(axle.scale(4)).add(lateral.scale(5)).add(0, 2, 0);
            VIEWS.add(new View("craftcog-overview", machineEye, machineMid, null));
            VIEWS.add(new View("craftcog-overview-before", machineEye, machineMid, null));
        }
        VIEWS.add(new View("particle-sunward", particleAt.add(s.scale(4)).add(perp.scale(2.5)), particleAt, particleAt));
        VIEWS.add(new View("particle-away", particleAt.subtract(s.scale(4)).add(perp.scale(2.5)), particleAt, particleAt));
        VIEWS.add(new View("particle-away-before", particleAt.subtract(s.scale(4)).add(perp.scale(2.5)), particleAt, particleAt));
        VIEWS.add(new View("particle-shaded", particleShadedAt.add(s.scale(4)).add(perp.scale(-2.5)), particleShadedAt, particleShadedAt));
        VIEWS.add(new View("particle-shaded-before", particleShadedAt.add(s.scale(4)).add(perp.scale(-2.5)), particleShadedAt, particleShadedAt));
        Vec3 g = Vec3.atLowerCornerOf(golemAt).add(0.5, 1.6, 0.5);
        var golemBox = new AABB(golemAt.getX() + 0.5 - 0.7, golemAt.getY(), golemAt.getZ() + 0.5 - 0.7,
                golemAt.getX() + 0.5 + 0.7, golemAt.getY() + 2.7, golemAt.getZ() + 0.5 + 0.7);
        VIEWS.add(new View("golem-sunward", g.add(s.scale(4.5)).add(perp.scale(2.5)), g, g, golemBox));
        VIEWS.add(new View("golem-away", g.subtract(s.scale(2.25)), g, g, golemBox));
        Vec3 normal = Vec3.atLowerCornerOf(toward.getNormal());
        Vec3 face = Vec3.atLowerCornerOf(plain).add(1.5, 1.5, 1.5).add(normal.scale(1.5));
        VIEWS.add(new View("own-shadow", face.add(s.scale(4 / Math.max(0.3, s.dot(normal)))), face, face));
        Vec3 open = at.add(perp.scale(-4)).add(side.scale(-4));
        VIEWS.add(new View("hand-sun-behind", open, open.subtract(s.scale(10)), null));
        VIEWS.add(new View("hand-sun-ahead", open, open.add(s.scale(10)), null));
        Vec3 middle = at.add(perp.scale(-4));
        VIEWS.add(new View("overview", middle.add(side.scale(24)).add(perp.scale(-10)).add(s.scale(10)), middle, null));
        VIEWS.add(new View("overview-sunward", at.add(s.scale(26)).add(side.scale(6)), at, null));
        VIEWS.add(new View("overview-sunward-before", at.add(s.scale(26)).add(side.scale(6)), at, null));
        VIEWS.add(new View("frames-on", at.add(s.scale(26)).add(side.scale(6)), at, null));
        VIEWS.add(new View("frames-off", at.add(s.scale(26)).add(side.scale(6)), at, null));
    }

    private static void pinCraft(ServerPlayer p) {
        var crafts = SubLevelContainer.getContainer(p.serverLevel());
        Vec3 middle = Vec3.atLowerCornerOf(craftAt).add(1.5, 1.5, 1.5);
        if (crafts != null) for (var any : crafts.getAllSubLevels()) {
            if (!(any instanceof ServerSubLevel sub) || sub.logicalPose().position().distance(middle.x, middle.y, middle.z) > 3) continue;
            CraftGravity.exempt(sub, true);
            var handle = RigidBodyHandle.of(sub);
            handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
            handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate(), handle.getAngularVelocity(new Vector3d()).negate());
            var at = sub.logicalPose().position();
            say("the craft held still where it was built: its middle %.2f blocks from it", at.distance(middle.x, middle.y, middle.z));
            return;
        }
        serverFailure = "The scene's cube must have become a craft";
    }

    private static void cube(ServerLevel level, BlockPos corner, BlockState state) {
        for (BlockPos each : BlockPos.betweenClosed(corner, corner.offset(2, 2, 2))) level.setBlockAndUpdate(each, state);
    }

    private static void machine(ServerPlayer p, ServerLevel level, BlockPos cog, Direction toward) {
        String axis = toward.getAxis().getName();
        var source = p.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        BiConsumer<BlockPos, String> set = (at, state) -> p.server.getCommands().performPrefixedCommand(source,
                String.format(Locale.ROOT, "setblock %d %d %d %s", at.getX(), at.getY(), at.getZ(), state));
        set.accept(cog, "create:large_cogwheel[axis=" + axis + "]");
        for (int k = 1; k <= 5; k++) set.accept(cog.relative(toward, -k), "create:shaft[axis=" + axis + "]");
        set.accept(cog.relative(toward, -6), "create:creative_motor[facing=" + toward.getName() + "]");
        if (!BuiltInRegistries.BLOCK.getKey(level.getBlockState(cog).getBlock()).toString().equals("create:large_cogwheel"))
            serverFailure = "The large cogwheel could not be placed at " + cog.toShortString();
    }

    private static void cogsTurning(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        float inSpace = speed(level, cogAt), onCraft = Float.NaN;
        var crafts = SubLevelContainer.getContainer(level);
        ServerSubLevel sub = null;
        Vec3 middle = Vec3.atCenterOf(craftCogAt.relative(cogToward, -3));
        if (crafts != null) for (var any : crafts.getAllSubLevels())
            if (any instanceof ServerSubLevel found && found.logicalPose().position().distance(middle.x, middle.y, middle.z) < 6) sub = found;
        if (sub != null) {
            CraftGravity.exempt(sub, true);
            var plot = sub.logicalPose().transformPositionInverse(new Vector3d(craftCogAt.getX() + 0.5, craftCogAt.getY() + 0.5, craftCogAt.getZ() + 0.5));
            onCraft = speed(level, BlockPos.containing(plot.x(), plot.y(), plot.z()));
        }
        cogSpeeds = String.format(Locale.ROOT, "%.1f rpm in space, %.1f on the craft%s", inSpace, onCraft, sub == null ? " (no craft found)" : "");
        if (sub == null) serverFailure = "The cogwheel's machine must have become a craft";
        else if (!(Math.abs(onCraft) > 0.5)) serverFailure = "The creative motor must turn the cogwheel on the craft: " + cogSpeeds;
        if (!(Math.abs(inSpace) > 0.5)) serverFailure = "The creative motor must turn the cogwheel in space: " + cogSpeeds;
    }

    private static float speed(ServerLevel level, BlockPos at) {
        var entity = level.getBlockEntity(at);
        if (entity == null) return Float.NaN;
        var tag = entity.saveWithoutMetadata(level.registryAccess());
        return tag.contains("Speed") ? tag.getFloat("Speed") : Float.NaN;
    }

    private static String flywheelBackend() {
        try {
            Class<?> manager = Class.forName("dev.engine_room.flywheel.api.backend.BackendManager");
            boolean on = (boolean) manager.getMethod("isBackendOn").invoke(null);
            return (on ? "on: " : "off: ") + manager.getMethod("currentBackend").invoke(null);
        } catch (ReflectiveOperationException | LinkageError | ClassCastException none) {
            return "unknown (" + none + ")";
        }
    }

    private static void marker(Minecraft game, Vec3 at) {
        game.particleEngine.createParticle(new BlockParticleOption(ParticleTypes.BLOCK_MARKER,
                Blocks.WHITE_CONCRETE.defaultBlockState()), at.x, at.y, at.z, 0, 0, 0);
    }

    private static void ringView(String name, Vec3 eye, Vec3 target, Ring ring) {
        VIEWS.add(new View(name, eye, target, null));
        RINGS.put(name, ring);
    }
    private static BlockPos centre(BlockPos corner) { return corner.offset(1, 1, 1); }
    private static Direction faceAway(Vec3 s) {
        Direction best = Direction.DOWN;
        double least = 2;
        for (Direction d : Direction.values()) {
            double dot = d.getStepX() * s.x + d.getStepY() * s.y + d.getStepZ() * s.z;
            if (dot < least) { least = dot; best = d; }
        }
        return best;
    }
    private static View face(String name, BlockPos corner, Direction face) {
        Vec3 c = Vec3.atLowerCornerOf(corner).add(1.5, 1.5, 1.5), n = Vec3.atLowerCornerOf(face.getNormal());
        Vec3 on = c.add(n.scale(1.5));
        Vec3 off = Math.abs(n.y) > 0.5 ? new Vec3(2.5, 0, 0.3) : new Vec3(0, 0.3, 0).add(n.cross(new Vec3(0, 1, 0)).normalize().scale(2.5));
        return new View(name, on.add(n.scale(4)).add(off), on, on);
    }
    private static View awayFace(String name, BlockPos corner, Direction face) {
        Vec3 c = Vec3.atLowerCornerOf(corner).add(1.5, 1.5, 1.5), n = Vec3.atLowerCornerOf(face.getNormal());
        Vec3 on = c.add(n.scale(1.5));
        double out = Math.max(0.3, -sun.dot(n));
        return new View(name, on.subtract(sun.scale(2.5 / out)), on, on);
    }

    private static int lookTicks;
    private static boolean looks(Minecraft game) {
        if (view >= VIEWS.size()) return true;
        View v = VIEWS.get(view);
        int k = ++lookTicks;
        if (v.name().startsWith("frames-")) {
            if (frames(game, v, k)) { view++; lookTicks = 0; }
            return false;
        }
        if (k == 1) CosmosClientSmoke.server(p -> lookFrom(p, v.eye(), v.target()));
        boolean before = v.name().endsWith("-before");
        if (before && k == 1) CosmosClientConfig.SPACE_SUNLIGHT.set(false);
        if (before && k == 18 && SpaceSunlight.on()) fail("With the setting off this mod's light must be off");
        if (v.name().startsWith("particle-") && (k == 1 || k == 8 || k == 15)) marker(game, v.target());
        if (k == 20) {
            if (v.name().startsWith("hand-")) CosmosClientSmoke.captureWithGui("spacelight-" + v.name() + ".png");
            else CosmosClientSmoke.capture("spacelight-" + v.name() + ".png");
            if (!pack && !before && v.name().contains("cog")) {
                int lag = SpaceSunlight.frame() - FlywheelSpaceSun.litFrame();
                if (FlywheelSpaceSun.litFrame() < 0 || lag > 5)
                    fail(v.name() + ": Flywheel's programs must be lit by the Sun in space (last lit " + lag + " frames ago, "
                            + FlywheelSpaceSun.carrying() + " programs carry the light)");
            }
        }
        if (k == 22) {
            probeAt = v.probe() == null ? null : CosmosClientSmoke.screenPoint(v.probe());
            boxAt = v.box() == null ? null : screenBox(v.box());
            Ring ring = RINGS.get(v.name());
            ringAt = null;
            if (ring != null) {
                ringAt = new ArrayList<>();
                for (Vec3 point : ring.points()) {
                    double[] on = CosmosClientSmoke.screenPoint(point);
                    if (on != null) ringAt.add(on);
                }
            }
        }
        if (k == 34 && ringAt != null) {
            BufferedImage image = shot(game, "spacelight-" + v.name() + ".png");
            var values = new ArrayList<Double>();
            for (double[] at : ringAt) {
                double b = patch(image, at);
                if (b >= 0) values.add(b);
            }
            values.sort(null);
            double b = values.size() < 5 ? -1 : values.get(values.size() / 2);
            SEEN.put(v.name(), b);
            say("%s: the wheel's face, the median of %d points round its axle %.1f of 255 (each: %s)", v.name(), values.size(), b,
                    values.stream().map(x -> String.format(Locale.ROOT, "%.0f", x)).toList());
            if (b < 0) fail(v.name() + ": the shot was not taken or the wheel was off the screen");
        }
        if (k == 34) {
            if (v.name().startsWith("hand-")) {
                BufferedImage image = shot(game, "spacelight-" + v.name() + ".png");
                double[] r = image == null ? null : new double[] {image.getWidth() * 0.70, image.getHeight() * 0.84, image.getWidth() * 0.98, image.getHeight() * 0.99};
                double bright = brightestQuarter(image, r), middle = median(image, r);
                SEEN.put(v.name(), v.name().endsWith("behind") ? bright : middle);
                say("%s: where the held block is drawn, its brightest quarter %.1f, its median %.1f", v.name(), bright, middle);
            }
            if (v.probe() != null) {
                BufferedImage image = shot(game, "spacelight-" + v.name() + ".png");
                double b = boxAt == null || v.name().endsWith("-away") ? patch(image, probeAt) : brightestQuarter(image, boxAt);
                SEEN.put(v.name(), b);
                say("%s: %.1f of 255 at %s", v.name(), b, probeAt == null ? "nowhere" : String.format(Locale.ROOT, "%.0f, %.0f", probeAt[0], probeAt[1]));
                if (b < 0) fail(v.name() + ": the shot was not taken or the point was off the screen");
                if (!pack && (v.name().equals("plain-sunward") || v.name().equals("shaded-sunward") || v.name().equals("golem-sunward") || v.name().equals("own-shadow"))) {
                    var picture = game.gameDirectory.toPath().resolve("screenshots").resolve("spacelight-map-" + v.name() + ".png");
                    for (String line : SpaceSunShadows.dump(picture, game.gameRenderer.getMainCamera().getPosition(), List.of(v.probe())))
                        say("%s shadow map: %s", v.name(), line);
                }
            }
            if (before) CosmosClientConfig.SPACE_SUNLIGHT.set(true);
            view++;
            lookTicks = 0;
        }
        return false;
    }

    private static int savedLimit;
    private static boolean savedVsync;
    private static final List<Integer> FPS = new ArrayList<>();
    private static boolean frames(Minecraft game, View v, int k) {
        boolean off = v.name().endsWith("-off");
        if (k == 1) {
            CosmosClientSmoke.server(p -> lookFrom(p, v.eye(), v.target()));
            if (off) CosmosClientConfig.SPACE_SUNLIGHT.set(false);
            savedLimit = game.options.framerateLimit().get();
            savedVsync = game.options.enableVsync().get();
            game.options.framerateLimit().set(260);
            game.options.enableVsync().set(false);
            game.getWindow().updateVsync(false);
            FPS.clear();
        }
        if (k > 60 && k % 20 == 0) FPS.add(game.getFps());
        if (k < 200) return false;
        double mean = FPS.stream().mapToInt(Integer::intValue).average().orElse(-1);
        SEEN.put(v.name(), mean);
        say("frame rate with this mod's light %s: %.0f fps (each second: %s)", off ? "off" : "on", mean, FPS);
        game.options.framerateLimit().set(savedLimit);
        game.options.enableVsync().set(savedVsync);
        game.getWindow().updateVsync(savedVsync);
        if (off) {
            CosmosClientConfig.SPACE_SUNLIGHT.set(true);
            double on = seen("frames-on");
            say("the light's cost in this scene: %.0f fps on against %.0f off (%.2f ms a frame)", on, mean, on > 0 && mean > 0 ? 1000 / on - 1000 / mean : -1);
        }
        return true;
    }

    private static void judgeScene() {
        if (!pack) say("the Sun's shadow map: %d drawn, %d stage calls, ready %s, its nearest depth %.4f",
                SpaceSunShadows.drawn, SpaceSunShadows.calls,
                SpaceSunShadows.readyNow(), SpaceSunShadows.nearest());
        double sunward = seen("plain-sunward"), away = seen("plain-away"), shadedFace = seen("shaded-sunward"), lamp = seen("lamp-away"),
                craftSun = seen("craft-sunward"), craftAway = seen("craft-away"), golemSun = seen("golem-sunward"), golemAway = seen("golem-away");
        say("the scene: plain cube %.1f toward the Sun, %.1f away; behind the plate %.1f; by the lamp %.1f; the craft %.1f and %.1f; the golem %.1f and %.1f",
                sunward, away, shadedFace, lamp, craftSun, craftAway, golemSun, golemAway);
        if (!(sunward > away + 40)) fail("The cube's face toward the Sun must be far brighter than its face away: " + sunward + " against " + away);
        if (!(craftSun > craftAway + 40)) fail("The craft's face toward the Sun must be far brighter than its face away: " + craftSun + " against " + craftAway);
        if (!(golemSun > golemAway + 20)) fail("The golem must be brighter from the Sun's side than from behind: " + golemSun + " against " + golemAway);
        double cogSun = seen("cog-sunward"), cogAway = seen("cog-away"), cogOff = seen("cog-away-before"),
                craftCogSun = seen("craftcog-sunward"), craftCogAway = seen("craftcog-away"), craftCogOff = seen("craftcog-away-before");
        if (CREATE) say("Create's moving parts (Flywheel): the cogwheel in space %.1f toward the Sun, %.1f away (%.1f with Minecraft's light); on the craft %.1f and %.1f (%.1f); turning: %s",
                cogSun, cogAway, cogOff, craftCogSun, craftCogAway, craftCogOff, cogSpeeds);
        else say("Create's moving parts: not judged, Create is not installed");
        double particleSun = seen("particle-sunward"), particleAway = seen("particle-away"), particleAwayOff = seen("particle-away-before"),
                particleShaded = seen("particle-shaded"), particleShadedOff = seen("particle-shaded-before");
        say("particles: %.1f with the Sun behind you, %.1f with it behind them (%.1f with Minecraft's light), %.1f in the plate's shadow (%.1f)",
                particleSun, particleAway, particleAwayOff, particleShaded, particleShadedOff);
        if (pack) {
            if (!(sunward > 90)) fail("Under the pack a white face toward the Sun must be brightly lit: " + sunward);
            if (!(away <= 2)) fail("Under the pack a face turned from the Sun must be black far from every world (no fill): " + away);
            if (!(craftAway <= 2)) fail("Under the pack a craft's face turned from the Sun must be black: " + craftAway);
            if (!(golemAway <= 4)) fail("Under the pack a mob seen from behind must be black: " + golemAway);
            if (!(shadedFace <= 6)) fail("Under the pack a face toward the Sun behind a plate must be in shadow: " + shadedFace);
            if (!(lamp > 25)) fail("Under the pack a lamp beside a dark face must still light it: " + lamp);
            if (CREATE) {
                double cogSunline = seen("cog-away-sunline");
                say("under the pack, the cogwheel's face turned from the Sun seen from the Sun's line: %.1f", cogSunline);
                if (!(cogSun > 40)) fail("Under the pack a Create cogwheel's face toward the Sun must be lit: " + cogSun);
                if (!(cogSunline >= 0 && cogSunline <= 4)) fail("Under the pack a Create cogwheel's face turned from the Sun must be black: " + cogSunline);
            }
            if (!(particleShaded >= 0 && particleShaded <= 8)) fail("Under the pack a particle in the plate's shadow must be dark: " + particleShaded);
            return;
        }
        if (CREATE) {
            if (!(cogSun > 40)) fail("A Create cogwheel's face toward the Sun must be lit: " + cogSun);
            if (!(cogAway >= 0 && cogAway <= 4)) fail("A Create cogwheel's face turned from the Sun must be black: " + cogAway);
            if (!(cogOff > 15)) fail("With the setting off the cogwheel's face away must show in Minecraft's light (so the wheel was there to be measured): " + cogOff);
            if (!(craftCogSun > 40)) fail("A Create cogwheel's face toward the Sun on a craft must be lit: " + craftCogSun);
            if (!(craftCogAway >= 0 && craftCogAway <= 4)) fail("A Create cogwheel's face turned from the Sun on a craft must be black: " + craftCogAway);
            if (!(craftCogOff > 15)) fail("With the setting off the craft's cogwheel's face away must show in Minecraft's light: " + craftCogOff);
            if (!(Math.abs(craftCogSun - cogSun) < 30)) fail("A cogwheel on a craft must be lit as one in space: " + craftCogSun + " against " + cogSun);
        }
        if (!(particleSun > 90)) fail("A white particle with the Sun behind the viewer must be bright: " + particleSun);
        if (!(particleAway >= 0 && particleAway <= 8)) fail("A particle with the Sun behind it must be dark (its far side): " + particleAway);
        if (!(particleAwayOff > 40)) fail("With the setting off the particle seen against the Sun must show in Minecraft's light: " + particleAwayOff);
        if (!(particleShaded >= 0 && particleShaded <= 8)) fail("A particle in the plate's shadow must be dark: " + particleShaded);
        if (!(particleShadedOff > 40)) fail("With the setting off the particle in the plate's shadow must show in Minecraft's light: " + particleShadedOff);
        if (!(sunward > 90)) fail("A white face toward the Sun must be brightly lit: " + sunward);
        if (!(away <= 2)) fail("A face turned from the Sun must be black in space (no floor of light): " + away);
        if (!(craftAway <= 2)) fail("A craft's face turned from the Sun must be black: " + craftAway);
        if (!(golemAway <= 4)) fail("A mob seen from behind must be black: " + golemAway);
        if (!(golemSun > 80)) fail("A mob seen from the Sun's side must be brightly lit: " + golemSun);
        if (!(shadedFace <= 6)) fail("A face toward the Sun behind a plate must be in shadow: " + shadedFace);
        if (!(lamp > 25)) fail("A lamp beside a dark face must still light it: " + lamp);
        if (!(Math.abs(craftSun - sunward) < 30)) fail("A craft's sunward face must be lit as a block's: " + craftSun + " against " + sunward);
        double handLit = seen("hand-sun-behind"), handDark = seen("hand-sun-ahead");
        say("the first-person hand's held block: %.1f with the Sun behind, %.1f with it ahead", handLit, handDark);
        if (!(handLit > 60)) fail("In the open with the Sun behind, the held block's near side must be lit: " + handLit);
        if (!(handDark <= 6)) fail("Looking toward the Sun, the held block's near side must be dark: " + handDark);
        double own = seen("own-shadow");
        say("the player's own shadow on the plain cube's sunward face, straight in front of them: %.1f", own);
        if (!(own < sunward - 60)) fail("Standing between a face and the Sun, the player's own shadow must fall on it: " + own + " against " + sunward);
    }

    private static boolean nearEarth(Minecraft game, int way) {
        String name = way > 0 ? "day" : "night";
        if (ticks == 1) {
            mark = 0;
            Vec3 s = currentSun(game);
            double time = game.level.getGameTime();
            Vec3 middle = CelestialBodies.EARTH.center(time);
            Vec3 flat = new Vec3(s.x, 0, s.z).normalize();
            Vec3 spot = middle.add(flat.scale(way * 2.2 * CelestialBodies.EARTH.halfSize()));
            CosmosClientSmoke.server(p -> floatAt(p, spot));
        }
        if (!arrived(1)) return false;
        int t = ticks - mark;
        if (t == 60) {
            sun = currentSun(game);
            Vec3 at = game.player.position();
            Direction away = faceAway(sun), toward = away.getOpposite();
            Vec3 across = sun.cross(Math.abs(sun.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
            plain = BlockPos.containing(at.add(across.scale(9))).offset(-1, -1, -1);
            BlockPos corner = plain;
            CosmosClientSmoke.server(p -> cube(p.serverLevel(), corner, Blocks.WHITE_CONCRETE.defaultBlockState()));
            say("over Earth's %s side: the Sun toward %s, %.3f of it shows; planetshine %.4f from %s", name, fmt(sun), SpaceSunlight.sunShare(), SpaceSunlight.shineLevel(), SpaceSunlight.shineFrom());
            if (pack) say("over Earth's %s side: the pack's planetshine %s", name, shineOf(PackSkyLayer.shine()));
            VIEWS.clear();
            VIEWS.add(face(name + "-sunward", plain, toward));
            VIEWS.add(awayFace(name + "-away", plain, away));
            view = 0;
            lookTicks = 0;
        }
        if (t > 100) {
            if (looks(game)) {
                double sunward = seen(name + "-sunward"), away = seen(name + "-away");
                say("over Earth's %s side: a cube %.1f toward the Sun, %.1f toward Earth", name, sunward, away);
                if (pack) {
                    var shine = PackSkyLayer.shine();
                    if (way > 0) {
                        if (!(shine.level() > 0.02 && "earth".equals(shine.from()))) fail("Over Earth's day side the pack must get Earth's light: " + shineOf(shine));
                        if (!(away > 3 && away < 160)) fail("Over Earth's day side, under the pack, the face toward Earth must be lit by it (planetshine): " + away);
                        if (!(sunward > 90)) fail("Over Earth's day side, under the pack, the face toward the Sun must be in full sunlight: " + sunward);
                    } else {
                        if (!(shine.level() < 0.002)) fail("Over Earth's night side the pack must get next to no planetshine: " + shineOf(shine));
                        if (!(away <= 2)) fail("Over Earth's night side, under the pack, the face toward Earth must be black: " + away);
                    }
                } else {
                    if (way > 0) {
                        if (!(SpaceSunlight.shineLevel() > 0.02 && "earth".equals(SpaceSunlight.shineFrom()))) fail("Over Earth's day side its light must reach a craft: " + SpaceSunlight.shineLevel() + " from " + SpaceSunlight.shineFrom());
                        if (!(away > 3 && away < 90)) fail("Over Earth's day side the face toward Earth must be faintly lit by it: " + away);
                        if (!(sunward > 90)) fail("Over Earth's day side the face toward the Sun must be in full sunlight: " + sunward);
                    } else {
                        if (!(SpaceSunlight.sunShare() < 0.01)) fail("Over Earth's night side the Sun must be behind Earth: " + SpaceSunlight.sunShare() + " of it shows");
                        if (!(sunward <= 3 && away <= 3)) fail("In Earth's shadow every face must be black: " + sunward + " and " + away);
                    }
                }
                return true;
            }
        }
        CosmosClientSmoke.require(ticks < 2400, "spacelight: over Earth's " + name + " side never finished");
        return false;
    }

    private static volatile UUID cabinCraft;
    private static final List<double[]> cabinTrail = Collections.synchronizedList(new ArrayList<>());
    private static BlockPos cabinAt;
    private static Direction cabinAway;
    private static volatile Vec3 farPlace;
    static boolean walking() { return step == 4 && cabinCraft != null; }
    private static boolean cabin(Minecraft game) {
        if (ticks == 1) {
            mark = 0;
            cabinCraft = null;
            cabinTrail.clear();
            Vec3 at = farPlace;
            CosmosClientSmoke.server(p -> floatAt(p, at));
        }
        if (!arrived(1)) return false;
        int t = ticks - mark;
        if (t == 40) {
            sun = currentSun(game);
            cabinAway = faceAway(sun);
            cabinAt = BlockPos.containing(game.player.position());
            BlockPos in = cabinAt;
            CosmosClientSmoke.server(p -> {
                ServerLevel level = p.serverLevel();
                for (BlockPos each : BlockPos.betweenClosed(in.offset(-2, -1, -2), in.offset(2, 3, 2))) {
                    boolean shell = Math.abs(each.getX() - in.getX()) == 2 || Math.abs(each.getZ() - in.getZ()) == 2 || each.getY() == in.getY() - 1 || each.getY() == in.getY() + 3;
                    level.setBlockAndUpdate(each, shell ? Blocks.WHITE_CONCRETE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            });
            say("the cabin: built round %s, the Sun toward %s, its wall away from the Sun %s", in.toShortString(), fmt(sun), cabinAway);
        }
        if (t == 60) CosmosClientSmoke.server(p -> {
            BlockPos in = cabinAt;
            var source = p.server.createCommandSourceStack().withLevel(p.serverLevel()).withPermission(4).withSuppressedOutput();
            p.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                    in.getX() - 2, in.getY() - 1, in.getZ() - 2, in.getX() + 2, in.getY() + 3, in.getZ() + 2));
        });
        if (t == 70) CosmosClientSmoke.server(SpaceLightSmoke::board);
        if (t == 110) CosmosClientSmoke.capture("spacelight-cabin-still.png");
        if (t == 124) cabinMeasure(game, "cabin-still");
        if (t == 130) CosmosClientSmoke.server(p -> sendCabin(p, perp.scale(5)));
        if (t == 190) CosmosClientSmoke.capture("spacelight-cabin-moving.png");
        if (t == 128 || t == 188 || t == 198) CosmosClientSmoke.server(p -> {
            var crafts = SubLevelContainer.getContainer(p.serverLevel());
            if (crafts != null && cabinCraft != null && crafts.getSubLevel(cabinCraft) instanceof ServerSubLevel sub) {
                var at = sub.logicalPose().position();
                cabinTrail.add(new double[] {at.x(), at.y(), at.z(), p.getX(), p.getY(), p.getZ(), p.level().getGameTime()});
            } else serverFailure = "The cabin craft must still be there";
        });
        if (t == 202 && cabinTrail.size() >= 3) {
            double[] a = cabinTrail.get(1), b = cabinTrail.get(2);
            double ticksApart = Math.max(1, b[6] - a[6]);
            double craftSpeed = Math.sqrt(Math.pow(b[0] - a[0], 2) + Math.pow(b[1] - a[1], 2) + Math.pow(b[2] - a[2], 2)) / ticksApart * 20;
            double playerSpeed = Math.sqrt(Math.pow(b[3] - a[3], 2) + Math.pow(b[4] - a[4], 2) + Math.pow(b[5] - a[5], 2)) / ticksApart * 20;
            say("the cabin goes %.0f blocks a second on the server, the player in it %.0f (a frame at 60 fps: %.1f blocks)", craftSpeed, playerSpeed, craftSpeed / 60);
            if (!(craftSpeed > 80 && playerSpeed > 80)) fail("The cabin and the player in it must be going 100 blocks a second: " + craftSpeed + ", " + playerSpeed);
        }
        if (t == 204) {
            cabinMeasure(game, "cabin-moving");
            double still = seen("cabin-still"), moving = seen("cabin-moving");
            say("inside the closed cabin, the wall that faces the Sun: %.1f standing still, %.1f at speed", still, moving);
            if (!pack) {
                if (!(still >= 0 && still <= 4)) fail("Inside a closed cabin standing still the wall facing the Sun must be dark (its own walls shade it): " + still);
                if (!(moving >= 0 && moving <= 4)) fail("Inside a closed cabin going 100 blocks a second the walls' shadow must stay on them (no sunlight leaking in): " + moving);
            }
            return true;
        }
        CosmosClientSmoke.require(ticks < 2400, "spacelight: the cabin never finished");
        return false;
    }
    private static void cabinMeasure(Minecraft game, String name) {
        BufferedImage image = shot(game, "spacelight-" + (name.equals("cabin-still") ? "cabin-still" : "cabin-moving") + ".png");
        double[] r = image == null ? null : new double[] {image.getWidth() * 0.3, image.getHeight() * 0.25, image.getWidth() * 0.7, image.getHeight() * 0.75};
        double b = brightestQuarter(image, r);
        SEEN.put(name, b);
        say("%s: the middle of the screen, its brightest quarter %.1f", name, b);
    }
    private static void board(ServerPlayer player) {
        var level = player.serverLevel();
        var crafts = SubLevelContainer.getContainer(level);
        BlockPos in = cabinAt;
        ServerSubLevel sub = null;
        if (crafts != null) for (var any : crafts.getAllSubLevels())
            if (any instanceof ServerSubLevel found && found.logicalPose().position().distance(in.getX() + 0.5, in.getY() + 1, in.getZ() + 0.5) < 4) sub = found;
        if (sub == null) { serverFailure = "The cabin must have become a craft"; return; }
        cabinCraft = sub.getUniqueId();
        CraftGravity.exempt(sub, true);
        Vec3 feet = new Vec3(in.getX() + 0.5, in.getY(), in.getZ() + 0.5);
        Vec3 wall = feet.add(0, player.getEyeHeight(), 0).add(Vec3.atLowerCornerOf(cabinAway.getNormal()).scale(1.5));
        CosmosClientSmoke.look(player, feet, wall.subtract(0, player.getEyeHeight(), 0));
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        var spot = sub.logicalPose().transformPositionInverse(new Vector3d(feet.x, feet.y, feet.z));
        ((PlayerFreezeExtension) player).sable$freezeTo(cabinCraft, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(cabinCraft, spot)));
    }
    private static void sendCabin(ServerPlayer player, Vec3 velocity) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        if (crafts == null || cabinCraft == null || !(crafts.getSubLevel(cabinCraft) instanceof ServerSubLevel sub)) { serverFailure = "The cabin must be in space to be sent along"; return; }
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(new Vector3d(velocity.x * 20, velocity.y * 20, velocity.z * 20), handle.getAngularVelocity(new Vector3d()).negate());
    }

    private static void floatAt(ServerPlayer p, Vec3 truePlace) {
        CosmosClientSmoke.toSpace(p, truePlace, 0, 0);
        hover(p);
    }
    private static void lookFrom(ServerPlayer p, Vec3 eye, Vec3 target) {
        CosmosClientSmoke.look(p, eye.subtract(0, p.getEyeHeight(), 0), target.subtract(0, p.getEyeHeight(), 0));
        hover(p);
    }
    private static void hover(ServerPlayer p) {
        p.setDeltaMovement(Vec3.ZERO);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
    }

    private static boolean arrived(int from) {
        if (mark == 0 && ticks > from + 5 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) { mark = ticks; return false; }
        CosmosClientSmoke.require(mark > 0 || ticks < from + 900, "spacelight step " + step + ": the player never got to space");
        return mark > 0;
    }

    private static boolean finish(Minecraft game) {
        if (ticks == 1) CosmosClientSmoke.server(p -> p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), "cosmos tp earth"));
        if (ticks < 80) return false;
        System.out.println("COSMOS_SMOKE: spacelight: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "Light in space: " + String.join("; ", FAILURES));
        return true;
    }
    private static double seen(String name) { return SEEN.getOrDefault(name, -1.0); }
    private static void next(String what) {
        step++; ticks = 0; mark = 0;
        System.out.println("COSMOS_SMOKE: spacelight step " + step + ": " + what);
    }
    private static void say(String format, Object... values) { System.out.println("COSMOS_SMOKE: spacelight: " + String.format(Locale.ROOT, format, values)); }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: spacelight FAILURE: " + what);
    }
    private static String fmt(Vec3 v) { return String.format(Locale.ROOT, "(%.3f, %.3f, %.3f)", v.x, v.y, v.z); }
    private static String shineOf(SpaceSunlight.Shine shine) {
        return String.format(Locale.ROOT, "%.4f of sunlight from %s toward %s, colour (%.2f, %.2f, %.2f)", shine.level(),
                shine.from().isEmpty() ? "nothing" : shine.from(), fmt(shine.way()), shine.colour().x, shine.colour().y, shine.colour().z);
    }
    private static BufferedImage shot(Minecraft game, String file) {
        Path path = game.gameDirectory.toPath().resolve("screenshots").resolve(file);
        if (!Files.exists(path)) return null;
        try { return ImageIO.read(path.toFile()); } catch (Exception partial) { return null; }
    }
    private static double[] screenBox(AABB box) {
        double[] r = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (int i = 0; i < 8; i++) {
            double[] p = CosmosClientSmoke.screenPoint(new Vec3((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ));
            if (p == null) return null;
            r[0] = Math.min(r[0], p[0]); r[1] = Math.min(r[1], p[1]); r[2] = Math.max(r[2], p[0]); r[3] = Math.max(r[3], p[1]);
        }
        return r;
    }
    private static double brightestQuarter(BufferedImage image, double[] r) {
        if (image == null || r == null) return -1;
        var values = new ArrayList<Double>();
        for (int y = Math.max(0, (int) r[1]); y < Math.min(image.getHeight(), (int) r[3]); y += 2)
            for (int x = Math.max(0, (int) r[0]); x < Math.min(image.getWidth(), (int) r[2]); x += 2) {
                int rgb = image.getRGB(x, y);
                values.add((((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3.0);
            }
        if (values.size() < 16) return -1;
        values.sort(Comparator.reverseOrder());
        int quarter = values.size() / 4;
        double sum = 0;
        for (int i = 0; i < quarter; i++) sum += values.get(i);
        return sum / quarter;
    }
    private static double median(BufferedImage image, double[] r) {
        if (image == null || r == null) return -1;
        var values = new ArrayList<Double>();
        for (int y = Math.max(0, (int) r[1]); y < Math.min(image.getHeight(), (int) r[3]); y += 2)
            for (int x = Math.max(0, (int) r[0]); x < Math.min(image.getWidth(), (int) r[2]); x += 2) {
                int rgb = image.getRGB(x, y);
                values.add((((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3.0);
            }
        if (values.isEmpty()) return -1;
        values.sort(null);
        return values.get(values.size() / 2);
    }
    private static double patch(BufferedImage image, double[] at) {
        if (image == null || at == null) return -1;
        int cx = (int) at[0], cy = (int) at[1];
        if (cx < 4 || cy < 4 || cx >= image.getWidth() - 4 || cy >= image.getHeight() - 4) return -1;
        double sum = 0;
        for (int y = cy - 4; y <= cy + 4; y++) for (int x = cx - 4; x <= cx + 4; x++) {
            int rgb = image.getRGB(x, y);
            sum += (((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3.0;
        }
        return sum / 81;
    }

    private SpaceLightSmoke() {}
}
