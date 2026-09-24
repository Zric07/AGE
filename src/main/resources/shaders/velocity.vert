#version 330 core
layout(location = 0) in vec3 aPos;
layout(location = 4) in vec4 aJoints;
layout(location = 5) in vec4 aWeights;
layout(location = 6) in mat4 aModel;
layout(location = 10) in vec4 aBefore0;
layout(location = 11) in vec4 aBefore1;
layout(location = 12) in vec4 aBefore2;

uniform mat4 uView;
uniform mat4 uProj;
uniform mat4 uCurrent;
uniform mat4 uPrevious;
uniform int  uSkinned;
uniform samplerBuffer uBones;
uniform int   uMorphCount;
uniform int   uMorphTarget[8];
uniform float uMorphWeight[8];
uniform int   uMorphVertices;
uniform samplerBuffer uMorphs;

vec3 morphed(vec3 base, int part) {
    for (int i = 0; i < 8; i++) {
        if (i >= uMorphCount) {
            break;
        }
        base += texelFetch(uMorphs, (uMorphTarget[i] * uMorphVertices + gl_VertexID) * 2 + part).xyz * uMorphWeight[i];
    }
    return base;
}
uniform samplerBuffer uBonesBefore;

out vec4 vNow;
out vec4 vBefore;

invariant gl_Position;

mat4 bone(float index) {
    int base = int(index) * 4;
    return mat4(texelFetch(uBones, base), texelFetch(uBones, base + 1),
                texelFetch(uBones, base + 2), texelFetch(uBones, base + 3));
}

mat4 boneBefore(float index) {
    int base = int(index) * 4;
    return mat4(texelFetch(uBonesBefore, base), texelFetch(uBonesBefore, base + 1),
                texelFetch(uBonesBefore, base + 2), texelFetch(uBonesBefore, base + 3));
}

void main() {
    vec3 localPos = uMorphCount > 0 ? morphed(aPos, 0) : aPos;
    vec3 localBefore = localPos;

    if (uSkinned == 1) {
        mat4 skin = bone(aJoints.x) * aWeights.x + bone(aJoints.y) * aWeights.y
                  + bone(aJoints.z) * aWeights.z + bone(aJoints.w) * aWeights.w;
        mat4 skinBefore = boneBefore(aJoints.x) * aWeights.x + boneBefore(aJoints.y) * aWeights.y
                        + boneBefore(aJoints.z) * aWeights.z + boneBefore(aJoints.w) * aWeights.w;
        localBefore = (skinBefore * vec4(localPos, 1.0)).xyz;
        localPos = (skin * vec4(localPos, 1.0)).xyz;
    }

    vec4 world = aModel * vec4(localPos, 1.0);
    mat4 before = transpose(mat4(aBefore0, aBefore1, aBefore2, vec4(0.0, 0.0, 0.0, 1.0)));

    gl_Position = uProj * uView * world;
    vNow = uCurrent * world;
    vBefore = uPrevious * (before * vec4(localBefore, 1.0));
}
