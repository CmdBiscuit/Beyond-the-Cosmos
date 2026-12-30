package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.LandingStruts;
import com.beyondthecosmos.rocketry.RocketControl;
import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** At a rocket control panel's controls. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class RocketControlClient {
    private static final IKeyConflictContext AT_THE_CONTROLS = new IKeyConflictContext() {
        @Override public boolean isActive() { return panel != null; }
        @Override public boolean conflicts(IKeyConflictContext other) { return other == this; }
    };
    private static final String CATEGORY = "key.categories.beyondthecosmos";
    public static final KeyMapping THROTTLE_FULL = new KeyMapping("key.beyondthecosmos.throttle_full", AT_THE_CONTROLS,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, CATEGORY);
    public static final KeyMapping THROTTLE_CUT = new KeyMapping("key.beyondthecosmos.throttle_cut", AT_THE_CONTROLS,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CATEGORY);
    public static final KeyMapping THROTTLE_UP = key("throttle_up", GLFW.GLFW_KEY_LEFT_SHIFT), THROTTLE_DOWN = key("throttle_down", GLFW.GLFW_KEY_LEFT_CONTROL),
            LEAVE = key("leave_controls", GLFW.GLFW_KEY_BACKSPACE);
    public static final KeyMapping SAS_TOGGLE = key("sas_toggle", GLFW.GLFW_KEY_F);
    public static final List<KeyMapping> HOLD_KEYS = List.of(key("hold_steady", GLFW.GLFW_KEY_1),
            key("hold_prograde", GLFW.GLFW_KEY_2), key("hold_retrograde", GLFW.GLFW_KEY_3), key("hold_normal", GLFW.GLFW_KEY_4),
            key("hold_anti_normal", GLFW.GLFW_KEY_5), key("hold_radial_out", GLFW.GLFW_KEY_6), key("hold_radial_in", GLFW.GLFW_KEY_7),
            key("hold_maneuver", GLFW.GLFW_KEY_8));
    public static final KeyMapping RCS_TOGGLE = key("rcs_toggle", GLFW.GLFW_KEY_R),
            PITCH_DOWN = key("rcs_pitch_down", GLFW.GLFW_KEY_W), PITCH_UP = key("rcs_pitch_up", GLFW.GLFW_KEY_S),
            YAW_LEFT = key("rcs_yaw_left", GLFW.GLFW_KEY_A), YAW_RIGHT = key("rcs_yaw_right", GLFW.GLFW_KEY_D),
            ROLL_LEFT = key("rcs_roll_left", GLFW.GLFW_KEY_Q), ROLL_RIGHT = key("rcs_roll_right", GLFW.GLFW_KEY_E),
            SLIDE_UP = key("rcs_slide_up", GLFW.GLFW_KEY_I), SLIDE_DOWN = key("rcs_slide_down", GLFW.GLFW_KEY_K),
            SLIDE_LEFT = key("rcs_slide_left", GLFW.GLFW_KEY_J), SLIDE_RIGHT = key("rcs_slide_right", GLFW.GLFW_KEY_L),
            SLIDE_FORWARD = key("rcs_slide_forward", GLFW.GLFW_KEY_H), SLIDE_BACK = key("rcs_slide_back", GLFW.GLFW_KEY_N);
    public static final KeyMapping CHUTES = key("chutes", GLFW.GLFW_KEY_P);
    public static final KeyMapping GEAR = key("landing_gear", GLFW.GLFW_KEY_G), LEGS = key("landing_legs", GLFW.GLFW_KEY_U);
    public static final List<KeyMapping> KEYS = keys();
    private static List<KeyMapping> keys() {
        var keys = new ArrayList<>(List.of(THROTTLE_UP, THROTTLE_DOWN, THROTTLE_FULL, THROTTLE_CUT, LEAVE,
                RCS_TOGGLE, PITCH_DOWN, PITCH_UP, YAW_LEFT, YAW_RIGHT, ROLL_LEFT, ROLL_RIGHT, SLIDE_UP, SLIDE_DOWN, SLIDE_LEFT, SLIDE_RIGHT,
                SLIDE_FORWARD, SLIDE_BACK, SAS_TOGGLE, CHUTES, GEAR, LEGS));
        keys.addAll(HOLD_KEYS);
        return List.copyOf(keys);
    }
    private static KeyMapping key(String name, int key) {
        return new KeyMapping("key.beyondthecosmos." + name, AT_THE_CONTROLS, InputConstants.Type.KEYSYM, key, CATEGORY);
    }
    private static final float THROTTLE_RATE = 0.025f;
    public static float throttleRate() {
        return 1f / (20f * CosmosClientConfig.get(CosmosClientConfig.THROTTLE_SECONDS).floatValue());
    }
    private static long toldRcsOff = Long.MIN_VALUE;

    @Nullable private static BlockPos panel;
    private static float throttle;
    private static boolean ignition, jumpWasDown, sentIgnition, rcs, rcsWasDown, sentRcs;
    private static float sent = -1;
    private static int sinceSent, axes, sentAxes;
    private static boolean sas = true, sasWasDown, sentSas;
    private static int hold, sentHold, holdKeysDown;
    private static boolean chutesWasDown, gearWasDown, legsWasDown;
    private static final Vector3f burn = new Vector3f(), sentBurn = new Vector3f();

    static {
        NavTargets.fullThrottleAcceleration = () -> {
            var game = Minecraft.getInstance();
            return panel != null && game.level != null && game.level.getBlockEntity(panel) instanceof ControlPanelBlockEntity entity
                    ? entity.fullAcceleration() : Double.NaN;
        };
    }

    @Nullable public static BlockPos panel() { return panel; }
    public static float throttle() { return throttle; }
    public static boolean ignition() { return ignition; }
    public static boolean rcs() { return rcs; }
    public static int axes() { return axes; }
    public static boolean sas() { return sas; }
    public static int hold() { return hold; }

    public static void claimed(RocketControl.Claim claim) {
        var game = Minecraft.getInstance();
        if (!claim.taken()) {
            if (claim.panel().equals(panel)) letGo();
            return;
        }
        panel = claim.panel();
        missing = 0;
        letUpKeys();
        if (game.level != null && game.level.getBlockEntity(panel) instanceof ControlPanelBlockEntity entity) {
            throttle = entity.throttle();
            ignition = entity.ignition();
            rcs = entity.rcs();
            sas = entity.sas();
            hold = entity.hold();
        }
        jumpWasDown = game.options.keyJump.isDown();
        rcsWasDown = down(RCS_TOGGLE);
        sasWasDown = down(SAS_TOGGLE);
        chutesWasDown = down(CHUTES);
        gearWasDown = down(GEAR);
        legsWasDown = down(LEGS);
        holdKeysDown = holdKeys();
        axes = 0;
        sent = -1;
        RocketHud.reset();
    }
    private static int holdKeys() {
        int bits = 0;
        for (int k = 0; k < HOLD_KEYS.size(); k++) if (down(HOLD_KEYS.get(k))) bits |= 1 << k;
        return bits;
    }

    private static int missing;
    private static final int MISSING_AT_MOST = 40;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (panel == null) return;
        if (game.player == null || game.level == null || !(game.level.getBlockEntity(panel) instanceof ControlPanelBlockEntity)) {
            if (game.player == null || game.level == null || ++missing > MISSING_AT_MOST) letGo();
            return;
        }
        missing = 0;
        RocketHud.tick(game.level, panel);
        if (game.screen != null) return;
        var keys = game.options;
        if (down(LEAVE)) {
            PacketDistributor.sendToServer(new RocketControl.Input(panel, throttle, ignition, rcs, 0, sas, hold, burn.x, burn.y, burn.z, true));
            letGo();
            return;
        }
        if (down(THROTTLE_UP)) throttle += throttleRate();
        if (down(THROTTLE_DOWN)) throttle -= throttleRate();
        if (down(THROTTLE_FULL)) throttle = 1;
        if (down(THROTTLE_CUT)) throttle = 0;
        throttle = Mth.clamp(throttle, 0, 1);
        boolean jump = keys.keyJump.isDown();
        if (jump && !jumpWasDown) {
            if (!ignition) ignition = true;
            else PacketDistributor.sendToServer(new RocketControl.Stage(panel));
        }
        jumpWasDown = jump;
        boolean toggle = down(RCS_TOGGLE);
        if (toggle && !rcsWasDown) {
            rcs = !rcs;
            RocketHud.rcsSwitched(rcs);
        }
        rcsWasDown = toggle;
        boolean turning = down(PITCH_DOWN) || down(PITCH_UP) || down(YAW_LEFT) || down(YAW_RIGHT) || down(ROLL_LEFT) || down(ROLL_RIGHT);
        if (turning && !rcs && game.level.getGameTime() - toldRcsOff > 40) {
            toldRcsOff = game.level.getGameTime();
            game.player.displayClientMessage(Component.translatable("message.beyondthecosmos.rcs_off", RCS_TOGGLE.getTranslatedKeyMessage()), true);
        }
        axes = rcs ? ControlPanelBlockEntity.axes(held(PITCH_UP) - held(PITCH_DOWN), held(YAW_LEFT) - held(YAW_RIGHT),
                held(ROLL_RIGHT) - held(ROLL_LEFT), held(SLIDE_RIGHT) - held(SLIDE_LEFT), held(SLIDE_UP) - held(SLIDE_DOWN),
                held(SLIDE_FORWARD) - held(SLIDE_BACK)) : 0;
        boolean sasKey = down(SAS_TOGGLE), sasPressed = sasKey && !sasWasDown;
        if (sasPressed) sas = !sas;
        sasWasDown = sasKey;
        int holdKeys = holdKeys(), pressed = holdKeys & ~holdKeysDown;
        holdKeysDown = holdKeys;
        if (pressed != 0) {
            hold = Integer.numberOfTrailingZeros(pressed);
            sas = true;
        }
        if (pressed != 0 || sasPressed) {
            var said = !rcs ? Component.translatable("message.beyondthecosmos.rcs_off_hold", RCS_TOGGLE.getTranslatedKeyMessage())
                    : sas ? Component.translatable("message.beyondthecosmos.hold_set",
                            Component.translatable("hud.beyondthecosmos.hold." + hold))
                    : Component.translatable("message.beyondthecosmos.hold_off");
            game.player.displayClientMessage(said, true);
        }
        boolean chutesKey = down(CHUTES);
        if (chutesKey && !chutesWasDown) PacketDistributor.sendToServer(new RocketControl.Chutes(panel));
        chutesWasDown = chutesKey;
        boolean gearKey = down(GEAR), legsKey = down(LEGS);
        if (gearKey && !gearWasDown) PacketDistributor.sendToServer(new LandingStruts.Gear(panel));
        gearWasDown = gearKey;
        if (legsKey && !legsWasDown) {
            legsWasDown = true;
            game.setScreen(new LandingStrutScreen(panel, true));
            return;
        }
        legsWasDown = legsKey;
        var next = hold == ControlPanelBlockEntity.HOLD_MANEUVER ? NavTargets.maneuver() : null;
        if (next != null && next.deltaV().lengthSqr() > 1.0E-4) burn.set((float) next.deltaV().x, (float) next.deltaV().y, (float) next.deltaV().z).normalize();
        else burn.zero();
        boolean burnNow = burn.lengthSquared() > 0, burnSent = sentBurn.lengthSquared() > 0;
        boolean burnTurned = burnNow != burnSent || burnNow && burn.dot(sentBurn) < 0.99999f;
        if (throttle != sent || ignition != sentIgnition || rcs != sentRcs || axes != sentAxes || sas != sentSas || hold != sentHold
                || burnTurned || ++sinceSent >= 10) {
            PacketDistributor.sendToServer(new RocketControl.Input(panel, throttle, ignition, rcs, axes, sas, hold, burn.x, burn.y, burn.z, false));
            sent = throttle;
            sentIgnition = ignition;
            sentRcs = rcs;
            sentAxes = axes;
            sentSas = sas;
            sentHold = hold;
            sentBurn.set(burn);
            sinceSent = 0;
        }
    }
    private static int held(KeyMapping key) { return down(key) ? 1 : 0; }

    @Nullable private static final Field DOWN = downField();
    @Nullable private static Field downField() {
        try {
            var field = KeyMapping.class.getDeclaredField("isDown");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException e) {
            BeyondTheCosmos.LOGGER.warn("Could not reach Minecraft's record of keys held: Shift and Ctrl at the rocket's controls stop the other keys", e);
            return null;
        }
    }
    static boolean down(KeyMapping key) {
        if (panel == null) return false;
        if (DOWN == null || key.getKeyModifier() != KeyModifier.NONE) return key.isDown();
        try { return DOWN.getBoolean(key); } catch (IllegalAccessException e) { return key.isDown(); }
    }

    @SubscribeEvent public static void beforeKeys(ClientTickEvent.Pre event) {
        if (panel == null) return;
        var game = Minecraft.getInstance();
        for (KeyMapping ours : KEYS) {
            while (ours.consumeClick()) {}
            for (KeyMapping theirs : game.options.keyMappings)
                if (theirs != ours && !KEYS.contains(theirs) && theirs.getKey().equals(ours.getKey())) while (theirs.consumeClick()) {}
        }
    }

    @SubscribeEvent public static void input(MovementInputUpdateEvent event) {
        if (panel == null) return;
        var input = event.getInput();
        input.forwardImpulse = 0;
        input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    @SubscribeEvent public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) { letGo(); }

    private static void letGo() {
        panel = null;
        letUpKeys();
    }
    private static void letUpKeys() {
        for (KeyMapping ours : KEYS) ours.setDown(false);
    }

    @SubscribeEvent public static void keyboard(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_REPEAT) return;
        keyMoved(InputConstants.getKey(event.getKey(), event.getScanCode()), event.getAction() == GLFW.GLFW_PRESS);
    }
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Post event) {
        keyMoved(InputConstants.Type.MOUSE.getOrCreate(event.getButton()), event.getAction() == GLFW.GLFW_PRESS);
    }
    private static void keyMoved(InputConstants.Key key, boolean pressed) {
        if (pressed && (panel == null || Minecraft.getInstance().screen != null)) return;
        for (KeyMapping ours : KEYS) {
            var modifier = ours.getKeyModifier();
            if (pressed ? ours.getKey().equals(key) && (modifier == KeyModifier.NONE || modifier.isActive(ours.getKeyConflictContext()))
                    : ours.getKey().equals(key) || modifier.matches(key)) ours.setDown(pressed);
        }
    }

    private static boolean useLetUp = true;
    @SubscribeEvent public static void watchUse(ClientTickEvent.Pre event) {
        if (!Minecraft.getInstance().options.keyUse.isDown()) useLetUp = true;
    }
    @SubscribeEvent public static void clicked(InputEvent.InteractionKeyMappingTriggered event) {
        var game = Minecraft.getInstance();
        if (!event.isUseItem() || game.level == null || game.player == null || !(game.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK
                || !(game.level.getBlockState(hit.getBlockPos()).getBlock() instanceof ControlPanelBlock)) return;
        if (game.player.isSecondaryUseActive() && !(game.player.getMainHandItem().isEmpty() && game.player.getOffhandItem().isEmpty())) return;
        if (useLetUp) {
            useLetUp = false;
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    private RocketControlClient() {}
}
