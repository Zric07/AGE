#version 330 core
layout(location = 0) in vec3 aPos;
layout(location = 4) in vec4 aSkin;

uniform mat4 uModel;
uniform mat4 uLightSpaceMatrix;
uniform int  uSkinned;
uniform mat4 uBones[32];

out vec3 vWorldPos;

void main() {
    vec4 local = vec4(aPos, 1.0);

    if (uSkinned == 1) {
        local = (uBones[int(aSkin.x)] * aSkin.z + uBones[int(aSkin.y)] * aSkin.w) * local;
    }

    vec4 world = uModel * local;

    vWorldPos = world.xyz;
    gl_Position = uLightSpaceMatrix * world;
}
