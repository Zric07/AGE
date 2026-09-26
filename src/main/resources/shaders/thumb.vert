#version 330 core
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUV;
layout(location = 6) in mat4 aModel;

uniform mat4 uViewProj;

out vec3 vNormal;
out vec2 vUV;

void main() {
    vec4 world = aModel * vec4(aPos, 1.0);
    vNormal = mat3(aModel) * aNormal;
    vUV = aUV;
    gl_Position = uViewProj * world;
}
