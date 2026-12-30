package com.beyondthecosmos.client.compat;

import com.beyondthecosmos.client.space.SpaceSunlight;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;

/** Light in space under Sodium. */
public final class SodiumSpaceSun {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String VERTEX = "blocks/block_layer_opaque.vsh", FRAGMENT = "blocks/block_layer_opaque.fsh";
    private static final String V_OUT = "out vec4 v_Color;", V_LIGHT = "v_Color = _vert_color * texture(u_LightTex, _vert_tex_light_coord);",
            F_IN = "in vec4 v_Color;", F_COLOR = "color *= v_Color;";
    private static final int UNIT = 6;
    private static boolean vertex, fragment;
    private static String light;
    private static final Map<Integer, int[]> locations = new HashMap<>();
    private static final String[] NAMES = {"BtcSpace", "BtcViewRot", "BtcSun", "BtcSunColor", "BtcShine", "BtcShineColor",
            "BtcShadowMat", "BtcShadow"};

    public static boolean patched() { return vertex && fragment; }

    public static String patch(ResourceLocation name, String source) {
        if (source == null || !"sodium".equals(name.getNamespace())) return source;
        String patched;
        if (name.getPath().equals(VERTEX)) {
            patched = patchVertex(source);
            vertex = patched != null;
        } else if (name.getPath().equals(FRAGMENT)) {
            patched = patchFragment(source);
            fragment = patched != null;
        } else return source;
        locations.clear();
        if (patched == null) {
            LOGGER.warn("Sodium's {} is not as expected; space keeps Sodium's own light", name);
            return source;
        }
        return patched;
    }

    private static String patchVertex(String source) {
        String code = lightSource();
        if (code == null || !source.contains(V_OUT) || !source.contains(V_LIGHT) || !source.contains("vec3 position =")
                || !source.contains("u_ModelViewMatrix")) return null;
        int main = source.indexOf("void main()");
        if (main < 0) return null;
        String head = source.substring(0, main).replace(V_OUT, V_OUT + "\n// (Beyond the Cosmos: light in space, see SpaceSunlight)\n"
                + "out vec4 btc_Color;\nout vec3 btc_Block;\nout vec3 btc_Pos;\n");
        return head + code + "\n" + source.substring(main).replace(V_LIGHT, V_LIGHT + "\n    btc_Color = _vert_color;\n"
                + "    btc_Block = max(texture(u_LightTex, vec2(_vert_tex_light_coord.x, 0.5 / 16.0)).rgb"
                + " - texture(u_LightTex, vec2(0.5 / 16.0)).rgb, vec3(0.0))"
                + " / max(vec3(1.0) - texture(u_LightTex, vec2(0.5 / 16.0)).rgb, vec3(0.001));\n"
                + "    btc_Pos = btc_world_pos(u_ModelViewMatrix, position);");
    }

    private static String patchFragment(String source) {
        int in = source.indexOf(F_IN), end = in < 0 ? -1 : source.indexOf('\n', in);
        String code = lightSource();
        if (end < 0 || !source.contains(F_COLOR) || code == null) return null;
        String inputs = "// (Beyond the Cosmos: light in space, see SpaceSunlight)\n"
                + "in vec4 btc_Color;\nin vec3 btc_Block;\nin vec3 btc_Pos;\n" + code + "\n";
        return (source.substring(0, end + 1) + inputs + source.substring(end + 1)).replace(F_COLOR,
                "if (btc_space()) {\n"
                + "        vec3 btcNormal = normalize(cross(dFdx(btc_Pos), dFdy(btc_Pos)));\n"
                + "        if (dot(btcNormal, btc_Pos) > 0.0) btcNormal = -btcNormal;\n"
                + "        color *= vec4(btc_Color.rgb * btc_space_light(btc_Block, btcNormal, btc_Pos), btc_Color.a);\n"
                + "    } else {\n"
                + "        color *= v_Color;\n"
                + "    }");
    }

    private static String lightSource() {
        if (light != null) return light;
        try (InputStream in = SodiumSpaceSun.class.getResourceAsStream("/assets/minecraft/shaders/include/beyondthecosmos_space.glsl")) {
            if (in == null) return null;
            light = new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceFirst("#version[^\\n]*\\n", "");
        } catch (IOException e) {
            LOGGER.warn("Could not read the space light's shader code", e);
        }
        return light;
    }

    public static void setUniforms() {
        if (!patched()) return;
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        if (program == 0) return;
        int[] at = locations.computeIfAbsent(program, p -> {
            int[] found = new int[NAMES.length];
            for (int i = 0; i < NAMES.length; i++) found[i] = GL20.glGetUniformLocation(p, NAMES[i]);
            return found;
        });
        if (at[0] < 0) return;
        boolean lit = SpaceSunlight.litNow();
        int shadow = lit ? SpaceSunlight.shadowTexture() : -1;
        float[] space = SpaceSunlight.spaceValues(lit, shadow >= 0);
        GL20.glUniform4f(at[0], space[0], space[1], space[2], space[3]);
        if (!lit) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer m = stack.mallocFloat(16);
            if (at[1] >= 0) GL20.glUniformMatrix4fv(at[1], false, SpaceSunlight.viewRot().get(m));
            set3(at[2], SpaceSunlight.sunWay());
            set3(at[3], SpaceSunlight.sunColor());
            set3(at[4], SpaceSunlight.shineWay());
            set3(at[5], SpaceSunlight.shineColor());
            if (shadow >= 0 && at[6] >= 0) GL20.glUniformMatrix4fv(at[6], false, SpaceSunlight.shadowMatrix().get(m));
        }
        if (shadow >= 0 && at[7] >= 0) {
            int active = GlStateManager._getActiveTexture();
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + UNIT);
            GlStateManager._bindTexture(shadow);
            GlStateManager._activeTexture(active);
            GL20.glUniform1i(at[7], UNIT);
        }
    }

    private static void set3(int at, Vector3f v) {
        if (at >= 0) GL20.glUniform3f(at, v.x, v.y, v.z);
    }

    private SodiumSpaceSun() {}
}
