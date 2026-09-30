#version 330 core
layout(location = 0) in vec4 aSplash;

uniform mat4  uViewProj;
uniform vec3  uEye;
uniform vec3  uRight;
uniform float uTime;
uniform float uLife;

out vec2  vUv;
out float vAge;
out float vDepth;
out float vFade;

void main() {
    float age = clamp((uTime - aSplash.w) / uLife, 0.0, 1.0);
    float size = 0.07 + 0.1 * fract(aSplash.x * 3.17 + aSplash.z * 1.31);
    vec2 corner = vec2((gl_VertexID & 1) == 1 ? 1.0 : -1.0, (gl_VertexID & 2) == 2 ? 1.0 : 0.0);
    vec3 world = aSplash.xyz + uRight * corner.x * size + vec3(0.0, corner.y * size * 1.2 - 0.01, 0.0);
    vec4 clip = uViewProj * vec4(world, 1.0);
    gl_Position = clip;
    vUv = corner;
    vAge = age;
    vDepth = clip.w;
    float dist = length(aSplash.xyz - uEye);
    vFade = smoothstep(15.0, 9.0, dist) * smoothstep(0.3, 1.0, dist);
}
