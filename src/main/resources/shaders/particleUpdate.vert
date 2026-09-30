#version 330 core
layout(location = 0) in vec4 aPlace;
layout(location = 1) in vec4 aMotion;
layout(location = 2) in vec4 aLook;
layout(location = 3) in vec4 aExtra;

uniform float uDelta;
uniform float uTime;
uniform vec3  uWind;
uniform int   uCollide;
uniform mat4  uSeen;
uniform mat4  uSeenInverse;
uniform sampler2D uDepth;

out vec4 oPlace;
out vec4 oMotion;
out vec4 oLook;
out vec4 oExtra;

const int GLOW = 0;
const int SPARK = 1;
const int FIRE = 2;
const int SMOKE = 3;
const int DUST = 4;
const int LEAF = 5;

vec3 swirl(vec3 p, float t, float seed) {
    return vec3(sin(p.y * 1.7 + t * 1.3 + seed) + sin(p.z * 2.3 - t * 0.9),
                sin(p.z * 1.9 + t * 1.1) * 0.5,
                sin(p.x * 2.1 - t * 1.2 + seed) + sin(p.y * 1.3 + t * 0.7));
}

vec3 unproject(vec2 uv) {
    vec4 world = uSeenInverse * vec4(uv * 2.0 - 1.0, texture(uDepth, uv).r * 2.0 - 1.0, 1.0);
    return world.xyz / world.w;
}

void bounce(inout vec3 p, inout vec3 v, vec3 before) {
    vec4 clip = uSeen * vec4(p, 1.0);

    if (clip.w <= 0.05) {
        return;
    }

    vec3 ndc = clip.xyz / clip.w;

    if (any(greaterThan(abs(ndc.xy), vec2(0.98)))) {
        return;
    }

    vec2 uv = ndc.xy * 0.5 + 0.5;
    float surface = texture(uDepth, uv).r;

    if (surface >= 0.9999 || ndc.z * 0.5 + 0.5 <= surface) {
        return;
    }

    vec3 hit = unproject(uv);
    if (distance(hit, p) > 0.5 + length(v) * uDelta) {
        return;
    }

    vec2 texel = 1.0 / vec2(textureSize(uDepth, 0));
    vec3 n = normalize(cross(unproject(uv + vec2(texel.x * 2.0, 0.0)) - hit, unproject(uv + vec2(0.0, texel.y * 2.0)) - hit));

    if (dot(n, before - hit) < 0.0) {
        n = -n;
    }
    if (dot(v, n) < 0.0) {
        v = reflect(v, n) * 0.45;
        v -= n * dot(v, n) * 0.3;
    }
    p = hit + n * 0.02;
}

void main() {
    oLook = aLook;
    oExtra = aExtra;
    float age = aPlace.w + uDelta;
    float life = aMotion.w;

    if (aPlace.w >= life) {
        oPlace = aPlace;
        oMotion = aMotion;
        return;
    }

    int kind = int(aExtra.x + 0.5);
    float seed = aExtra.y;
    vec3 p = aPlace.xyz;
    vec3 v = aMotion.xyz;
    float t = age / max(life, 0.001);
    float drag = 0.6;
    vec3 force = vec3(0.0, -2.0, 0.0);

    if (kind == SPARK) {
        drag = 0.35;
        force = vec3(0.0, -9.81, 0.0);
    } else if (kind == FIRE) {
        drag = 2.2;
        force = vec3(0.0, 3.2, 0.0) + swirl(p * 2.0, uTime * 2.0, seed) * 1.6 + uWind * 0.08;
    } else if (kind == SMOKE) {
        drag = 0.9;
        force = vec3(0.0, 0.9 * (1.0 - t), 0.0) + swirl(p * 0.8, uTime * 0.6, seed) * 0.7 + uWind * 0.25;
    } else if (kind == DUST) {
        drag = 1.4;
        force = vec3(0.0, -0.05, 0.0) + swirl(p * 0.6, uTime * 0.4, seed) * 0.25 + uWind * 0.3;
    } else if (kind == LEAF) {
        drag = 1.6;
        force = vec3(0.0, -1.2, 0.0) + swirl(p * 1.3, uTime * 1.5, seed) * 1.2 + uWind * 0.5;
    }

    v += force * uDelta;
    v *= max(0.0, 1.0 - drag * uDelta);
    vec3 before = p;
    p += v * uDelta;

    if ((kind == SPARK || kind == LEAF) && uCollide == 1) {
        bounce(p, v, before);
    }

    oPlace = vec4(p, age);
    oMotion = vec4(v, life);
}
