#version 330 core
in vec2 vNdc;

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

vec3 stars(vec3 dir) {
    vec3 cell = floor(dir * 180.0);
    float chance = hash(cell);

    if (chance < 0.985) {
        return vec3(0.0);
    }

    vec3 centre = (cell + 0.5) / 180.0;
    float spot = smoothstep(0.0035, 0.0, length(dir - normalize(centre)));
    float warmth = hash(cell + 7.0);

    return mix(vec3(0.75, 0.82, 1.0), vec3(1.0, 0.9, 0.75), warmth) * spot * (chance - 0.985) * 90.0;
}

void main() {
    vec4 far = uInvViewProj * vec4(vNdc, 1.0, 1.0);
    vec3 dir = normalize(far.xyz / far.w - uViewPos);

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

        float disc = float(uDisc) * smoothstep(uSunSize - edge * 0.08, uSunSize + edge * 0.08, cosAngle);
        vec3 side = normalize(cross(light, vec3(0.0, 1.0, 0.001)));
        vec3 up = cross(side, light);
        vec2 face = vec2(dot(dir, side), dot(dir, up)) / sqrt(max(1.0 - uSunSize * uSunSize, 0.0001));
        float limb = sqrt(max(1.0 - dot(face, face), 0.0));
        float maria = 0.72 + 0.28 * noise(vec3(face * 4.0, 1.7)) * noise(vec3(face * 9.0, 3.1) + 2.0) * 2.0;
        vec3 moon = vec3(0.92, 0.94, 1.0) * (0.55 + 0.45 * limb) * maria * 2.2;

        float glow = float(uDisc) * pow(max(cosAngle, 0.0), 900.0) * 0.35 + pow(max(cosAngle, 0.0), 60.0) * 0.04;

        sky = mix(sky, moon, disc) + vec3(0.6, 0.7, 0.9) * glow;
    } else {
        float disc = float(uDisc) * smoothstep(uSunSize - edge * 0.05, uSunSize + edge * 0.05, cosAngle);
        float glow = float(uDisc) * pow(max(cosAngle, 0.0), 400.0) * 0.8 + pow(max(cosAngle, 0.0), 12.0) * 0.06;

        sky += uSunColor * (disc * 18.0 + glow);
    }

    FragColor = vec4(mix(ground, sky, above), 1.0);
}
