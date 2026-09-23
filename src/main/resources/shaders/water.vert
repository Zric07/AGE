#version 330 core
layout(location = 0) in vec2 aGrid;
layout(location = 1) in vec4 aNode;

uniform mat4  uViewProj;
uniform vec3  uEye;
uniform float uHeight;
uniform vec2  uMorph[12];
uniform vec4  uWaves[6];
uniform vec4  uWaveShape[6];
uniform float uTime;

out vec3 vWorldPos;
out vec3 vNormal;
out float vCrest;

void main() {
    int level = int(aNode.w + 0.5);
    vec2 xz = aNode.xy + aGrid * aNode.z;
    float far = distance(uEye, vec3(xz.x, uHeight, xz.y));
    float morph = clamp((far - uMorph[level].x) / (uMorph[level].y - uMorph[level].x), 0.0, 1.0);
    xz -= fract(aGrid * 16.0) * (2.0 / 32.0) * morph * aNode.z;
    far = distance(uEye, vec3(xz.x, uHeight, xz.y));

    vec3 offset = vec3(0.0);
    vec3 tangent = vec3(1.0, 0.0, 0.0);
    vec3 bitangent = vec3(0.0, 0.0, 1.0);
    float crest = 0.0;

    for (int i = 0; i < 6; i++) {
        vec2 dir = uWaves[i].xy;
        float amplitude = uWaves[i].z;
        float length = uWaves[i].w;
        float steep = uWaveShape[i].x;
        float speed = uWaveShape[i].y;
        float fade = 1.0 - smoothstep(length * 25.0, length * 60.0, far);
        float a = amplitude * fade;
        float k = 6.2831853 / length;
        float phase = k * dot(dir, xz) - speed * k * uTime;
        float c = cos(phase);
        float s = sin(phase);

        offset += vec3(steep * a * dir.x * c, a * s, steep * a * dir.y * c);
        tangent += vec3(-steep * dir.x * dir.x * k * a * s, dir.x * k * a * c, -steep * dir.x * dir.y * k * a * s);
        bitangent += vec3(-steep * dir.x * dir.y * k * a * s, dir.y * k * a * c, -steep * dir.y * dir.y * k * a * s);
        crest += steep * k * a * s;
    }

    vWorldPos = vec3(xz.x, uHeight, xz.y) + offset;
    vNormal = normalize(cross(bitangent, tangent));
    vCrest = crest;
    gl_Position = uViewProj * vec4(vWorldPos, 1.0);
}
