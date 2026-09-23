#version 330 core
layout(location = 0) in vec2 aBlade;

uniform mat4  uViewProj;
uniform vec3  uEye;
uniform vec3  uWind;
uniform float uTime;
uniform vec4  uPush;
uniform float uReach;

uniform sampler2D uGround;
uniform sampler2D uSplat;
uniform vec4  uArea;
uniform vec2  uHeightRange;
uniform ivec2 uCell;
uniform float uCellSize;
uniform int   uPerCell;
uniform int   uGrassLayer;
uniform float uBladeHeight;
uniform vec4  uWaterArea;
uniform float uWaterLevel;

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vUV;
out vec4 vTangent;
out vec3 vTint;

invariant gl_Position;

uint hash(uint x) {
    x ^= x >> 16;
    x *= 0x7feb352du;
    x ^= x >> 15;
    x *= 0x846ca68bu;
    x ^= x >> 16;
    return x;
}

float random(inout uint seed) {
    seed = hash(seed);
    return float(seed & 0xffffu) / 65535.0;
}

vec2 groundUV(vec2 xz) {
    return ((xz - uArea.xy) / uArea.z * (uArea.w - 1.0) + 0.5) / uArea.w;
}

float heightAt(vec2 xz) {
    return textureLod(uGround, groundUV(xz), 0.0).r * uHeightRange.y + uHeightRange.x;
}

void hide() {
    vWorldPos = vec3(0.0);
    vNormal = vec3(0.0, 1.0, 0.0);
    vUV = vec2(0.0);
    vTangent = vec4(1.0, 0.0, 0.0, 1.0);
    vTint = vec3(0.0);
    gl_Position = vec4(0.0, 0.0, 2.0, 1.0);
}

void main() {
    uint seed = hash(uint(gl_InstanceID) + hash(uint(uCell.x) * 7919u + hash(uint(uCell.y))));
    vec2 xz = (vec2(uCell) + vec2(random(seed), random(seed))) * uCellSize;
    float yaw = random(seed) * 6.2831853;
    float size = 0.6 + random(seed) * 0.8;
    float keep = random(seed);
    float width = 0.018 + random(seed) * 0.02;
    float shade = 0.75 + random(seed) * 0.45;
    float phase = random(seed) * 6.2831853;
    float tilt = (random(seed) - 0.5) * 0.5;
    float dry = random(seed) < 0.25 ? random(seed) : 0.0;

    vec4 splat = textureLod(uSplat, groundUV(xz), 0.0);
    float weight = uGrassLayer == 0 ? splat.r : uGrassLayer == 1 ? splat.g : uGrassLayer == 2 ? splat.b : splat.a;

    float step = uArea.z / (uArea.w - 1.0);
    float h = heightAt(xz);
    float dx = heightAt(xz + vec2(step, 0.0)) - heightAt(xz - vec2(step, 0.0));
    float dz = heightAt(xz + vec2(0.0, step)) - heightAt(xz - vec2(0.0, step));
    vec3 ground = normalize(vec3(-dx, 2.0 * step, -dz));

    bool wet = xz.x > uWaterArea.x && xz.y > uWaterArea.y && xz.x < uWaterArea.z && xz.y < uWaterArea.w
            && h < uWaterLevel + 0.1;

    if (keep > smoothstep(0.25, 0.75, weight) || ground.y < 0.82 || wet) {
        hide();
        return;
    }

    vec3 root = vec3(xz.x, h - 0.02, xz.y);
    float height = uBladeHeight * size * (0.5 + 0.5 * weight);
    float far = distance(uEye, root);
    float thin = 1.0 + smoothstep(uReach * 0.25, uReach, far) * 1.6;
    float shrink = 1.0 - smoothstep(uReach * 0.8, uReach, far);

    vec2 facing = vec2(cos(yaw), sin(yaw));
    vec2 across = vec2(-facing.y, facing.x);
    float t = aBlade.y;

    float wind = length(uWind.xz);
    vec2 windDir = wind > 0.001 ? uWind.xz / wind : vec2(1.0, 0.0);
    float gust = 0.55 + 0.45 * sin(uTime * 1.3 + dot(xz, windDir) * 0.23 + phase)
               + 0.25 * sin(uTime * 3.7 + dot(xz, vec2(0.7, -0.4)) + phase * 2.0);
    vec2 bend = facing * tilt + windDir * min(wind * 0.08, 0.9) * gust;

    vec2 away = xz - uPush.xy;
    float near = 1.0 - smoothstep(uPush.z * 0.3, uPush.z, length(away));
    bend += (length(away) > 0.001 ? normalize(away) : vec2(0.0)) * near * uPush.w;

    vec3 offset = vec3(0.0);
    offset.xz = across * aBlade.x * width * thin * (1.0 - t * 0.85) + bend * t * t * height;
    offset.y = t * height * shrink * (1.0 - 0.35 * min(dot(bend, bend), 1.0));

    vec3 world = root + offset;
    vec2 side = dot(facing, uEye.xz - xz) < 0.0 ? -facing : facing;
    vec3 blade = normalize(vec3(side.x, 0.35, side.y));

    vWorldPos = world;
    vNormal = normalize(mix(blade, ground, 0.72));
    vUV = vec2(aBlade.x + 0.5, t);
    vTangent = vec4(across.x, 0.0, across.y, 1.0);
    vTint = mix(vec3(1.0), vec3(1.35, 1.15, 0.5), dry * t) * shade * mix(0.3, 1.05, t);
    gl_Position = uViewProj * vec4(world, 1.0);
}
