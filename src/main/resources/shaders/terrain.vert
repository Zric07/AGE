#version 330 core
layout(location = 0) in vec2 aGrid;
layout(location = 1) in vec4 aNode;

uniform sampler2D uGround;
uniform vec4  uArea;
uniform vec2  uHeightRange;
uniform vec2  uMorph[10];
uniform vec3  uEye;
uniform mat4  uViewProj;

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vUV;
out vec4 vTangent;
out vec3 vTint;

invariant gl_Position;

vec2 groundUV(vec2 xz) {
    return ((xz - uArea.xy) / uArea.z * (uArea.w - 1.0) + 0.5) / uArea.w;
}

float heightAt(vec2 xz) {
    return textureLod(uGround, groundUV(xz), 0.0).r * uHeightRange.y + uHeightRange.x;
}

void main() {
    int level = int(aNode.w + 0.5);
    vec2 xz = aNode.xy + aGrid * aNode.z;
    float h = heightAt(xz);

    float far = distance(uEye, vec3(xz.x, h, xz.y));
    float morph = clamp((far - uMorph[level].x) / (uMorph[level].y - uMorph[level].x), 0.0, 1.0);
    vec2 odd = fract(aGrid * 16.0) * (2.0 / 32.0);

    xz -= odd * morph * aNode.z;
    h = heightAt(xz);

    float step = uArea.z / (uArea.w - 1.0);
    float dx = heightAt(xz + vec2(step, 0.0)) - heightAt(xz - vec2(step, 0.0));
    float dz = heightAt(xz + vec2(0.0, step)) - heightAt(xz - vec2(0.0, step));
    vec3 normal = normalize(vec3(-dx, 2.0 * step, -dz));

    vWorldPos = vec3(xz.x, h, xz.y);
    vNormal = normal;
    vUV = xz;
    vTangent = vec4(normalize(vec3(normal.y, -normal.x, 0.0)), 1.0);
    vTint = vec3(1.0);
    gl_Position = uViewProj * vec4(vWorldPos, 1.0);
}
