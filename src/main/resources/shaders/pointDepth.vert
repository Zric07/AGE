#version 330 core
layout(location = 0) in vec3 aPos;
layout(location = 2) in vec2 aUV;
layout(location = 4) in vec4 aJoints;
layout(location = 5) in vec4 aWeights;

uniform mat4 uModel;
uniform mat4 uLightSpaceMatrix;
uniform int  uSkinned;
uniform samplerBuffer uBones;

mat4 bone(float index) {
    int base = int(index) * 4;
    return mat4(texelFetch(uBones, base), texelFetch(uBones, base + 1),
                texelFetch(uBones, base + 2), texelFetch(uBones, base + 3));
}

mat4 skinMatrix() {
    return bone(aJoints.x) * aWeights.x + bone(aJoints.y) * aWeights.y
         + bone(aJoints.z) * aWeights.z + bone(aJoints.w) * aWeights.w;
}

out vec3 vWorldPos;
out vec2 vUV;

void main() {
    vec4 local = vec4(aPos, 1.0);

    if (uSkinned == 1) {
        local = skinMatrix() * local;
    }

    vec4 world = uModel * local;

    vWorldPos = world.xyz;
    vUV = aUV;
    gl_Position = uLightSpaceMatrix * world;
}
