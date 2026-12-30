package com.beyondthecosmos.client.compat;

import com.beyondthecosmos.client.space.SpaceSunShadows;
import com.beyondthecosmos.client.space.SpaceSunlight;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;

/** Light in space on Create's moving parts. */
public final class FlywheelSpaceSun {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String SOURCE = "internal/common.frag";
    private static final String HEAD = "float _flw_diffuseFactor()", DIFFUSE = "color.rgb *= diffuseFactor;",
            LIGHT = "lightColor = texture(flw_lightTex, clamp(flw_fragLight, 0.5 / 16.0, 15.5 / 16.0));";
    static final int UNIT = 11;
    private static final String[] NAMES = {"BtcSpace", "BtcViewRot", "BtcSun", "BtcSunColor", "BtcShine", "BtcShineColor",
            "BtcShadowMat", "BtcShadow"};
    private static boolean patched;
    private static String light;
    private static final Map<Object, Program> PROGRAMS = new WeakHashMap<>();
    private static int litFrame = -1, carrying;

    public static boolean patched() { return patched; }
    public static int litFrame() { return litFrame; }
    public static int carrying() { return carrying; }

    public static String patch(ResourceLocation name, String source) {
        if (source == null || name == null || !"flywheel".equals(name.getNamespace()) || !SOURCE.equals(name.getPath())) return source;
        String code = lightSource(), text = source.replace("\r\n", "\n");
        int head = text.indexOf(HEAD);
        if (code == null || head < 0 || count(text, DIFFUSE) != 1 || count(text, LIGHT) != 1) {
            patched = false;
            LOGGER.warn("Flywheel's {} is not as expected; Create's moving parts keep Flywheel's own light in space", name);
            return source;
        }
        String out = text.substring(0, head) + "// (Beyond the Cosmos: light in space, see FlywheelSpaceSun)\n" + code + "\n"
                + text.substring(head);
        out = out.replace(DIFFUSE, "// (Beyond the Cosmos: in space the Sun's angle stands for the shade per face.)\n"
                + "    if (btc_space() && flw_material.useLight) {\n        diffuseFactor = 1.0;\n    }\n    " + DIFFUSE);
        out = out.replace(LIGHT, LIGHT + "\n        // (Beyond the Cosmos: in space the Sun, planetshine and lamps alone.)\n"
                + "        if (btc_space()) {\n"
                + "            lightColor = vec4(btc_space_light(btc_flw_block(flw_lightTex, flw_fragLight), flw_vertexNormal, flw_vertexPos.xyz - flw_cameraPos), 1.0);\n"
                + "        }");
        patched = true;
        LOGGER.info("Flywheel's {} carries the light in space (Create's moving parts lit by the Sun there)", name);
        return out;
    }

    private static int count(String text, String part) {
        int n = 0;
        for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + part.length())) n++;
        return n;
    }

    private static String lightSource() {
        if (light != null) return light;
        try (InputStream in = FlywheelSpaceSun.class.getResourceAsStream("/assets/minecraft/shaders/include/beyondthecosmos_space.glsl")) {
            if (in == null) return null;
            light = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n").replaceFirst("#version[^\\n]*\\n", "");
        } catch (IOException e) {
            LOGGER.warn("Could not read the space light's shader code", e);
        }
        return light;
    }

    public static void bound(Object program) {
        if (!patched) return;
        Program p = PROGRAMS.get(program);
        if (p == null) {
            p = new Program(GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM));
            PROGRAMS.put(program, p);
            if (p.at[0] >= 0) carrying++;
        }
        if (p.at[0] < 0) return;
        boolean lit = SpaceSunlight.litNow();
        int shadow = lit ? SpaceSunlight.shadowTexture() : -1;
        int mode = 0;
        if (lit) mode = shadow >= 0 ? 2 : 1;
        if (mode == 2) bindUnit(shadow);
        else if (SpaceSunShadows.perspective()) bindUnit(SpaceSunlight.missing());
        int frame = SpaceSunlight.frame();
        if (mode == p.mode && (mode == 0 || frame == p.frame)) return;
        p.mode = mode;
        p.frame = frame;
        float[] space = SpaceSunlight.spaceValues(lit, shadow >= 0);
        GL20.glUniform4f(p.at[0], space[0], space[1], space[2], space[3]);
        if (!lit) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer m = stack.mallocFloat(16);
            if (p.at[1] >= 0) GL20.glUniformMatrix4fv(p.at[1], false, SpaceSunlight.viewRot().get(m));
            set3(p.at[2], SpaceSunlight.sunWay());
            set3(p.at[3], SpaceSunlight.sunColor());
            set3(p.at[4], SpaceSunlight.shineWay());
            set3(p.at[5], SpaceSunlight.shineColor());
            if (shadow >= 0 && p.at[6] >= 0) GL20.glUniformMatrix4fv(p.at[6], false, SpaceSunlight.shadowMatrix().get(m));
        }
        litFrame = frame;
    }

    private static void set3(int at, Vector3f v) {
        if (at >= 0) GL20.glUniform3f(at, v.x, v.y, v.z);
    }

    private static void bindUnit(int texture) {
        int active = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + UNIT);
        GlStateManager._bindTexture(texture);
        GlStateManager._activeTexture(active);
    }

    private static final class Program {
        final int[] at = new int[NAMES.length];
        int mode, frame = -1;

        Program(int handle) {
            for (int i = 0; i < NAMES.length; i++) at[i] = handle == 0 ? -1 : GL20.glGetUniformLocation(handle, NAMES[i]);
            if (at[0] >= 0 && at[7] >= 0) GL20.glUniform1i(at[7], UNIT);
        }
    }

    private FlywheelSpaceSun() {}
}
