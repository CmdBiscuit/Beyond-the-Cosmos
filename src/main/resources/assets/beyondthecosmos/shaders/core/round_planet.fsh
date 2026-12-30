#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler2;
uniform sampler2D Sampler3;

uniform vec4 ColorModulator;
uniform vec3 SphereCenter;
uniform float SphereC;
uniform mat3 BodyFrame;
uniform vec3 SunDir;
uniform float LonOffset;
uniform float LightModel;
uniform float Exposure;
uniform vec3 Twilight;
uniform vec4 FlatLight;
uniform float Layer;
uniform float CloudShadows;
uniform float CloudSpin;
uniform float SpinOffset;
uniform vec3 BaseColor;
uniform float Loaded;
uniform float SunTime;
uniform float Giant;
uniform vec3 Rings;
uniform vec2 Flow;
uniform float Lightning;
uniform float CloudBlocks;

in vec3 viewPosition;
out vec4 fragColor;

const float PI = 3.14159265;

vec2 mapUv(vec3 d, float shift) {
    float lon = atan(-d.z, d.x) + LonOffset + shift;
    float lat = asin(clamp(d.y, -1.0, 1.0));
    return vec2(fract(lon / (2.0 * PI) + 0.5), 0.5 - lat / PI);
}

vec4 sampleMap(sampler2D map, vec2 uv) {
    vec2 dx = dFdx(uv), dy = dFdy(uv);
    vec2 shifted = vec2(fract(uv.x + 0.5), uv.y);
    vec2 sdx = dFdx(shifted), sdy = dFdy(shifted);
    if (abs(sdx.x) + abs(sdy.x) < abs(dx.x) + abs(dy.x)) {
        dx = sdx;
        dy = sdy;
    }
    return textureGrad(map, uv, dx, dy);
}
vec4 sampleMapAt(sampler2D map, vec2 at, vec2 uv) {
    vec2 dx = dFdx(uv), dy = dFdy(uv);
    vec2 shifted = vec2(fract(uv.x + 0.5), uv.y);
    vec2 sdx = dFdx(shifted), sdy = dFdy(shifted);
    if (abs(sdx.x) + abs(sdy.x) < abs(dx.x) + abs(dy.x)) {
        dx = sdx;
        dy = sdy;
    }
    return textureGrad(map, at, dx, dy);
}

float opposition(float phase) {
    float halfAngle = acos(clamp(phase, -1.0, 1.0)) * 0.5;
    return (1.0 + 0.45 / (1.0 + tan(halfAngle) / 0.06)) / 1.45;
}

float hash(vec3 p) {
    p = fract(p * 0.3183099 + 0.1);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}
float noise(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(mix(hash(i), hash(i + vec3(1.0, 0.0, 0.0)), f.x), mix(hash(i + vec3(0.0, 1.0, 0.0)), hash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y);
    float b = mix(mix(hash(i + vec3(0.0, 0.0, 1.0)), hash(i + vec3(1.0, 0.0, 1.0)), f.x), mix(hash(i + vec3(0.0, 1.0, 1.0)), hash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y);
    return mix(a, b, f.z);
}
vec3 cells(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    float d1 = 8.0, d2 = 8.0, id = 0.0;
    for (int x = -1; x <= 1; x++)
        for (int y = -1; y <= 1; y++)
            for (int z = -1; z <= 1; z++) {
                vec3 g = vec3(float(x), float(y), float(z));
                vec3 c = i + g;
                vec3 r = g + vec3(hash(c), hash(c + 17.31), hash(c + 41.73)) * 0.85 + 0.075 - f;
                float d = dot(r, r);
                if (d < d1) { d2 = d1; d1 = d; id = hash(c + 5.11); }
                else if (d < d2) d2 = d;
            }
    return vec3(sqrt(d1), sqrt(d2), id);
}
float granule(vec3 p) {
    vec3 c = cells(p);
    float middle = 1.0 - smoothstep(0.05, 0.8, c.x);
    float lane = smoothstep(0.0, 0.22, c.y - c.x);
    return (0.4 + 0.6 * middle) * (0.45 + 0.55 * lane) * (0.85 + 0.3 * c.z);
}
float granules(vec3 d, float scale, float t) {
    float phase = t / 40.0, age = fract(phase), turn = floor(phase);
    vec3 p = d * scale;
    p += (vec3(noise(p * 0.23), noise(p * 0.23 + 7.7), noise(p * 0.23 + 3.3)) - 0.5) * 1.2;
    float ga = granule(p + vec3(turn * 3.7, turn * 1.9, turn * 5.3));
    float gb = granule(p + vec3((turn + 1.0) * 3.7, (turn + 1.0) * 1.9, (turn + 1.0) * 5.3));
    return mix(ga, gb, smoothstep(0.0, 1.0, age));
}
float shows(float footprint, float scale) { return 1.0 - smoothstep(0.3, 0.7, footprint * scale); }

vec3 limbColour(float mu) {
    mu = max(mu, 1.0e-4);
    return vec3(1.0 - 0.3 * pow(1.0 - mu, 4.0), 0.25 + 0.73 * pow(mu, 0.45), 0.05 + 0.87 * pow(mu, 1.1));
}

vec3 photosphere(vec3 d, float mu, float footprint, float mottling) {
    float t = SunTime;
    float light = 1.0 + (mottling - 0.5) * 0.04;
    float contrast = 0.3 + 0.7 * mu;
    float large = shows(footprint, 60.0) * smoothstep(0.01, 0.03, footprint * 60.0) * contrast;
    float coarse = shows(footprint, 170.0) * contrast, fine = shows(footprint, 560.0) * contrast;
    if (large > 0.0) light *= 1.0 + (granules(d, 60.0, t * 0.5 + 23.0) - 0.5) * 0.14 * large;
    if (coarse > 0.0) light *= 1.0 + (granules(d, 170.0, t) - 0.5) * 0.26 * coarse;
    if (fine > 0.0) light *= 1.0 + (granules(d, 560.0, t * 1.3 + 11.0) - 0.5) * 0.22 * fine;
    float spot = 1.0, faculae = 0.0;
    vec3 tint = vec3(1.0);
    for (int k = 0; k < 9; k++) {
        float life = floor((t + float(k) * 1800.0) / 10800.0);
        float seed = float(k) * 7.31 + life * 13.17;
        float hemisphere = hash(vec3(seed, 3.0, 4.0)) < 0.5 ? -1.0 : 1.0;
        float latitude = (0.14 + 0.42 * hash(vec3(seed, 1.0, 2.0))) * hemisphere;
        float longitude = hash(vec3(seed, 5.0, 6.0)) * 2.0 * PI;
        float grown = smoothstep(0.0, 0.15, fract((t + float(k) * 1800.0) / 10800.0)) * (1.0 - smoothstep(0.8, 1.0, fract((t + float(k) * 1800.0) / 10800.0)));
        vec3 centre = vec3(cos(latitude) * cos(longitude), sin(latitude), -cos(latitude) * sin(longitude));
        float near = dot(d, centre);
        if (near < 0.93) continue;
        float apart = sqrt(max(0.0, 2.0 - 2.0 * near));
        faculae += (1.0 - smoothstep(0.08, 0.2, apart)) * noise(d * 120.0 + seed) * grown;
        vec3 east = normalize(cross(vec3(0.0, 1.0, 0.0), centre));
        for (int s = 0; s < 3; s++) {
            float along = float(s) * 0.05 + 0.012 * hash(vec3(seed, float(s), 9.0));
            float leader = s == 0 ? 1.4 : 0.8;
            float reach = s == 0 ? 2.4 : 1.8;
            float size = (0.012 + 0.018 * hash(vec3(seed, float(s), 7.0))) * leader * grown;
            if (size <= 0.0005) continue;
            vec3 at = normalize(centre - east * along + vec3(0.0, 0.004 * float(s), 0.0));
            float r = sqrt(max(0.0, 2.0 - 2.0 * dot(d, at))) / size;
            if (r > reach * 1.3) continue;
            vec3 around = normalize(d - at * dot(d, at) + vec3(1.0e-7));
            float spotSeed = seed + float(s) * 3.3;
            float ragged = 1.0 + 0.36 * (noise(around * 2.5 + spotSeed) - 0.5);
            float filaments = noise(around * 8.0 + spotSeed) * 0.6 + noise(around * 17.0 + spotSeed) * 0.4;
            float penumbra = 1.0 - smoothstep(reach - 0.55, reach, r / ragged);
            float umbra = 1.0 - smoothstep(0.7, 1.0, r / (1.0 + 0.2 * (noise(around * 3.0 + spotSeed * 1.7) - 0.5)));
            spot = min(spot, mix(1.0, mix(mix(0.42, 0.80, filaments), 0.14, umbra), penumbra));
            tint = mix(tint, vec3(1.0, 0.88, 0.74), penumbra * (1.0 - umbra));
            if (umbra > 0.0) tint = mix(tint, vec3(1.0, 0.80, 0.64), umbra);
        }
    }
    light *= 1.0 + 0.35 * faculae * pow(1.0 - mu, 1.5);
    return clamp(limbColour(mu) * light * spot * tint * 0.96, 0.0, 1.0);
}

float detail(vec3 own, vec2 uv) {
    float texels = max(length(dFdx(uv)), length(dFdy(uv))) * float(textureSize(Sampler0, 0).x);
    float shown = 1.0 - smoothstep(0.25, 0.7, texels);
    if (shown <= 0.0) return 1.0;
    vec3 p = own * float(textureSize(Sampler0, 0).x) * 0.25;
    float grain = noise(p) * 0.6 + noise(p * 3.7) * 0.4;
    return 1.0 + (grain - 0.5) * 0.28 * shown;
}

float giantDetail(vec3 own, float footprint) {
    float frequency = float(textureSize(Sampler0, 0).x) / PI;
    float strength = 0.16;
    float light = 1.0;
    for (int i = 0; i < 5; i++) {
        float shown = shows(footprint, frequency);
        if (shown > 0.0) {
            vec3 p = vec3(own.x, own.y * 4.0, own.z) * frequency + float(i) * 19.7;
            light *= 1.0 + (noise(p) - 0.5) * 2.0 * strength * shown;
        }
        frequency *= 4.0;
        strength *= 0.8;
    }
    return light;
}

const float SPOT_LON = -48.2, SPOT_LAT = -19.9, SPOT_WIDE = 8.8, SPOT_HIGH = 4.6;
const float SWEEP = 5.0, SPOT_SWEEP = 50.0;
const float EDDY_SWEEP = 2.5, EDDY_SIZE = 13.0;

float jet(float lat, float at, float width) {
    float x = (lat - at) / width;
    return exp(-x * x);
}
float saturnWinds(float lat) {
    return 1.0 * jet(lat, 0.0, 16.0)
            + 0.3 * jet(lat, 41.5, 3.4) - 0.05 * jet(lat, 49.0, 3.0) + 0.25 * jet(lat, 55.5, 3.0) + 0.18 * jet(lat, 65.0, 2.6)
            + 2.5 * jet(lat, 86.5, 2.6)
            + 0.28 * jet(lat, -41.0, 3.4) - 0.05 * jet(lat, -48.5, 3.0) + 0.22 * jet(lat, -54.5, 3.0) + 0.18 * jet(lat, -64.5, 2.6)
            + 0.15 * jet(lat, -73.5, 2.4) - 2.5 * jet(lat, -86.5, 3.0);
}
float winds(float lat) {
    if (Giant > 1.5) return saturnWinds(lat);
    return 0.7 * jet(lat, 0.0, 8.5)
            - 0.2 * jet(lat, 15.4, 2.2) + 1.0 * jet(lat, 21.2, 2.0) - 0.22 * jet(lat, 28.3, 2.2) + 0.25 * jet(lat, 32.0, 2.0)
            - 0.1 * jet(lat, 35.4, 2.0) + 0.18 * jet(lat, 39.3, 2.2) + 0.15 * jet(lat, 44.2, 2.4)
            - 0.4 * jet(lat, -17.3, 2.2) + 0.35 * jet(lat, -23.6, 2.2) - 0.15 * jet(lat, -29.2, 2.0) + 0.28 * jet(lat, -32.5, 2.0)
            + 0.25 * jet(lat, -39.3, 2.2) + 0.2 * jet(lat, -49.3, 2.6);
}
float swirls(vec3 d) {
    return noise(d * EDDY_SIZE) + 0.5 * noise(d * (EDDY_SIZE * 2.0 + 1.0) + 5.3);
}
vec2 eddies(vec3 d, float lon, float lat) {
    float l = radians(lon), p = radians(lat), cp = cos(p), sp = sin(p), cl = cos(l), sl = sin(l);
    vec3 east = vec3(-sl, 0.0, -cl), north = vec3(-sp * cl, cp, sp * sl);
    float h = 0.004, here = swirls(d);
    float toEast = (swirls(d + east * h) - here) / h, toNorth = (swirls(d + north * h) - here) / h;
    float belts = max(jet(lat, 14.5, 6.0), jet(lat, -13.5, 6.0));
    float strength = (0.35 + 0.65 * belts) * (1.0 - smoothstep(50.0, 68.0, abs(lat))) * EDDY_SWEEP / EDDY_SIZE;
    if (Giant > 1.5) strength = 0.3 * (1.0 - smoothstep(50.0, 68.0, abs(lat))) * EDDY_SWEEP / EDDY_SIZE;
    return vec2(-toNorth * strength / max(cp, 0.2), toEast * strength);
}
vec2 carried(float lon, float lat, vec2 from, float wind, vec2 eddy, float swirl, float narrow, float turn) {
    float angle = radians(swirl * turn), ca = cos(angle), sa = sin(angle);
    vec2 was = vec2(ca * from.x + sa * from.y, -sa * from.x + ca * from.y);
    return vec2(lon + (was.x - from.x) * SPOT_WIDE / narrow - (wind + eddy.x) * turn, lat + (was.y - from.y) * SPOT_HIGH - eddy.y * turn);
}
vec3 directionOf(vec2 lonLat) {
    float lon = radians(lonLat.x), lat = radians(lonLat.y), c = cos(lat);
    return vec3(c * cos(lon), sin(lat), -c * sin(lon));
}
void giantFlow(vec3 d, out vec3 first, out vec3 second, out float share) {
    float lat = degrees(asin(clamp(d.y, -1.0, 1.0))), lon = degrees(atan(-d.z, d.x));
    float narrow = cos(radians(SPOT_LAT));
    vec2 from = vec2((mod(lon - SPOT_LON + 180.0, 360.0) - 180.0) * narrow / SPOT_WIDE, (lat - SPOT_LAT) / SPOT_HIGH);
    float ring = length(from);
    float inSpot = 1.0 - smoothstep(1.0, 1.6, ring);
    if (Giant > 1.5) inSpot = 0.0;
    float wind = winds(lat) * (1.0 - inSpot) * SWEEP * Flow.y;
    float swirl = smoothstep(0.1, 0.5, ring) * (1.0 - smoothstep(1.0, 1.5, ring)) * SPOT_SWEEP * Flow.y;
    if (Giant > 1.5) swirl = 0.0;
    vec2 eddy = eddies(d, lon, lat) * (1.0 - inSpot) * Flow.y;
    float place = mix(0.5 + 0.5 * sin(lat * 0.11 + 0.8), 0.3 + 0.5 * ring, inSpot);
    float one = fract(Flow.x + place), other = fract(one + 0.5);
    first = directionOf(carried(lon, lat, from, wind, eddy, swirl, narrow, one - 0.5));
    second = directionOf(carried(lon, lat, from, wind, eddy, swirl, narrow, other - 0.5));
    share = abs(2.0 * one - 1.0);
}

vec3 saturnHexagon(vec3 ground, vec3 own, float footprint) {
    float away = degrees(acos(clamp(own.y, -1.0, 1.0)));
    if (away > 24.0) return ground;
    float angle = atan(own.z, own.x), sixth = 1.0471976;
    float side = cos(0.5235988) / cos(mod(angle, sixth) - 0.5235988);
    float how = smoothstep(2.5, 8.0, away) * (1.0 - smoothstep(15.0, 24.0, away));
    float six = away + how * (away / side * 0.955 - away);
    float soft = max(degrees(footprint) * 1.5, 0.12);
    float line = 1.0 - smoothstep(0.22, 0.22 + soft, abs(six - 12.4));
    float collar = smoothstep(12.6, 12.6 + soft, six) * (1.0 - smoothstep(14.4, 15.6, six));
    float within = 1.0 - smoothstep(12.2 - soft, 12.2, six);
    float eye = 1.0 - smoothstep(1.0, 1.0 + max(soft, 0.5), away);
    ground *= mix(vec3(1.0), vec3(0.80, 0.86, 0.96), 0.55 * within);
    ground *= 1.0 + 0.10 * collar;
    ground *= 1.0 - 0.34 * line;
    return ground * (1.0 - 0.6 * eye);
}

float giantLightning(vec3 d, float footprint, float seconds) {
    const float CELLS = 26.0, SPOT = 0.0035;
    vec3 cell = floor(d * CELLS);
    float slot = seconds * 0.8 + hash(cell + 3.7) * 7.0, n = floor(slot), since = fract(slot) / 0.8;
    float chance = hash(cell * 1.31 + vec3(n * 0.37, n * 0.11, n * 0.73));
    if (chance > 0.012) return 0.0;
    vec3 at = normalize((cell + 0.2 + 0.6 * vec3(hash(cell + 11.1), hash(cell + 23.3), hash(cell + 41.7))) / CELLS);
    float strokes = 1.0 + floor(chance * 330.0), glow = 0.0, begins = 0.0;
    for (int i = 0; i < 4; i++) {
        float after = since - begins;
        if (float(i) < strokes && after > 0.0) glow += (1.0 - 0.18 * float(i)) * min(after / 0.008, 1.0) * exp(-after / 0.05);
        begins += 0.05 + 0.09 * hash(cell + float(i) * 5.3 + n * 0.19);
    }
    float size = max(SPOT, footprint * 1.6), away = length(d - at) / size;
    return glow * exp(-away * away) * max(SPOT / size, 0.6);
}

vec3 blockMiddle(vec3 p, float n) {
    vec3 a = abs(p);
    vec3 m = vec3(0.0, 0.0, -1.0), u = vec3(-1.0, 0.0, 0.0), v = vec3(0.0, 1.0, 0.0);
    if (a.x >= a.y && a.x >= a.z) {
        m = vec3(1.0, 0.0, 0.0); u = vec3(0.0, 0.0, -1.0); v = vec3(0.0, 1.0, 0.0);
        if (p.x < 0.0) { m = vec3(-1.0, 0.0, 0.0); u = vec3(0.0, 0.0, 1.0); }
    } else if (a.y >= a.z) {
        m = vec3(0.0, 1.0, 0.0); u = vec3(1.0, 0.0, 0.0); v = vec3(0.0, 0.0, -1.0);
        if (p.y < 0.0) { m = vec3(0.0, -1.0, 0.0); v = vec3(0.0, 0.0, 1.0); }
    } else if (p.z > 0.0) {
        m = vec3(0.0, 0.0, 1.0); u = vec3(1.0, 0.0, 0.0);
    }
    vec2 place = atan(vec2(dot(p, u), dot(p, v)) / dot(p, m)) / 0.78539816;
    vec2 middle = (clamp(floor((place + 1.0) * 0.5 * n), 0.0, n - 1.0) + 0.5) * 2.0 / n - 1.0;
    vec2 g = tan(middle * 0.78539816);
    return normalize(m + g.x * u + g.y * v);
}

void main() {
    vec3 ray = normalize(viewPosition);
    float pixel = max(max(length(dFdx(ray)), length(dFdy(ray))), 1.0e-9);
    float b = dot(ray, SphereCenter);
    float h = b * b - SphereC;
    float edge = clamp(h / max(fwidth(h), 1.0e-9) + 0.5, 0.0, 1.0);
    if (edge <= 0.0 || b <= 0.0) discard;
    float t = SphereC / (b + sqrt(max(h, 0.0)));
    vec3 normal = normalize(ray * t - SphereCenter);
    vec3 own = BodyFrame * normal;
    float ownFootprint = length(fwidth(own));
    vec3 toCamera = -ray;
    float sun = dot(normal, SunDir);
    float seen = dot(normal, toCamera);
    float phase = dot(SunDir, toCamera);
    float shift = SpinOffset;
    if (Layer > 0.5) shift = CloudSpin;
    vec2 uv = mapUv(own, shift);
    vec3 sunOwn = BodyFrame * SunDir;
    float sunHigh = sunOwn.y;
    if (abs(sunHigh) < 1.0e-4) sunHigh = 1.0e-4;
    vec3 through = own - sunOwn * (own.y / sunHigh);
    float ringU = (length(through.xz) - Rings.x) / Rings.y;
    float ringSpan = fwidth(ringU);
    vec4 colour = vec4(BaseColor, 1.0);
    vec3 driftOne = own, driftOther = own;
    float driftShare = 0.0;
    if (Giant > 0.5) {
        giantFlow(own, driftOne, driftOther, driftShare);
        if (Loaded > 0.5) colour = mix(sampleMapAt(Sampler0, mapUv(driftOne, shift), uv), sampleMapAt(Sampler0, mapUv(driftOther, shift), uv), driftShare);
    } else if (Loaded > 0.5) {
        colour = sampleMap(Sampler0, uv);
    }

    if (LightModel > 2.5) {
        float mu = max(seen, 0.0);
        float c = cos(SpinOffset), s = sin(SpinOffset);
        vec3 turned = vec3(c * own.x - s * own.z, own.y, s * own.x + c * own.z);
        float footprint = length(fwidth(own));
        float mottling = Loaded > 0.5 ? dot(colour.rgb, vec3(0.3, 0.5, 0.2)) / max(dot(BaseColor, vec3(0.3, 0.5, 0.2)), 0.05) * 0.5 : 0.5;
        vec3 face = photosphere(turned, mu, footprint, clamp(mottling, 0.0, 1.0));
        float dist2 = dot(SphereCenter, SphereCenter);
        float across = asin(clamp(sqrt(max(dist2 - SphereC, 0.0) / max(dist2, 1.0e-9)), 0.0, 1.0)) / pixel;
        face = mix(face, vec3(1.0, 0.97, 0.9), 0.92 * (1.0 - smoothstep(20.0, 80.0, across)));
        fragColor = vec4(face, edge) * ColorModulator;
        return;
    }

    float light;
    if (LightModel > 1.5) {
        light = 0.0;
        if (sun > 0.0) light = pow(sun, 0.75) * pow(max(seen, 0.05), -0.25);
    } else if (LightModel > 0.5) {
        light = 0.0;
        if (sun > 0.0) light = 2.0 * sun / (sun + max(seen, 0.0)) * opposition(phase);
    } else {
        light = max(sun, 0.0);
    }
    if (Rings.z > 0.5 && light > 0.0 && own.y * sunOwn.y < 0.0 && ringU > 0.0 && ringU < 1.0) {
        float hides = min(textureLod(Sampler3, vec2(ringU, 0.5), log2(max(ringSpan * float(textureSize(Sampler3, 0).x), 1.0))).a, 0.985);
        light *= pow(1.0 - hides, 1.0 / max(abs(sunOwn.y), 0.02));
    }
    float dusk = clamp(1.0 + sun / Twilight.y, 0.0, 1.0);
    light += Twilight.x * dusk * dusk * (3.0 - 2.0 * dusk);
    light = pow(min(1.0, light * Exposure), 1.0 / 2.2);
    float warm = exp(-(sun - 0.02) * (sun - 0.02) / 0.012) * Twilight.z;
    vec3 lit = vec3(min(1.0, light * (1.0 + warm * 0.4)), light * (1.0 - warm * 0.15), light * (1.0 - warm * 0.45));

    if (Layer > 0.5 && Layer < 1.5) {
        float cover = 0.0;
        if (Loaded > 0.5) cover = smoothstep(0.08, 0.85, colour.r);
        if (Loaded > 0.5 && CloudBlocks > 0.5) {
            float c = cos(CloudSpin), s = sin(CloudSpin);
            vec3 middle = blockMiddle(vec3(own.x * c + own.z * s, own.y, -own.x * s + own.z * c), CloudBlocks);
            float texels = float(textureSize(Sampler0, 0).x) * 0.25 / CloudBlocks;
            cover = smoothstep(0.22, 0.62, textureLod(Sampler0, mapUv(middle, 0.0), log2(max(texels, 1.0))).r);
        }
        fragColor = vec4(lit, cover * edge) * ColorModulator;
        return;
    }
    if (FlatLight.w > 0.5) lit = FlatLight.rgb;
    vec3 ground = colour.rgb * lit;
    if (Giant > 0.5) {
        float streaks = mix(giantDetail(driftOne, ownFootprint), giantDetail(driftOther, ownFootprint), driftShare);
        streaks = 1.0 + (streaks - 1.0) / sqrt(driftShare * driftShare + (1.0 - driftShare) * (1.0 - driftShare));
        ground *= mix(1.0, streaks, smoothstep(0.02, 0.1, seen));
        if (Giant > 1.5) ground = saturnHexagon(ground, own, ownFootprint);
        if (FlatLight.w < 0.5 && Lightning > 0.0) ground += vec3(0.72, 0.82, 1.0) * giantLightning(own, ownFootprint, Flow.x * 10.0) * (1.0 - smoothstep(-0.1, 0.03, sun)) * Lightning;
    } else if (Loaded > 0.5) {
        ground *= detail(own, uv);
    }
    if (CloudShadows > 0.0 && Loaded > 0.5) {
        vec3 toSunOwn = BodyFrame * SunDir;
        float cloud = smoothstep(0.08, 0.85, sampleMap(Sampler2, mapUv(normalize(own + toSunOwn * 0.004), CloudSpin)).r);
        ground *= 1.0 - CloudShadows * cloud * smoothstep(0.0, 0.2, sun);
    }
    float shown = edge;
    if (Giant > 0.5 && FlatLight.w > 0.5) shown *= smoothstep(0.0, 0.14, seen);
    fragColor = vec4(min(ground, vec3(1.0)), shown) * ColorModulator;
}
