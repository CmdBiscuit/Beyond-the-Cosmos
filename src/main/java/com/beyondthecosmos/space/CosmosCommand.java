package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class CosmosCommand {
    public static final double RADII = 3;
    public static final double DIVE = 1500, DIVE_SECONDS = 10, MOST_DIVE_SECONDS = 120;
    public static final double FALL_RADII = 1 + 100_000 / Gargantua.HORIZON, LEAST_FALL_RADII = 1, MOST_FALL_RADII = 25, FALL_OVER_DISK = 30;
    public static final double JUPITER_HEIGHT = 600;
    private static final double EDGE = 29_000_000;

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
    public static final class Events {
        @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
            LiteralArgumentBuilder<CommandSourceStack> tp = Commands.literal("tp"), view = Commands.literal("view");
            for (CelestialBody body : CelestialBodies.ALL) tp.then(Commands.literal(body.id())
                    .executes(context -> tp(context.getSource(), body, null))
                    .then(Commands.argument("x", DoubleArgumentType.doubleArg(-EDGE, EDGE)).then(Commands.argument("z", DoubleArgumentType.doubleArg(-EDGE, EDGE))
                            .executes(context -> tp(context.getSource(), body, new double[] {DoubleArgumentType.getDouble(context, "x"), DoubleArgumentType.getDouble(context, "z")})))));
            tp.then(Commands.literal("space").executes(context -> view(context.getSource(), CelestialBodies.EARTH, RADII)));
            for (CelestialBody body : CelestialBodies.VISIBLE) view.then(Commands.literal(body.id())
                    .executes(context -> view(context.getSource(), body, RADII))
                    .then(Commands.argument("radii", DoubleArgumentType.doubleArg(2, 50))
                            .executes(context -> view(context.getSource(), body, DoubleArgumentType.getDouble(context, "radii")))));
            LiteralArgumentBuilder<CommandSourceStack> wormhole = Commands.literal("wormhole")
                    .executes(context -> wormhole(context.getSource(), true, DIVE_SECONDS)).then(seconds(true));
            for (boolean near : new boolean[] {true, false}) wormhole.then(Commands.literal(near ? "near" : "far")
                    .executes(context -> wormhole(context.getSource(), near, DIVE_SECONDS)).then(seconds(near)));
            LiteralArgumentBuilder<CommandSourceStack> gargantua = Commands.literal("gargantua")
                    .executes(context -> fall(context.getSource(), FALL_RADII))
                    .then(Commands.argument("radii", DoubleArgumentType.doubleArg(LEAST_FALL_RADII, MOST_FALL_RADII))
                            .executes(context -> fall(context.getSource(), DoubleArgumentType.getDouble(context, "radii"))));
            event.getDispatcher().register(Commands.literal("cosmos").requires(source -> source.hasPermission(2))
                    .executes(context -> {
                        context.getSource().sendSuccess(() -> Component.translatable("commands.beyondthecosmos.cosmos.help"), false);
                        return 1;
                    })
                    .then(tp).then(view).then(wormhole).then(gargantua));
        }
        private static RequiredArgumentBuilder<CommandSourceStack, Double> seconds(boolean near) {
            return Commands.argument("seconds", DoubleArgumentType.doubleArg(0, MOST_DIVE_SECONDS))
                    .executes(context -> wormhole(context.getSource(), near, DoubleArgumentType.getDouble(context, "seconds")));
        }
        private Events() {}
    }

    public record Course(Vec3 place, Vec3 motion) implements CustomPacketPayload {
        public static final Type<Course> TYPE = new Type<>(CelestialBodies.id("cosmos_course"));
        public static final StreamCodec<FriendlyByteBuf, Course> CODEC = StreamCodec.of((buf, course) -> {
                    buf.writeDouble(course.place.x); buf.writeDouble(course.place.y); buf.writeDouble(course.place.z);
                    buf.writeDouble(course.motion.x); buf.writeDouble(course.motion.y); buf.writeDouble(course.motion.z);
                }, buf -> new Course(new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble())));
        @Override public Type<Course> type() { return TYPE; }
    }

    public record Jump() implements CustomPacketPayload {
        public static final Jump INSTANCE = new Jump();
        public static final Type<Jump> TYPE = new Type<>(CelestialBodies.id("cosmos_jump"));
        public static final StreamCodec<FriendlyByteBuf, Jump> CODEC = StreamCodec.unit(INSTANCE);
        @Override public Type<Jump> type() { return TYPE; }
    }
    private static void jump(ServerPlayer player) {
        if (player.connection != null && !(player instanceof FakePlayer)) PacketDistributor.sendToPlayer(player, Jump.INSTANCE);
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            var registrar = event.registrar("1");
            registrar.playToClient(Course.TYPE, Course.CODEC, (course, context) -> context.enqueueWork(() ->
                    SpaceCarry.course(course.place(), course.motion())));
            registrar.playToClient(Jump.TYPE, Jump.CODEC, (jump, context) -> context.enqueueWork(SpaceCarry::jumped));
        }
        private Network() {}
    }

    private static int tp(CommandSourceStack source, CelestialBody body, double[] at) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = source.getServer().getLevel(body.surfaceDimension());
        if (level == null) {
            source.sendFailure(Component.translatable("commands.beyondthecosmos.cosmos.no_world", name(body)));
            return 0;
        }
        double x = 0.5, z = 0.5;
        if (at != null) { x = at[0]; z = at[1]; }
        else if (body == CelestialBodies.EARTH) {
            BlockPos spawn = level.getSharedSpawnPos();
            x = spawn.getX() + 0.5;
            z = spawn.getZ() + 0.5;
        }
        double y = JUPITER_HEIGHT;
        if (!CelestialBodies.giant(body)) {
            int bx = Mth.floor(x), bz = Mth.floor(z);
            int ground = level.getChunk(bx >> 4, bz >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx & 15, bz & 15) + 1;
            y = ground > level.getMinBuildHeight() ? ground : level.getSeaLevel() + 1;
        }
        jump(player);
        player.teleportTo(level, x, y, z, player.getYRot(), 0);
        still(player, CelestialBodies.giant(body));
        double fx = x, fy = y, fz = z;
        source.sendSuccess(() -> Component.translatable("commands.beyondthecosmos.cosmos.tp", name(body), whole(fx), whole(fy), whole(fz)), true);
        return 1;
    }

    private static int view(CommandSourceStack source, CelestialBody body, double radii) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel space = source.getServer().getLevel(CelestialBodies.SPACE);
        if (space == null) {
            source.sendFailure(Component.translatable("commands.beyondthecosmos.cosmos.no_space"));
            return 0;
        }
        double time = space.getGameTime();
        Vec3 place = before(body, radii, time);
        Vec3 at = localFor(player, place, time);
        if (at == null) {
            source.sendFailure(Component.translatable("commands.beyondthecosmos.cosmos.no_room", name(body)));
            return 0;
        }
        Vec3 look = body.center(time).subtract(place).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z)), pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(look.y, -1, 1)));
        jump(player);
        player.teleportTo(space, at.x, at.y, at.z, yaw, pitch);
        still(player, true);
        double far = body.halfSize() * radii;
        source.sendSuccess(() -> Component.translatable("commands.beyondthecosmos.cosmos.view", name(body), whole(far)), true);
        return 1;
    }

    public static Vec3 before(CelestialBody body, double radii, double time) {
        Vec3 center = body.center(time), sun = StarSystem.of(center).star(time).subtract(center);
        if (sun.lengthSqr() < 1) sun = Gargantua.farMouth(time).subtract(center);
        sun = sun.normalize();
        Vec3 side = sun.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 0.01 ? sun.cross(new Vec3(1, 0, 0)).normalize() : side.normalize();
        Vec3 from = sun.scale(Math.cos(0.5)).add(side.scale(Math.sin(0.5))).add(0, 0.2, 0).normalize();
        return center.add(from.scale(body.halfSize() * radii));
    }

    private static int wormhole(CommandSourceStack source, boolean near, double seconds) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel space = source.getServer().getLevel(CelestialBodies.SPACE);
        if (space == null) {
            source.sendFailure(Component.translatable("commands.beyondthecosmos.cosmos.no_space"));
            return 0;
        }
        double time = space.getGameTime();
        CelestialBody mouth = near ? CelestialBodies.WORMHOLE : CelestialBodies.FAR_WORMHOLE;
        Vec3 way = diveWay(near, time), place = diveFrom(near, seconds, time);
        Vec3 at = localFor(player, place, time);
        if (at == null) {
            source.sendFailure(Component.translatable("commands.beyondthecosmos.cosmos.no_room", name(mouth)));
            return 0;
        }
        Vec3 motion = SpaceFrame.at(at).localMotion(mouth.orbitalVelocity(time).add(way.scale(DIVE / 20)), time);
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(way.y, -1, 1)));
        player.stopRiding();
        jump(player);
        player.teleportTo(space, at.x, at.y, at.z, yaw, pitch);
        if (player.getAbilities().flying) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
        player.resetFallDistance();
        player.setDeltaMovement(motion);
        PacketDistributor.sendToPlayer(player, new Course(at, motion));
        String in = seconds == Math.rint(seconds) ? whole(seconds) : String.format(Locale.ROOT, "%.1f", seconds);
        source.sendSuccess(() -> Component.translatable("commands.beyondthecosmos.cosmos.wormhole",
                name(near ? CelestialBodies.SATURN : CelestialBodies.GARGANTUA), in, whole(DIVE)), true);
        return 1;
    }

    public static Vec3 diveWay(boolean near, double time) {
        Vec3 from = near ? CelestialBodies.FAR_WORMHOLE.center(time) : CelestialBodies.WORMHOLE.center(time);
        Vec3 to = near ? Gargantua.ORIGIN : CelestialBodies.SATURN.center(time);
        return to.subtract(from).normalize();
    }
    public static double mouthEdge(Vec3 way) {
        if (PlanetShape.round()) return Gargantua.MOUTH_RADIUS;
        return Gargantua.MOUTH_RADIUS / Math.max(Math.abs(way.x), Math.max(Math.abs(way.y), Math.abs(way.z)));
    }
    public static Vec3 diveFrom(boolean near, double seconds, double time) {
        CelestialBody mouth = near ? CelestialBodies.WORMHOLE : CelestialBodies.FAR_WORMHOLE;
        Vec3 way = diveWay(near, time);
        return mouth.center(time).subtract(way.scale(mouthEdge(way) + DIVE * seconds));
    }

    private static int fall(CommandSourceStack source, double radii) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel space = source.getServer().getLevel(CelestialBodies.SPACE);
        if (space == null) {
            source.sendFailure(Component.translatable("commands.beyondthecosmos.cosmos.no_space"));
            return 0;
        }
        double time = space.getGameTime();
        Vec3 out = fallWay(time), place = Gargantua.ORIGIN.add(out.scale(radii * Gargantua.HORIZON));
        Vec3 at = localFor(player, place, time);
        if (at == null) {
            source.sendFailure(Component.translatable("commands.beyondthecosmos.cosmos.no_room", name(CelestialBodies.GARGANTUA)));
            return 0;
        }
        double speed = fallSpeed(radii);
        Vec3 motion = SpaceFrame.at(at).localMotion(out.scale(-speed / 20), time);
        Vec3 look = out.scale(-1);
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z)), pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(look.y, -1, 1)));
        player.stopRiding();
        jump(player);
        player.teleportTo(space, at.x, at.y, at.z, yaw, pitch);
        if (player.getAbilities().flying) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
        player.resetFallDistance();
        player.setDeltaMovement(motion);
        PacketDistributor.sendToPlayer(player, new Course(at, motion));
        double above = (radii - 1) * Gargantua.HORIZON;
        double seconds = above / (0.5 * (speed + Gargantua.LIGHT));
        source.sendSuccess(() -> Component.translatable("commands.beyondthecosmos.cosmos.gargantua", whole(above), whole(speed),
                seconds < 10 ? String.format(Locale.ROOT, "%.1f", seconds) : whole(seconds)), true);
        return 1;
    }
    public static Vec3 fallWay(double time) {
        Vec3 up = GargantuaHazards.DISK_UP, toMouth = CelestialBodies.FAR_WORMHOLE.center(time).subtract(Gargantua.ORIGIN);
        Vec3 along = toMouth.subtract(up.scale(toMouth.dot(up))).normalize();
        double over = Math.toRadians(FALL_OVER_DISK);
        return along.scale(Math.cos(over)).add(up.scale(Math.sin(over))).normalize();
    }
    public static double fallSpeed(double radii) { return Math.sqrt(2 * Gargantua.MU / (radii * Gargantua.HORIZON)); }

    static Vec3 localFor(ServerPlayer player, Vec3 truePlace, double time) {
        SpaceFrame.Slot current = player.level().dimension().equals(CelestialBodies.SPACE) ? SpaceFrame.at(player.position()) : SpaceFrame.EARTH;
        SpaceFrame.Slot slot = SpaceFrame.forTrue(truePlace, time);
        if (slot.equals(SpaceFrame.EARTH) && current.deep()) slot = current;
        Vec3 there = slot.toLocal(truePlace, time);
        if (Math.abs(there.x) < EDGE && Math.abs(there.z) < EDGE && SpaceFrame.at(there).equals(slot)) return there;
        SpaceFrame.Slot deep = DeepSpace.slotFor(player.server, truePlace, time);
        return deep == null ? null : deep.toLocal(truePlace, time);
    }

    static void still(ServerPlayer player, boolean hover) {
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
        if (hover && player.getAbilities().mayfly && !player.getAbilities().flying) {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }
    }
    private static Component name(CelestialBody body) { return Component.translatable("body.beyondthecosmos." + body.id()); }
    private static String whole(double number) { return String.format(Locale.ROOT, "%,.0f", number); }

    private CosmosCommand() {}
}
