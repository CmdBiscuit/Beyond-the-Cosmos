package com.beyondthecosmos.client.compat;

import com.beyondthecosmos.BeyondTheCosmos;
import java.lang.reflect.Method;

/** Shader packs, through Iris. */
public final class ShaderPacks {
    private static boolean looked;
    private static Object api, config;
    private static Method inUse, shadowPass, enabled, setEnabled, sunPath, packName;

    private static void look() {
        if (looked) return;
        looked = true;
        try {
            Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            api = type.getMethod("getInstance").invoke(null);
            inUse = type.getMethod("isShaderPackInUse");
            shadowPass = type.getMethod("isRenderingShadowPass");
            try {
                sunPath = type.getMethod("getSunPathRotation");
            } catch (NoSuchMethodException older) {
                sunPath = null;
            }
            config = type.getMethod("getConfig").invoke(api);
            Class<?> configType = Class.forName("net.irisshaders.iris.api.v0.IrisApiConfig");
            enabled = configType.getMethod("areShadersEnabled");
            setEnabled = configType.getMethod("setShadersEnabledAndApply", boolean.class);
            try {
                packName = Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPackName");
            } catch (ReflectiveOperationException older) {
                packName = null;
            }
            BeyondTheCosmos.LOGGER.info("Iris found: shader packs are handled");
        } catch (ClassNotFoundException absent) {
            api = null;
        } catch (ReflectiveOperationException | RuntimeException broken) {
            api = null;
            BeyondTheCosmos.LOGGER.warn("Iris is installed but its API could not be reached; shader packs are left alone", broken);
        }
    }

    public static boolean available() { look(); return api != null; }

    public static boolean inUse() { return available() && call(inUse, api); }

    public static boolean renderingShadows() { return available() && call(shadowPass, api); }

    public static float sunPathRotation() {
        if (!available() || sunPath == null) return 0;
        try {
            return (float) sunPath.invoke(api);
        } catch (ReflectiveOperationException | RuntimeException broken) {
            return 0;
        }
    }

    public static String packName() {
        if (!available() || packName == null) return "";
        try {
            Object name = packName.invoke(null);
            return name == null ? "" : name.toString();
        } catch (ReflectiveOperationException | RuntimeException broken) {
            return "";
        }
    }

    public static boolean enabled() { return available() && call(enabled, config); }

    public static void setEnabled(boolean on) {
        if (!available()) return;
        try {
            setEnabled.invoke(config, on);
        } catch (ReflectiveOperationException | RuntimeException broken) {
            BeyondTheCosmos.LOGGER.warn("Could not switch shader packs {}", on ? "on" : "off", broken);
        }
    }

    private static boolean call(Method method, Object target) {
        try {
            return (boolean) method.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException broken) {
            return false;
        }
    }

    private ShaderPacks() {}
}
