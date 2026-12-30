package com.beyondthecosmos.client.suit;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.client.space.SpaceClock;
import com.beyondthecosmos.client.space.SpaceFrameCamera;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.space.sable.SableEva;
import com.beyondthecosmos.client.space.sable.SableGravity;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.RockPull;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitNetwork;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class SuitFlight {
    private static final IKeyConflictContext IN_THE_SUIT = new IKeyConflictContext() {
        @Override public boolean isActive() {
            var game = Minecraft.getInstance();
            return game.player != null && game.screen == null && Suit.pack(game.player) && RocketControlClient.panel() == null;
        }
        @Override public boolean conflicts(IKeyConflictContext other) { return other == this; }
    };
    private static KeyMapping key(String name, int key) {
        return new KeyMapping("key.beyondthecosmos." + name, IN_THE_SUIT, InputConstants.Type.KEYSYM, key, "key.categories.beyondthecosmos");
    }
    public static final KeyMapping PACK = key("suit_pack", GLFW.GLFW_KEY_R), ROLL_LEFT = key("suit_roll_left", GLFW.GLFW_KEY_Z),
            ROLL_RIGHT = key("suit_roll_right", GLFW.GLFW_KEY_C), BRAKE = key("suit_brake", GLFW.GLFW_KEY_X);
    public static final List<KeyMapping> KEYS = List.of(PACK, ROLL_LEFT, ROLL_RIGHT, BRAKE);

    public enum Mode { NONE, FREE, DECK }
    private static Mode mode = Mode.NONE;
    private static final Quaterniond attitude = new Quaterniond();
    private static final Quaterniond shown = new Quaterniond();
    private static double deckYaw, deckPitch, deckRoll;
    private static double level;
    private static Vec3 levelUp = new Vec3(0, 1, 0);
    private static boolean packOn = true, packWasDown;
    private static float forward, strafe;
    private static boolean up, down, capturing;
    private static int pushing;
    private static boolean brakeIdle;
    private static int jets;
    private static double pendingYaw, pendingPitch, yawRate, pitchRate, bank;
    private static final double DAMPING = 0.75, PACE = 20;
    private static final double BANK = 6, BANK_TURN = 240, BANK_SIDE = 2.5, BANK_EASE = 0.12;
    private static int unsent, inFlight, lastTank = -1;
    private static int ticks, toldEmpty = -1000, pushedAt = -1;
    private static double rollSpeed;
    private static long lastFrame;
    @Nullable private static SuitNetwork.Pose sentPose;
    private static boolean flightChosen, flightTaken;
    private static int jumpPressedAt = -100;
    private static boolean jumpWas;
    private static int keysShownAt = -100_000;
    private static boolean weightless;
    public static boolean weightless() { return weightless; }

    public static Mode mode() { return mode; }
    public static boolean rules() { return mode != Mode.NONE; }
    public static boolean packOn() { return packOn; }
    public static int pushing() { return pushing; }
    public static int jets() { return jets; }
    public static boolean brakeIdle() { return brakeIdle; }
    public static double bank() { return bank; }
    public static double turnToCome() { return Math.hypot(pendingYaw, pendingPitch); }
    public static Quaterniondc shown() { return shown; }
    public static Vec3 above() {
        if (mode != Mode.NONE) return vec(attitude.transform(new Vector3d(0, 1, 0)));
        var game = Minecraft.getInstance();
        return game.player == null || game.level == null || !game.level.dimension().equals(CelestialBodies.SPACE) ? new Vec3(0, 1, 0)
                : SpaceCarry.upAt(game.player.position(), game.level.getGameTime());
    }
    public static double level() { return level; }
    public static double tilt() { return rollAgainst(shown, levelUp); }
    public static void pack(boolean on) { packOn = on; }
    public static void turnTo(Quaterniondc to) { attitude.set(to).normalize(); still(); }
    private static void still() { pendingYaw = pendingPitch = yawRate = pitchRate = bank = 0; }
    private static double feel() {
        try { return CosmosClientConfig.SUIT_FLIGHT_FEEL.get(); } catch (IllegalStateException notLoaded) { return 1; }
    }
    public static int propellant(LocalPlayer player) { return Math.max(0, Suit.propellant(Suit.torso(player)) - inFlight - unsent); }

    private static boolean sable() { return ModList.get().isLoaded("sable"); }
    private static boolean unlimited(LocalPlayer player) { return player.isCreative() || !CosmosConfig.SUIT_PROPELLANT.get(); }
    private static boolean onDeck(LocalPlayer player) { return sable() && SableCrew.onDeck(); }
    private static boolean pulled() { return sable() && SableGravity.pulled(); }
    @Nullable private static Direction deckFace;
    @Nullable private static UUID deckCraft;
    private static final Quaterniond body = new Quaterniond();
    public static Quaterniondc body() { return body; }
    public static double deckYaw() { return deckYaw; }
    public static double deckPitch() { return deckPitch; }
    public static boolean uprightTo(Direction face) { return mode == Mode.DECK && deckFace == face; }

    @SubscribeEvent(priority = EventPriority.HIGH) public static void tick(ClientTickEvent.Pre event) {
        var game = Minecraft.getInstance();
        var player = game.player;
        if (player == null || game.level == null) { mode = Mode.NONE; weightless = false; return; }
        ticks++;
        boolean space = game.level.dimension().equals(CelestialBodies.SPACE);
        weightless = space && !player.isPassenger() && !player.isSpectator() && !player.onGround() && !onDeck(player) && !RockPull.over(player.position());
        boolean pack = Suit.pack(player);
        if (!pack && !(space && pulled())) {
            leave(player, space);
            return;
        }
        if (!pack) packGone(player, space);
        boolean packDown = pack && PACK.isDown(), packToggled = packDown && !packWasDown;
        if (packToggled) {
            packOn = !packOn;
            player.displayClientMessage(Component.translatable(packOn ? "hud.beyondthecosmos.suit.pack_on" : "hud.beyondthecosmos.suit.pack_off"), true);
        }
        packWasDown = packDown;
        int tank = pack ? Suit.propellant(Suit.torso(player)) : lastTank;
        if (tank != lastTank) {
            inFlight = lastTank >= 0 && tank < lastTank ? Math.max(0, inFlight - (lastTank - tank)) : 0;
            lastTank = tank;
        }
        if (space && pushedAt != ticks - 1) { pushing = jets = 0; brakeIdle = false; }
        level = 0;
        if (space) {
            double time = game.level.getGameTime();
            Vec3 place = SpaceFrame.toTrue(player.position(), time);
            for (CelestialBody body : CelestialBodies.ALL) {
                double weight = body.carryWeight(place, time);
                if (weight <= 0) continue;
                level = weight;
                levelUp = body.frameOver(place, time).up();
                break;
            }
        }
        if (pack) creativeFlight(player, space, packToggled);
        Mode wanted = Mode.NONE;
        if (space && level < 1 && !player.isPassenger() && !SpaceCarry.flies(player) && !player.isSpectator())
            wanted = onDeck(player) ? Mode.DECK : !pack || RockPull.over(player.position()) ? Mode.NONE : Mode.FREE;
        if (wanted != mode) enter(player, wanted, game.level.getGameTime());
        if (pack && mode == Mode.FREE && (ticks - keysShownAt == 50 || ticks - keysShownAt == 100)) showKeys(player);
        if (pack && !space) worldPush(player);
        tell(player);
    }

    private static void creativeFlight(LocalPlayer player, boolean space, boolean packToggled) {
        var abilities = player.getAbilities();
        if (!space || !abilities.mayfly || player.isSpectator()) { flightChosen = flightTaken = false; return; }
        if (packToggled && packOn) flightChosen = false;
        if (packToggled && !packOn && !abilities.flying && !player.isPassenger() && level < 1) {
            fly(player, true);
            flightChosen = true;
            flightTaken = false;
            return;
        }
        if (!abilities.flying) { flightChosen = false; return; }
        if (flightChosen || !packOn || level >= 1 || player.isPassenger() || onDeck(player)) return;
        fly(player, false);
        flightTaken = true;
    }
    private static void fly(LocalPlayer player, boolean on) {
        player.getAbilities().flying = on;
        player.onUpdateAbilities();
    }
    public static boolean flightChosen() { return flightChosen; }

    private static void showKeys(LocalPlayer player) {
        if (!CosmosClientConfig.get(CosmosClientConfig.KEY_HINTS)) return;
        var options = Minecraft.getInstance().options;
        Component keys = Component.translatable("hud.beyondthecosmos.suit.keys", options.keyUp.getTranslatedKeyMessage(),
                options.keyLeft.getTranslatedKeyMessage(), options.keyDown.getTranslatedKeyMessage(), options.keyRight.getTranslatedKeyMessage(),
                options.keyJump.getTranslatedKeyMessage(), options.keyShift.getTranslatedKeyMessage(), ROLL_LEFT.getTranslatedKeyMessage(),
                ROLL_RIGHT.getTranslatedKeyMessage(), BRAKE.getTranslatedKeyMessage(), PACK.getTranslatedKeyMessage());
        player.displayClientMessage(player.getAbilities().mayfly
                ? Component.translatable("hud.beyondthecosmos.suit.keys_creative", keys, options.keyJump.getTranslatedKeyMessage()) : keys, true);
    }

    private static void leave(LocalPlayer player, boolean space) {
        packGone(player, space);
        mode = Mode.NONE;
        deckFace = null;
        deckCraft = null;
        still();
        tell(player);
    }
    private static void packGone(LocalPlayer player, boolean space) {
        if (flightTaken && space && player.getAbilities().mayfly && !player.getAbilities().flying && !player.isSpectator()) fly(player, true);
        flightTaken = flightChosen = false;
        pushing = jets = 0;
        capturing = false;
        lastTank = -1;
        inFlight = 0;
    }

    private static void enter(LocalPlayer player, Mode wanted, double time) {
        if (mode == Mode.NONE && wanted != Mode.NONE) {
            float yaw = player.getYRot(), pitch = player.getXRot();
            float roll = SpaceFrameCamera.rollAt(player.getEyePosition(), time, yaw, pitch);
            attitude.rotationYXZ(Math.PI - Math.toRadians(yaw), -Math.toRadians(pitch), -Math.toRadians(roll));
            rollSpeed = 0;
            still();
        }
        if (wanted != Mode.FREE) pendingYaw = pendingPitch = yawRate = pitchRate = 0;
        if (wanted == Mode.NONE) bank = 0;
        if (wanted == Mode.DECK) {
            Quaterniondc craft = deckTurn(1);
            if (craft == null) return;
            onTo(craft);
        }
        if (wanted == Mode.FREE && mode == Mode.NONE && ticks - keysShownAt > 1200) {
            keysShownAt = ticks;
            showKeys(player);
        }
        mode = wanted;
        if (mode != Mode.NONE) settle(player);
    }
    @Nullable private static Quaterniondc deckTurn(float partial) {
        return sable() ? SableCrew.deckTurn(partial) : null;
    }

    public static boolean turn(Entity entity, double right, double downward) {
        var player = Minecraft.getInstance().player;
        if (mode == Mode.NONE || entity != player) return false;
        if (mode == Mode.FREE) {
            if (feel() > 0.01) {
                pendingYaw += right;
                pendingPitch += downward;
            } else attitude.rotateY(-Math.toRadians(right)).rotateX(-Math.toRadians(downward)).normalize();
        } else {
            deckYaw += right;
            deckPitch = Mth.clamp(deckPitch + downward, -90, 90);
            deck(1);
        }
        settle(player);
        return true;
    }
    private static void deck(float partial) {
        Quaterniondc craft = deckTurn(partial);
        if (craft == null) return;
        if (sable() && (SableCrew.heldFace() != deckFace
                || !Objects.equals(SableCrew.heldCraft(), deckCraft))) onTo(craft);
        attitude.set(craft).mul(new Quaterniond().rotationYXZ(Math.PI - Math.toRadians(deckYaw), -Math.toRadians(deckPitch), -Math.toRadians(deckRoll))).normalize();
        body.set(craft).mul(new Quaterniond().rotationY(Math.PI - Math.toRadians(deckYaw))).normalize();
    }
    private static void onTo(Quaterniondc craft) {
        Vector3d angles = new Quaterniond(craft).conjugate().mul(attitude).getEulerAnglesYXZ(new Vector3d());
        deckYaw = Math.toDegrees(Math.PI - angles.y);
        deckPitch = Mth.clamp(Math.toDegrees(-angles.x), -90, 90);
        deckRoll = Mth.wrapDegrees(Math.toDegrees(-angles.z));
        if (sable()) {
            deckFace = SableCrew.heldFace();
            deckCraft = SableCrew.heldCraft();
        }
    }

    private static float settle(LocalPlayer player) {
        shown.set(attitude);
        if (bank != 0) shown.rotateZ(-Math.toRadians(bank));
        if (level > 0 && level < 1) {
            double share = level * level * (3 - 2 * level);
            shown.rotateZ(Math.toRadians(rollAgainst(shown, levelUp)) * share);
        }
        float[] angles = angles(shown, player.getYRot());
        player.setYRot(angles[0]); player.yRotO = angles[0]; player.setYHeadRot(angles[0]); player.yHeadRotO = angles[0];
        player.setXRot(angles[1]); player.xRotO = angles[1];
        return angles[2];
    }
    private static double rollAgainst(Quaterniondc turn, Vec3 up) {
        Vector3d f = turn.transform(new Vector3d(0, 0, -1)), head = turn.transform(new Vector3d(0, 1, 0));
        Vector3d right = new Vector3d(f).cross(up.x, up.y, up.z);
        if (right.lengthSquared() < 1.0E-8) return 0;
        right.normalize();
        Vector3d vertical = new Vector3d(right).cross(f).normalize();
        return Math.toDegrees(Math.atan2(head.dot(right), head.dot(vertical)));
    }
    static float[] angles(Quaterniondc turn, float near) {
        Vector3d f = turn.transform(new Vector3d(0, 0, -1)), head = turn.transform(new Vector3d(0, 1, 0));
        float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(f.y, -1, 1)));
        float yaw, roll;
        if (Math.abs(f.y) > 0.99995) {
            yaw = (float) Math.toDegrees(f.y > 0 ? Math.atan2(head.x, -head.z) : Math.atan2(-head.x, head.z));
            roll = 0;
        } else {
            yaw = (float) Math.toDegrees(Math.atan2(-f.x, f.z));
            roll = SpaceFrameCamera.roll(yaw, pitch, new Vec3(head.x, head.y, head.z));
        }
        return new float[] {near + Mth.wrapDegrees(yaw - near), pitch, roll};
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST) public static void view(ViewportEvent.ComputeCameraAngles event) {
        var game = Minecraft.getInstance();
        var player = game.player;
        long now = System.nanoTime();
        double seconds = Math.min(0.1, (now - lastFrame) / 1.0E9);
        lastFrame = now;
        SuitPoses.drawingWorld(true);
        if (mode == Mode.NONE || player == null || game.level == null || event.getCamera().getEntity() != player) return;
        if (mode == Mode.FREE) {
            double feel = feel();
            glide(seconds, feel);
            double want = game.isPaused() ? 0 : ((ROLL_RIGHT.isDown() ? ROLL_RATE : 0) - (ROLL_LEFT.isDown() ? ROLL_RATE : 0));
            rollSpeed += (want - rollSpeed) * (1 - Math.exp(-seconds / (0.1 + 0.12 * feel)));
            if (Math.abs(rollSpeed) > 0.01) attitude.rotateZ(-Math.toRadians(rollSpeed * seconds));
            if (level > 0) attitude.rotateZ(Math.toRadians(rollAgainst(attitude, levelUp)) * (1 - Math.exp(-seconds * 6 * level)));
            attitude.normalize();
            double side = (pushing & 8) != 0 ? 1 : (pushing & 4) != 0 ? -1 : 0;
            double aim = feel * (BANK * Math.tanh(yawRate / BANK_TURN) + BANK_SIDE * side) * (1 - level);
            bank += (aim - bank) * (1 - Math.exp(-seconds / BANK_EASE));
            if (Math.abs(bank) < 1.0E-4 && aim == 0) bank = 0;
        } else {
            deckRoll *= Math.exp(-seconds / 0.18);
            bank *= Math.exp(-seconds / BANK_EASE);
            if (Math.abs(bank) < 1.0E-4) bank = 0;
            deck((float) event.getPartialTick());
        }
        float roll = settle(player);
        event.setYaw(player.getYRot());
        event.setPitch(player.getXRot());
        event.setRoll(roll);
    }
    private static final double ROLL_RATE = 110;

    private static void glide(double seconds, double feel) {
        if (feel <= 0.01) {
            if (pendingYaw != 0 || pendingPitch != 0) attitude.rotateY(-Math.toRadians(pendingYaw)).rotateX(-Math.toRadians(pendingPitch));
            pendingYaw = pendingPitch = yawRate = pitchRate = 0;
            return;
        }
        if (seconds <= 0 || (pendingYaw == 0 && pendingPitch == 0 && yawRate == 0 && pitchRate == 0)) return;
        double pace = PACE / Math.max(0.1, feel), pull = pace * pace, drag = 2 * DAMPING * pace;
        int steps = (int) Math.ceil(seconds / 0.002);
        double step = seconds / steps, yaw = 0, pitch = 0;
        for (int i = 0; i < steps; i++) {
            yawRate += (pull * pendingYaw - drag * yawRate) * step;
            pitchRate += (pull * pendingPitch - drag * pitchRate) * step;
            pendingYaw -= yawRate * step;
            pendingPitch -= pitchRate * step;
            yaw += yawRate * step;
            pitch += pitchRate * step;
        }
        if (Math.abs(pendingYaw) < 0.002 && Math.abs(yawRate) < 0.05) { yaw += pendingYaw; pendingYaw = 0; yawRate = 0; }
        if (Math.abs(pendingPitch) < 0.002 && Math.abs(pitchRate) < 0.05) { pitch += pendingPitch; pendingPitch = 0; pitchRate = 0; }
        if (yaw != 0 || pitch != 0) attitude.rotateY(-Math.toRadians(yaw)).rotateX(-Math.toRadians(pitch));
    }

    @SubscribeEvent public static void input(MovementInputUpdateEvent event) {
        var game = Minecraft.getInstance();
        var player = game.player;
        capturing = false;
        if (player == null || event.getEntity() != player) return;
        if (game.level == null || !game.level.dimension().equals(CelestialBodies.SPACE) || !Suit.pack(player) || !packOn || player.isPassenger()
                || SpaceCarry.flies(player) || onDeck(player) || RockPull.over(player.position())
                || RocketControlClient.panel() != null) {
            jumpWas = game.options.keyJump.isDown();
            jumpPressedAt = -100;
            return;
        }
        var input = event.getInput();
        boolean jump = input.jumping, doubleTap = false;
        if (jump && !jumpWas) {
            doubleTap = player.getAbilities().mayfly && ticks - jumpPressedAt <= 7;
            jumpPressedAt = doubleTap ? -100 : ticks;
        }
        jumpWas = jump;
        forward = Math.signum(input.forwardImpulse); strafe = Math.signum(input.leftImpulse); up = jump; down = input.shiftKeyDown;
        capturing = !doubleTap;
        input.forwardImpulse = 0; input.leftImpulse = 0; input.jumping = false; input.shiftKeyDown = false;
        input.up = input.down = input.left = input.right = false;
        if (doubleTap) {
            fly(player, true);
            flightChosen = true;
        }
    }

    public static Vec3 push(LocalPlayer player, Vec3 position, Vec3 drift, double time) {
        pushing = jets = 0;
        brakeIdle = false;
        pushedAt = ticks;
        if (!capturing || !packOn || !Suit.pack(player)) return Vec3.ZERO;
        boolean braking = BRAKE.isDown();
        if (!braking && forward == 0 && strafe == 0 && up == down) return Vec3.ZERO;
        if (!unlimited(player) && propellant(player) <= 0) {
            if (ticks - toldEmpty > 100) {
                toldEmpty = ticks;
                player.displayClientMessage(Component.translatable("hud.beyondthecosmos.suit.no_propellant"), true);
            }
            return Vec3.ZERO;
        }
        Vec3 ahead, above, right;
        if (mode == Mode.FREE) {
            ahead = vec(attitude.transform(new Vector3d(0, 0, -1)));
            above = vec(attitude.transform(new Vector3d(0, 1, 0)));
            right = vec(attitude.transform(new Vector3d(1, 0, 0)));
        } else {
            ahead = player.getLookAngle();
            above = SpaceCarry.upAt(position, time);
            right = ahead.cross(above);
            right = right.lengthSqr() < 1.0E-8 ? Vec3.ZERO : right.normalize();
        }
        Vec3 change = Vec3.ZERO;
        int cost = 0;
        if (braking) {
            Vec3 off = null;
            if (sable()) {
                Vec3 past = SableEva.past();
                Vec3 goes = past != null ? null : SableEva.velocityNear(player, position);
                off = past != null ? past.scale(-1) : goes != null ? goes.subtract(drift) : null;
            }
            if (off == null && level > 0.5) off = SpaceCarry.carryOf(position, time).subtract(drift);
            if (off == null) { brakeIdle = true; return Vec3.ZERO; }
            double speed = off.length();
            if (speed < 2.0E-4) return Vec3.ZERO;
            change = off.scale(Math.min(1, Suit.spaceThrust() / speed));
            cost = 1;
            pushing = 64;
            double along = change.dot(ahead), side = change.dot(right), lift = change.dot(above), most = 0.35 * change.length();
            if (Math.abs(along) > most) jets |= along > 0 ? 1 : 2;
            if (Math.abs(side) > most) jets |= side < 0 ? 4 : 8;
            if (Math.abs(lift) > most) jets |= lift > 0 ? 16 : 32;
        } else {
            if (forward != 0) { change = change.add(ahead.scale(forward * Suit.spaceThrust())); cost++; pushing |= forward > 0 ? 1 : 2; }
            if (strafe != 0) { change = change.add(right.scale(-strafe * Suit.spaceThrust())); cost++; pushing |= strafe > 0 ? 4 : 8; }
            if (up != down) { change = change.add(above.scale(up ? Suit.spaceThrust() : -Suit.spaceThrust())); cost++; pushing |= up ? 16 : 32; }
            jets = pushing & 63;
        }
        use(player, cost);
        return change;
    }
    private static Vec3 vec(Vector3d v) { return new Vec3(v.x, v.y, v.z); }

    private static void worldPush(LocalPlayer player) {
        pushing = jets = 0;
        brakeIdle = false;
        if (!packOn || player.onGround() || SpaceCarry.flies(player) || player.isPassenger() || player.isFallFlying() || player.isInWater()
                || Minecraft.getInstance().screen != null) return;
        var input = player.input;
        float ahead = Math.signum(input.forwardImpulse), left = Math.signum(input.leftImpulse);
        boolean lift = input.jumping, sink = input.shiftKeyDown;
        if (ahead == 0 && left == 0 && lift == sink) return;
        if (!unlimited(player) && propellant(player) <= 0) return;
        double yaw = Math.toRadians(player.getYRot());
        Vec3 change = Vec3.ZERO;
        int cost = 0;
        if (ahead != 0) { change = change.add(-Math.sin(yaw) * ahead * Suit.worldThrust(), 0, Math.cos(yaw) * ahead * Suit.worldThrust()); cost++; pushing |= ahead > 0 ? 1 : 2; }
        if (left != 0) { change = change.add(Math.cos(yaw) * left * Suit.worldThrust(), 0, Math.sin(yaw) * left * Suit.worldThrust()); cost++; pushing |= left > 0 ? 4 : 8; }
        if (lift != sink) { change = change.add(0, lift ? Suit.worldThrust() : -Suit.worldThrust(), 0); cost++; pushing |= lift ? 16 : 32; }
        jets = pushing & 63;
        player.setDeltaMovement(player.getDeltaMovement().add(change));
        use(player, cost);
    }

    private static void use(LocalPlayer player, int cost) {
        if (!unlimited(player)) unsent += cost;
    }

    private static void tell(LocalPlayer player) {
        if (Minecraft.getInstance().getConnection() == null) return;
        if (unsent > 0 && ticks % 5 == 0) {
            PacketDistributor.sendToServer(new SuitNetwork.Used(unsent));
            inFlight += unsent;
            unsent = 0;
        }
        if (ticks % 2 != 0) return;
        var pose = mode == Mode.DECK
                ? new SuitNetwork.Pose((float) body.x, (float) body.y, (float) body.z, (float) body.w, true, weightless, packOn, pushing, jets).onDeck((float) deckPitch)
                : new SuitNetwork.Pose((float) shown.x, (float) shown.y, (float) shown.z, (float) shown.w, mode != Mode.NONE, weightless, packOn, pushing, jets);
        if (pose.equals(sentPose) && ((mode == Mode.NONE && !weightless) || ticks % 20 != 0)) return;
        sentPose = pose;
        PacketDistributor.sendToServer(pose);
    }

    @SubscribeEvent public static void keyboard(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_REPEAT) return;
        InputConstants.Key key = InputConstants.getKey(event.getKey(), event.getScanCode());
        boolean pressed = event.getAction() == GLFW.GLFW_PRESS;
        if (pressed && !IN_THE_SUIT.isActive()) return;
        for (KeyMapping ours : KEYS) {
            var modifier = ours.getKeyModifier();
            if (pressed ? ours.getKey().equals(key) && (modifier == KeyModifier.NONE || modifier.isActive(ours.getKeyConflictContext()))
                    : ours.getKey().equals(key) || modifier.matches(key)) ours.setDown(pressed);
        }
    }

    @SubscribeEvent public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        mode = Mode.NONE;
        capturing = false;
        pushing = jets = unsent = inFlight = 0;
        still();
        lastTank = -1;
        sentPose = null;
        flightChosen = flightTaken = jumpWas = weightless = false;
        jumpPressedAt = -100;
        keysShownAt = -100_000;
        for (KeyMapping ours : KEYS) ours.setDown(false);
    }

    private SuitFlight() {}
}
