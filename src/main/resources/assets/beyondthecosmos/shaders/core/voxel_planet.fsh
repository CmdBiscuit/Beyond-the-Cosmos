#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

uniform vec4 ColorModulator;
uniform mat3 BodyFrame;
uniform vec3 SunDir;
uniform float LonOffset;
uniform float Exposure;
uniform vec3 Twilight;
uniform vec4 FlatLight;
uniform vec3 BaseColor;
uniform float Loaded;
uniform vec3 VoxelEye;
uniform vec4 Voxel;
uniform vec2 VoxelLevels;
uniform float VoxelNear;
uniform float LightModel;
uniform float SkyLight;
uniform vec3 WallTint;

in vec3 viewPosition;
out vec4 fragColor;

const float PI = 3.14159265;
const float QUARTER = 0.78539816;
const float FOOT_SHADE = 0.27, FOOT_REACH = 0.45;
const float EDGE_REACH = 0.32, EDGE_PIXELS = 1.5, EDGE_LEAN = 1.0;
const float EDGE_GLOW = 0.55;

int faceOf(vec3 p) {
    vec3 a = abs(p);
    if (a.x >= a.y && a.x >= a.z) {
        if (p.x > 0.0) return 0;
        return 1;
    }
    if (a.y >= a.z) {
        if (p.y > 0.0) return 2;
        return 3;
    }
    if (p.z > 0.0) return 4;
    return 5;
}
void axes(int f, out vec3 m, out vec3 u, out vec3 v) {
    if (f == 0) { m = vec3(1.0, 0.0, 0.0); u = vec3(0.0, 0.0, -1.0); v = vec3(0.0, 1.0, 0.0); }
    else if (f == 1) { m = vec3(-1.0, 0.0, 0.0); u = vec3(0.0, 0.0, 1.0); v = vec3(0.0, 1.0, 0.0); }
    else if (f == 2) { m = vec3(0.0, 1.0, 0.0); u = vec3(1.0, 0.0, 0.0); v = vec3(0.0, 0.0, -1.0); }
    else if (f == 3) { m = vec3(0.0, -1.0, 0.0); u = vec3(1.0, 0.0, 0.0); v = vec3(0.0, 0.0, 1.0); }
    else if (f == 4) { m = vec3(0.0, 0.0, 1.0); u = vec3(1.0, 0.0, 0.0); v = vec3(0.0, 1.0, 0.0); }
    else { m = vec3(0.0, 0.0, -1.0); u = vec3(-1.0, 0.0, 0.0); v = vec3(0.0, 1.0, 0.0); }
}
vec2 facePlace(vec3 p, vec3 m, vec3 u, vec3 v) {
    return atan(vec2(dot(p, u), dot(p, v)) / dot(p, m)) / QUARTER;
}
vec3 placeDirection(vec2 place, vec3 m, vec3 u, vec3 v) {
    vec2 g = tan(place * QUARTER);
    return m + g.x * u + g.y * v;
}
ivec2 blockAt(vec2 place) {
    int n = int(Voxel.x);
    return clamp(ivec2(floor((place + 1.0) * 0.5 * Voxel.x)), ivec2(0), ivec2(n - 1));
}
vec4 block(int f, ivec2 ij) {
    int n = int(Voxel.x);
    int row = f / 3;
    return texelFetch(Sampler1, ivec2((f - row * 3) * n + ij.x, row * n + ij.y), 0);
}
float levelOf(vec4 b) { return floor(b.a * 255.0 + 0.5); }
float levelRadius(float level) { return 1.0 + (level - Voxel.y) * Voxel.z; }
float levelToward(vec3 p) {
    int f = faceOf(p);
    vec3 m, u, v;
    axes(f, m, u, v);
    return levelOf(block(f, blockAt(facePlace(p, m, u, v))));
}

const int TILE = 8;
float tileTop(int f, ivec2 tile) {
    int n = int(Voxel.x) / TILE;
    int row = f / 3;
    return levelRadius(levelOf(texelFetch(Sampler1, ivec2((f - row * 3) * n + tile.x, row * n + tile.y), 3)));
}

float leave(ivec2 from, ivec2 to, vec3 m, vec3 u, vec3 v, vec3 o, vec3 d, out vec3 wall) {
    float best = 1.0e30;
    wall = vec3(0.0);
    vec2 lo = tan((vec2(from) * 2.0 / Voxel.x - 1.0) * QUARTER);
    vec2 hi = tan((vec2(to) * 2.0 / Voxel.x - 1.0) * QUARTER);
    vec3 n = u - lo.x * m;
    float dn = dot(d, n);
    if (dn < 0.0) {
        float t = -dot(o, n) / dn;
        if (t < best) { best = t; wall = -n; }
    }
    n = u - hi.x * m;
    dn = dot(d, n);
    if (dn > 0.0) {
        float t = -dot(o, n) / dn;
        if (t < best) { best = t; wall = n; }
    }
    n = v - lo.y * m;
    dn = dot(d, n);
    if (dn < 0.0) {
        float t = -dot(o, n) / dn;
        if (t < best) { best = t; wall = -n; }
    }
    n = v - hi.y * m;
    dn = dot(d, n);
    if (dn > 0.0) {
        float t = -dot(o, n) / dn;
        if (t < best) { best = t; wall = n; }
    }
    return best;
}

int follow(vec3 o, vec3 d, float t, float far, int steps, out float hit, out vec3 normal, out int hitFace, out ivec2 hitBlock,
           out float footRadius) {
    hit = far;
    normal = vec3(0.0);
    hitFace = 0;
    hitBlock = ivec2(0);
    footRadius = 0.0;
    vec3 came = vec3(0.0);
    float b = dot(o, d), oo = dot(o, o);
    int checkedFace = -1;
    ivec2 checkedTile = ivec2(-1);
    for (int k = 0; k < 400; k++) {
        if (k >= steps) return -1;
        float nudge = 2.0e-6 * (1.0 + t);
        vec3 p = o + d * (t + nudge);
        int f = faceOf(p);
        vec3 m, u, v;
        axes(f, m, u, v);
        ivec2 ij = blockAt(facePlace(p, m, u, v));
        vec3 at = o + d * t;
        ivec2 tile = ij / TILE;
        if (f != checkedFace || tile != checkedTile) {
            vec3 tileWall;
            float across = min(leave(tile * TILE, tile * TILE + TILE, m, u, v, o, d, tileWall), far);
            float tileHigh = tileTop(f, tile);
            vec3 lowest = o + d * clamp(-b, t, across);
            if (dot(lowest, lowest) > tileHigh * tileHigh && dot(at, at) > tileHigh * tileHigh) {
                if (across >= far) return 0;
                t = max(across, t + nudge);
                came = tileWall;
                continue;
            }
            checkedFace = f;
            checkedTile = tile;
        }
        float top = levelRadius(levelOf(block(f, ij)));
        vec3 wall;
        float leaves = min(leave(ij, ij + 1, m, u, v, o, d, wall), far);
        if (dot(at, at) <= top * top) {
            if (k > 0) {
                hit = t;
                normal = normalize(-came);
                hitFace = f;
                hitBlock = ij;
                footRadius = levelRadius(levelToward(o + d * max(t - 2.0 * nudge, 0.0)));
                return 2;
            }
        } else {
            float c = oo - top * top, h = b * b - c;
            if (h >= 0.0) {
                float s = sqrt(h);
                float near = -b - s;
                if (b < 0.0) near = c / (s - b);
                if (near >= t && near <= leaves) {
                    hit = near;
                    normal = normalize(o + d * near);
                    hitFace = f;
                    hitBlock = ij;
                    footRadius = top;
                    return 1;
                }
            }
        }
        if (leaves >= far) return 0;
        t = max(leaves, t + nudge);
        came = wall;
    }
    return -1;
}

vec2 crossings(vec3 o, vec3 d, float r) {
    float b = dot(o, d), c = dot(o, o) - r * r, h = b * b - c;
    if (h < 0.0) return vec2(1.0, -1.0);
    float s = sqrt(h);
    float far = -b + s;
    float near = -b - s;
    if (b < 0.0) near = c / (s - b);
    return vec2(near, far);
}

float blockHash(int f, ivec2 ij) {
    vec3 p = vec3(float(ij.x) * 0.1031, float(ij.y) * 0.1030, float(f) * 0.0973 + 0.37);
    p = fract(p);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float opposition(float phase) {
    float halfAngle = acos(clamp(phase, -1.0, 1.0)) * 0.5;
    return (1.0 + 0.45 / (1.0 + tan(halfAngle) / 0.06)) / 1.45;
}
float phase;

vec3 sunlit(float facing, float seen, float shadow, float sunUp) {
    if (FlatLight.w > 0.5) return FlatLight.rgb;
    float direct = max(facing, 0.0);
    if (LightModel > 0.5) {
        direct = 0.0;
        if (facing > 0.0) direct = 2.0 * facing / (facing + max(seen, 0.0)) * opposition(phase);
    }
    float light = direct * shadow + SkyLight * smoothstep(-0.02, 0.25, sunUp);
    float dusk = clamp(1.0 + sunUp / Twilight.y, 0.0, 1.0);
    light += Twilight.x * dusk * dusk * (3.0 - 2.0 * dusk);
    light = pow(min(1.0, light * Exposure), 1.0 / 2.2);
    float warm = exp(-(sunUp - 0.02) * (sunUp - 0.02) / 0.012) * Twilight.z;
    return vec3(min(1.0, light * (1.0 + warm * 0.4)), light * (1.0 - warm * 0.15), light * (1.0 - warm * 0.45));
}

vec4 photo(vec3 own) {
    if (Loaded < 0.5) return vec4(BaseColor, 1.0);
    float lon = atan(-own.z, own.x) + LonOffset;
    float lat = asin(clamp(own.y, -1.0, 1.0));
    vec2 uv = vec2(fract(lon / (2.0 * PI) + 0.5), 0.5 - lat / PI);
    return textureLod(Sampler0, uv, 0.0);
}

vec4 shadeRay(vec3 d, vec3 o, vec3 sun, float pixel, float edgeWidth, float across, float shown, float top) {
    phase = dot(sun, -d);
    float b1 = dot(o, d), c1 = dot(o, o) - 1.0, h1 = b1 * b1 - c1;
    float edge = clamp(h1 / edgeWidth + 0.5, 0.0, 1.0);
    vec2 shell = crossings(o, d, top);
    float sphereNear = c1 / (sqrt(max(h1, 0.0)) - b1);

    vec3 colour = vec3(0.0);
    float alpha = 0.0;
    if (shown < 1.0 && edge > 0.0 && b1 < 0.0) {
        vec3 normal = normalize(o + d * sphereNear);
        float facing = dot(normal, sun);
        colour = photo(normal).rgb * sunlit(facing, dot(normal, -d), 1.0, facing);
        alpha = edge;
    }
    if (shown > 0.0 && shell.y >= max(shell.x, 0.0)) {
        float hit;
        vec3 normal;
        int f;
        ivec2 ij;
        float foot;
        int kind = follow(o, d, max(max(shell.x, 0.0), VoxelNear), shell.y, 300, hit, normal, f, ij, foot);
        vec3 blockColour = vec3(0.0);
        float blockAlpha = 0.0;
        if (kind > 0) {
            vec3 at = o + d * hit;
            vec3 up = normalize(at);
            vec4 here = block(f, ij);
            float level = levelOf(here);
            vec3 base = here.rgb;
            base *= 1.0 + (blockHash(f, ij) - 0.5) * 0.09 * smoothstep(1.5, 4.0, across);
            float shade = 1.0;
            vec3 m, u, v;
            axes(f, m, u, v);
            if (kind == 1) {
                vec2 in01 = clamp((facePlace(at, m, u, v) + 1.0) * 0.5 * Voxel.x - vec2(ij), 0.0, 1.0);
                vec3 alongU = normalize(u - up * dot(u, up)), alongV = normalize(v - up * dot(v, up));
                float edgeReach = min(EDGE_REACH, EDGE_PIXELS / max(across, 1.0e-3));
                vec3 bent = up;
                float occluded = 0.0;
                for (int k = 0; k < 8; k++) {
                    ivec2 off = ivec2(-1, 0);
                    if (k == 1) off = ivec2(1, 0);
                    else if (k == 2) off = ivec2(0, -1);
                    else if (k == 3) off = ivec2(0, 1);
                    else if (k == 4) off = ivec2(-1, -1);
                    else if (k == 5) off = ivec2(1, -1);
                    else if (k == 6) off = ivec2(-1, 1);
                    else if (k == 7) off = ivec2(1, 1);
                    ivec2 next = ij + off;
                    float nextLevel;
                    if (next.x >= 0 && next.y >= 0 && next.x < int(Voxel.x) && next.y < int(Voxel.x)) nextLevel = levelOf(block(f, next));
                    else nextLevel = levelToward(placeDirection((vec2(next) + 0.5) * 2.0 / Voxel.x - 1.0, m, u, v));
                    float taller = nextLevel - level;
                    if (taller == 0.0) continue;
                    float gapX = in01.x;
                    if (off.x > 0) gapX = 1.0 - in01.x;
                    float gapY = in01.y;
                    if (off.y > 0) gapY = 1.0 - in01.y;
                    float apart = length(vec2(gapX, gapY));
                    if (off.x == 0) apart = gapY;
                    if (off.y == 0) apart = gapX;
                    if (taller < 0.0) {
                        if (k < 4) bent += (alongU * float(off.x) + alongV * float(off.y)) * (1.0 - smoothstep(0.0, edgeReach, apart)) * min(-taller, 2.0) * 0.5 * EDGE_LEAN;
                        continue;
                    }
                    float weight = 1.0;
                    if (k >= 4) weight = 0.6;
                    occluded += (1.0 - smoothstep(0.0, FOOT_REACH, apart)) * clamp(taller / 2.0, 0.35, 1.0) * weight;
                }
                normal = normalize(bent);
                shade = 1.0 - FOOT_SHADE * min(occluded, 1.0);
            } else {
                float levels = (length(at) - foot) / Voxel.z;
                float bright = min(min(base.r, base.g), base.b);
                vec3 rock = base * WallTint;
                base = mix(rock, base * 0.92, smoothstep(0.45, 0.7, bright));
                shade = 1.0 - 0.35 * (1.0 - smoothstep(0.0, 1.2, levels));
                float levelPixels = Voxel.z / (pixel * hit);
                float seam = fract((length(at) - 1.0) / Voxel.z + 0.5);
                shade *= 1.0 - 0.18 * smoothstep(6.0, 12.0, levelPixels) * (1.0 - smoothstep(0.0, 0.07, min(seam, 1.0 - seam)));
            }
            float facing = dot(normal, sun), sunUp = dot(up, sun);
            float shadow = 1.0;
            if (facing > 0.0 && FlatLight.w < 0.5) {
                float sHit;
                vec3 sNormal;
                int sf;
                ivec2 sij;
                float sFoot;
                vec3 from = at + normal * (2.0e-6 * (1.0 + hit)) + up * 1.0e-6;
                vec2 toSun = crossings(from, sun, top);
                int blocked = follow(from, sun, 0.0, max(toSun.y, 0.0), 120, sHit, sNormal, sf, sij, sFoot);
                if (blocked > 0) shadow = 0.0;
            }
            float seen = dot(normal, -d);
            blockColour = base * sunlit(facing, seen, shadow, sunUp) * shade;
            if (kind == 1 && FlatLight.w < 0.5) {
                float extra = max(facing - max(sunUp, 0.0), 0.0) * shadow;
                blockColour += vec3(1.0, 0.86, 0.78) * EDGE_GLOW * extra * sunlit(1.0, 1.0, 1.0, sunUp).g * max(max(base.r, base.g), base.b);
            }
            if (FlatLight.w > 0.5 && kind == 2) blockColour *= 0.75;
            blockAlpha = 1.0;
        } else if (kind < 0 && edge > 0.0 && b1 < 0.0) {
            vec3 normal2 = normalize(o + d * sphereNear);
            float facing = dot(normal2, sun);
            blockColour = photo(normal2).rgb * sunlit(facing, dot(normal2, -d), 1.0, facing);
            blockAlpha = edge;
        }
        float covered = mix(alpha, blockAlpha, shown);
        colour = (colour * alpha * (1.0 - shown) + blockColour * blockAlpha * shown) / max(covered, 1.0e-6);
        alpha = covered;
    } else if (shown > 0.0) {
        alpha *= 1.0 - shown;
    }
    return vec4(min(colour, vec3(1.0)) * alpha, alpha);
}

void main() {
    vec3 ray = normalize(viewPosition);
    vec3 rayX = dFdx(ray), rayY = dFdy(ray);
    float pixel = max(max(length(rayX), length(rayY)), 1.0e-9);
    vec3 o = VoxelEye;
    vec3 d = normalize(BodyFrame * ray);
    vec3 sun = normalize(BodyFrame * SunDir);
    float b1 = dot(o, d), c1 = dot(o, o) - 1.0, h1 = b1 * b1 - c1;
    float edgeWidth = max(fwidth(h1), 1.0e-9);
    float edge = clamp(h1 / edgeWidth + 0.5, 0.0, 1.0);
    float top = levelRadius(VoxelLevels.y) + max(0.5 * Voxel.z, 1.0e-5);
    vec2 shell = crossings(o, d, top);
    bool blocks = Voxel.w > 0.5;
    if (!blocks && (edge <= 0.0 || b1 >= 0.0)) discard;
    if (blocks && shell.y < max(shell.x, 0.0) && (edge <= 0.0 || b1 >= 0.0)) discard;

    float sphereNear = c1 / (sqrt(max(h1, 0.0)) - b1);
    float distance = -b1;
    if (h1 >= 0.0 && b1 < 0.0) distance = sphereNear;
    float across = (0.5 * PI / Voxel.x) / (pixel * max(distance, 1.0e-6));
    float shown = 0.0;
    if (blocks) shown = smoothstep(0.55, 1.25, across);

    int samples = 1;
    if (shown > 0.0 && across < 3.0) samples = 4;
    vec4 sum = vec4(0.0);
    for (int s = 0; s < 4; s++) {
        if (s >= samples) break;
        vec3 r = ray;
        if (samples > 1) {
            vec2 offset = vec2(-0.125, -0.375);
            if (s == 1) offset = vec2(0.375, -0.125);
            else if (s == 2) offset = vec2(0.125, 0.375);
            else if (s == 3) offset = vec2(-0.375, 0.125);
            r = normalize(ray + rayX * offset.x + rayY * offset.y);
        }
        sum += shadeRay(normalize(BodyFrame * r), o, sun, pixel, edgeWidth, across, shown, top);
    }
    sum /= float(samples);
    if (sum.a <= 0.0) discard;
    fragColor = vec4(min(sum.rgb / sum.a, vec3(1.0)), sum.a) * ColorModulator;
}