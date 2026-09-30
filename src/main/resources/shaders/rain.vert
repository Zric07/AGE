#version 330 core
layout(location = 0) in vec4 aSeed;

uniform mat4  uViewProj;
uniform vec3  uEye;
uniform vec3  uFall;
uniform vec3  uBox;
uniform float uTime;
uniform float uStreak;
uniform vec2  uScreenSize;
uniform float uFocal;

out float vAlpha;
out float vSide;
out float vAlong;
out float vDepth;
out vec3  vView;

void main() {
    float speed = 0.8 + 0.4 * aSeed.w;
    vec3 velocity = uFall * speed;
    vec3 origin = uEye - uBox * 0.5;
    vec3 head = mod(aSeed.xyz * uBox + velocity * uTime - origin, uBox) + origin;
    vec3 tail = head - velocity * uStreak;

    vec4 a = uViewProj * vec4(head, 1.0);
    vec4 b = uViewProj * vec4(tail, 1.0);

    if (a.w < 0.25 || b.w < 0.25) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        vAlpha = 0.0;
        vSide = 0.0;
        vAlong = 0.0;
        vDepth = 0.0;
        vView = vec3(0.0, 0.0, 1.0);
        return;
    }

    vec2 halfSize = uScreenSize * 0.5;
    vec2 sa = a.xy / a.w * halfSize;
    vec2 sb = b.xy / b.w * halfSize;
    vec2 axis = sb - sa;
    float len = length(axis);
    vec2 dir = len > 0.001 ? axis / len : vec2(0.0, -1.0);
    vec2 across = vec2(-dir.y, dir.x);
    float width = 0.004 * uFocal / a.w;
    float drawn = max(width, 1.1);

    bool tailEnd = (gl_VertexID & 1) == 1;
    float side = (gl_VertexID & 2) == 2 ? 1.0 : -1.0;
    vec4 clip = tailEnd ? b : a;
    vec2 screen = (tailEnd ? sb : sa) + across * side * drawn + (tailEnd ? dir : -dir) * drawn;
    clip.xy = screen / halfSize * clip.w;
    gl_Position = clip;

    float dist = length(head - uEye);
    float reach = uBox.x * 0.5;
    float fade = smoothstep(reach, reach * 0.55, dist) * smoothstep(0.4, 1.4, dist);
    fade *= smoothstep(uBox.y * 0.5, uBox.y * 0.3, abs(head.y - uEye.y));

    vAlpha = fade * clamp(width / drawn, 0.3, 1.0) * clamp(6.0 / max(len, 6.0) + 0.35, 0.0, 1.0);
    vSide = side;
    vAlong = tailEnd ? 1.0 : 0.0;
    vDepth = clip.w;
    vView = normalize(head - uEye);
}
