#version 150

uniform vec4 BtcSpace;
uniform mat4 BtcViewRot;
uniform vec3 BtcSun;
uniform vec3 BtcSunColor;
uniform vec3 BtcShine;
uniform vec3 BtcShineColor;
uniform mat4 BtcShadowMat;
uniform sampler2D BtcShadow;

bool btc_space() {
    return BtcSpace.x > 0.5;
}

vec3 btc_world_pos(mat4 modelView, vec3 position) {
    return (transpose(BtcViewRot) * (modelView * vec4(position, 1.0))).xyz;
}

vec3 btc_world_dir(mat4 modelView, vec3 direction) {
    return mat3(transpose(BtcViewRot)) * (mat3(modelView) * direction);
}

vec3 btc_block(sampler2D lightMap, ivec2 uv2) {
    vec3 lit = texelFetch(lightMap, ivec2(clamp(uv2.x / 16, 0, 15), 0), 0).rgb;
    vec3 none = texelFetch(lightMap, ivec2(0, 0), 0).rgb;
    return max(lit - none, vec3(0.0)) / max(vec3(1.0) - none, vec3(0.001));
}

float btc_shadow(vec3 pos, vec3 n) {
    if (BtcSpace.y < 0.5) {
        return 1.0;
    }
    vec3 at = pos + n * (BtcSpace.z * 1.5);
    if (BtcSpace.y > 1.5) {
        at = BtcSun * 0.8;
    }
    vec4 clip = BtcShadowMat * vec4(at, 1.0);
    vec3 s = clip.xyz / clip.w * 0.5 + 0.5;
    if (s.x <= 0.0 || s.x >= 1.0 || s.y <= 0.0 || s.y >= 1.0 || s.z >= 1.0) {
        return 1.0;
    }
    int size = textureSize(BtcShadow, 0).x;
    vec2 uv = s.xy * float(size) - 0.5;
    vec2 f = fract(uv);
    ivec2 base = ivec2(floor(uv));
    float lit = 0.0;
    for (int i = -1; i <= 2; i++) {
        float wx = 1.0;
        if (i == -1) {
            wx = 1.0 - f.x;
        }
        if (i == 2) {
            wx = f.x;
        }
        for (int j = -1; j <= 2; j++) {
            float wy = 1.0;
            if (j == -1) {
                wy = 1.0 - f.y;
            }
            if (j == 2) {
                wy = f.y;
            }
            ivec2 at = clamp(base + ivec2(i, j), ivec2(0), ivec2(size - 1));
            float blocker = texelFetch(BtcShadow, at, 0).r;
            lit += wx * wy * step(s.z - BtcSpace.w, blocker);
        }
    }
    return lit / 9.0;
}

vec3 btc_space_light(vec3 block, vec3 n, vec3 pos) {
    float len = length(n);
    if (len < 1.0e-4) {
        return block;
    }
    n /= len;
    vec3 light = block + BtcShineColor * max(dot(n, BtcShine), 0.0);
    float sun = max(dot(n, BtcSun), 0.0);
    if (sun > 0.0) {
        light += BtcSunColor * (sun * btc_shadow(pos, n));
    }
    return light;
}

vec3 btc_flw_block(sampler2D lightMap, vec2 light) {
    vec3 lit = texture(lightMap, vec2(clamp(light.x, 0.5 / 16.0, 15.5 / 16.0), 0.5 / 16.0)).rgb;
    vec3 none = texture(lightMap, vec2(0.5 / 16.0, 0.5 / 16.0)).rgb;
    return max(lit - none, vec3(0.0)) / max(vec3(1.0) - none, vec3(0.001));
}

float btc_phase(vec3 toEye, vec3 toLight) {
    float c = clamp(dot(toEye, toLight), -1.0, 1.0);
    float a = acos(c);
    return (sin(a) + (3.14159265 - a) * c) / 3.14159265;
}

vec3 btc_particle_light(vec3 block, vec3 pos) {
    vec3 toEye = BtcSun;
    float away = length(pos);
    if (away > 1.0e-4) {
        toEye = -pos / away;
    }
    vec3 light = block + BtcShineColor * btc_phase(toEye, BtcShine);
    float sun = btc_phase(toEye, BtcSun);
    if (sun > 0.0) {
        light += BtcSunColor * (sun * btc_shadow(pos, BtcSun));
    }
    return light;
}

vec4 btc_tint(vec4 vanilla, vec4 base, vec3 block, vec3 n, vec3 pos) {
    if (!btc_space()) {
        return vanilla;
    }
    return vec4(base.rgb * btc_space_light(block, n, pos), base.a);
}
