#version 330 core
in vec2 vNdc;

const float PI = 3.14159265359;

uniform mat4 uInvViewProj;
uniform vec3 uViewPos;

uniform vec3 uSkyColor;
uniform vec3 uZenithColor;
uniform vec3 uGroundColor;

uniform vec3  uSunDir;
uniform vec3  uSunColor;
uniform float uSunSize;
uniform int   uMoon;
uniform int   uDisc;

uniform int   uAtmosphere;
uniform sampler2D uSkyView;
uniform vec3  uSunTo;
uniform vec3  uMoonTo;
uniform vec3  uSunOutside;
uniform vec3  uSunLight;
uniform float uNight;

uniform float uClouds;
uniform vec2  uCloudOffset;
uniform vec3  uLightTo;
uniform vec3  uLightColor;
uniform float uOvercast;
uniform vec3  uCloudLight;
uniform float uFlash;

out vec4 FragColor;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + 0.1);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);

    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x),
                   mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x),
                   mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float cloudHash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float cloudNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(cloudHash(i), cloudHash(i + vec2(1, 0)), f.x),
               mix(cloudHash(i + vec2(0, 1)), cloudHash(i + vec2(1, 1)), f.x), f.y);
}

float cloudDensity(vec2 xz, int octaves) {
    vec2 p = (xz + uCloudOffset) * 0.00055;
    float sum = 0.0;
    float amplitude = 0.5;

    for (int i = 0; i < 5; i++) {
        if (i >= octaves) {
            break;
        }
        sum += cloudNoise(p) * amplitude;
        p = mat2(1.6, 1.2, -1.2, 1.6) * p + 3.7;
        amplitude *= 0.5;
    }

    float edge = 1.0 - uClouds;
    return smoothstep(edge, edge + 0.28, sum / 0.97);
}

vec3 stars(vec3 dir) {
    vec3 cell = floor(dir * 420.0);
    float chance = hash(cell);

    if (chance < 0.9935) {
        return vec3(0.0);
    }

    vec3 centre = (cell + 0.2 + 0.6 * vec3(hash(cell + 3.1), hash(cell + 5.7), hash(cell + 9.3))) / 420.0;
    float spot = smoothstep(0.0011, 0.0, length(dir - normalize(centre)));
    float warmth = hash(cell + 7.0);
    float bright = pow((chance - 0.9935) / 0.0065, 6.0) * 2.4 + 0.05;
    float twinkle = 0.8 + 0.2 * sin(dot(cell, vec3(1.3, 2.1, 0.7)) + uCloudOffset.x * 0.01);

    return mix(vec3(0.75, 0.82, 1.0), vec3(1.0, 0.88, 0.72), warmth) * spot * bright * twinkle * 6.0;
}

vec3 moonDisc(vec3 dir, vec3 light, float cosAngle) {
    float edge = 1.0 - uSunSize;
    float disc = float(uDisc) * smoothstep(uSunSize - edge * 0.08, uSunSize + edge * 0.08, cosAngle);
    vec3 side = normalize(cross(light, vec3(0.0, 1.0, 0.001)));
    vec3 up = cross(side, light);
    vec2 face = vec2(dot(dir, side), dot(dir, up)) / sqrt(max(1.0 - uSunSize * uSunSize, 0.0001));
    float limb = sqrt(max(1.0 - dot(face, face), 0.0));
    float maria = 0.72 + 0.28 * noise(vec3(face * 4.0, 1.7)) * noise(vec3(face * 9.0, 3.1) + 2.0) * 2.0;
    return vec3(0.92, 0.94, 1.0) * (0.55 + 0.45 * limb) * maria * 2.2 * disc;
}

vec3 atmosphere(vec3 dir) {
    float elevation = asin(clamp(dir.y, -1.0, 1.0));
    vec2 level = normalize(uSunTo.xz + vec2(1e-5, 0.0));
    vec2 flatDir = normalize(dir.xz + vec2(1e-5, 0.0));
    float azimuth = acos(clamp(dot(level, flatDir), -1.0, 1.0));
    float v = 0.5 + 0.5 * sign(elevation) * sqrt(abs(elevation) / (PI * 0.5));
    return texture(uSkyView, vec2(azimuth / PI, v)).rgb * uSunOutside;
}

vec4 clouds(vec3 dir, vec3 behind) {
    if ((uClouds <= 0.0 && uOvercast <= 0.0) || dir.y <= 0.01) {
        return vec4(0.0);
    }

    float height = 1600.0 - uViewPos.y;
    float t = height / dir.y;
    vec2 xz = uViewPos.xz + dir.xz * t;
    float density = cloudDensity(xz, 5);

    if (density <= 0.001 && uOvercast <= 0.0) {
        return vec4(0.0);
    }

    vec3 light = normalize(uLightTo);
    vec2 toward = light.xz / max(light.y, 0.15);
    float shade = cloudDensity(xz + toward * 120.0, 3) + cloudDensity(xz + toward * 320.0, 3) * 0.7;
    float beer = exp(-shade * 1.8);
    float powder = 1.0 - exp(-density * 3.0);
    float c = dot(dir, light);
    float phase = mix(0.8, 2.2, pow(max(c, 0.0), 6.0));

    vec3 lit = uLightColor * beer * powder * phase * 0.33;
    vec3 ambient = atmosphere(vec3(0.0, 1.0, 0.0)) * 3.2 * (0.55 + 0.45 * (1.0 - density));
    vec3 color = lit + ambient;
    float fade = smoothstep(0.01, 0.18, dir.y);
    float alpha = clamp(density * 1.2, 0.0, 1.0) * fade;
    color = mix(behind, color, smoothstep(0.0, 0.12, dir.y) * 0.85 + 0.15);

    if (uOvercast > 0.0) {
        float body = cloudDensity(xz * 1.9 + 311.0, 4);
        vec3 deck = uCloudLight * (0.78 + 0.35 * density - 0.3 * body);
        color = mix(color, deck, uOvercast);
        alpha = mix(alpha, fade, uOvercast);
    }

    color += vec3(0.75, 0.8, 1.0) * uFlash * (0.5 + 0.9 * density);
    return vec4(color, alpha);
}

void main() {
    vec4 far = uInvViewProj * vec4(vNdc, 1.0, 1.0);
    vec3 dir = normalize(far.xyz / far.w - uViewPos);

    if (uAtmosphere == 1) {
        vec3 sky = atmosphere(dir);

        if (dir.y < 0.0) {
            sky = mix(sky, pow(uSkyColor, vec3(2.2)), smoothstep(0.0, -0.03, dir.y));
        }

        float sunCos = dot(dir, normalize(uSunTo));
        float edge = 1.0 - uSunSize;
        float disc = float(uDisc) * smoothstep(uSunSize - edge * 0.05, uSunSize + edge * 0.05, sunCos);
        sky += uSunLight * disc * 18.0 * smoothstep(-0.01, 0.01, dir.y) * (1.0 - uOvercast);

        sky += stars(dir) * smoothstep(0.0, 0.15, dir.y) * uNight * (1.0 - uOvercast);
        float moonUp = smoothstep(-0.05, 0.35, uMoonTo.y);
        sky += vec3(0.002, 0.0032, 0.0068) * uNight * (0.25 + 0.75 * moonUp) * (1.0 - 0.6 * max(dir.y, 0.0));

        if (uMoonTo.y > -0.05 && uOvercast < 0.99) {
            vec3 moon = normalize(uMoonTo);
            float moonCos = dot(dir, moon);
            sky += moonDisc(dir, moon, moonCos) * (0.15 + 0.85 * uNight) * smoothstep(-0.01, 0.01, dir.y) * (1.0 - uOvercast);
            sky += vec3(0.6, 0.7, 0.9) * pow(max(moonCos, 0.0), 60.0) * 0.03 * uNight;
        }

        vec4 cloud = clouds(dir, sky);
        sky = mix(sky, cloud.rgb, cloud.a);
        sky = mix(sky, pow(uSkyColor, vec3(2.2)) + vec3(0.75, 0.8, 1.0) * uFlash * 0.4,
                  uOvercast * (1.0 - smoothstep(-0.02, 0.22, dir.y)));
        FragColor = vec4(sky, 1.0);
        return;
    }

    vec3 horizon = pow(uSkyColor, vec3(2.2));
    vec3 zenith  = pow(uZenithColor, vec3(2.2));
    vec3 ground  = pow(uGroundColor, vec3(2.2));

    vec3 sky = mix(horizon, zenith, pow(clamp(dir.y, 0.0, 1.0), 0.55));
    float above = smoothstep(-0.02, 0.03, dir.y);
    vec3 light = normalize(uSunDir);
    float cosAngle = dot(dir, light);
    float edge = 1.0 - uSunSize;

    if (uMoon == 1) {
        sky += stars(dir) * smoothstep(0.0, 0.15, dir.y);

        float glow = float(uDisc) * pow(max(cosAngle, 0.0), 900.0) * 0.35 + pow(max(cosAngle, 0.0), 60.0) * 0.04;
        vec3 moon = moonDisc(dir, light, cosAngle);
        float disc = float(uDisc) * smoothstep(uSunSize - edge * 0.08, uSunSize + edge * 0.08, cosAngle);

        sky = mix(sky, moon / max(disc, 0.0001), disc) + vec3(0.6, 0.7, 0.9) * glow;
    } else {
        float disc = float(uDisc) * smoothstep(uSunSize - edge * 0.05, uSunSize + edge * 0.05, cosAngle);
        float glow = float(uDisc) * pow(max(cosAngle, 0.0), 400.0) * 0.8 + pow(max(cosAngle, 0.0), 12.0) * 0.06;

        sky += uSunColor * (disc * 18.0 + glow);
    }

    FragColor = vec4(mix(ground, sky, above), 1.0);
}
