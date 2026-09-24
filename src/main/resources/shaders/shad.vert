#version 330 core
layout(location = 0) in vec3 aPos;
layout(location = 2) in vec2 aUV;
layout(location = 4) in vec4 aJoints;
layout(location = 5) in vec4 aWeights;
layout(location = 6) in mat4 aModel;

uniform mat4 uLightSpaceMatrix;
uniform int  uSkinned;
uniform float uSway;
uniform vec3  uWind;
uniform float uTime;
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

mat4 bone(float index) {
    int base = int(index) * 4;
    return mat4(texelFetch(uBones, base), texelFetch(uBones, base + 1),
                texelFetch(uBones, base + 2), texelFetch(uBones, base + 3));
}

mat4 skinMatrix() {
    return bone(aJoints.x) * aWeights.x + bone(aJoints.y) * aWeights.y
         + bone(aJoints.z) * aWeights.z + bone(aJoints.w) * aWeights.w;
}

out vec2 vUV;

void main() {
    vec4 local = vec4(uMorphCount > 0 ? morphed(aPos, 0) : aPos, 1.0);

    if (uSkinned == 1) {
        local = skinMatrix() * local;
    }

    vec4 world = aModel * local;

    if (uSway > 0.0) {
        float lift = max(world.y - aModel[3].y, 0.0);
        float strength = length(uWind.xz);
        vec2 dir = strength > 0.001 ? uWind.xz / strength : vec2(1.0, 0.0);
        float phase = dot(aModel[3].xz, vec2(0.37, 0.61));
        float sway = (0.6 + 0.4 * sin(uTime * 1.1 + phase)) * min(strength * 0.05, 1.0);
        float flutter = sin(uTime * 5.3 + dot(world.xyz, vec3(1.7, 2.3, 1.1))) * 0.15;
        world.xz += dir * uSway * lift * lift * sway + vec2(flutter) * uSway * lift * 0.2;
    }

    vUV = aUV;
    gl_Position = uLightSpaceMatrix * world;
}
