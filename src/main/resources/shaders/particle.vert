#version 330 core
layout(location = 0) in vec4 aPlace;
layout(location = 1) in vec4 aMotion;
layout(location = 2) in vec4 aLook;
layout(location = 3) in vec4 aExtra;

uniform mat4 uView;
uniform mat4 uProj;
uniform vec2 uScreenSize;
uniform vec3 uEye;

uniform vec3  uSunDir;
uniform vec3  uSunColor;
uniform sampler2DArrayShadow uShadowMap;
uniform int   uCascadeCount;
uniform mat4  uCascadeMatrix[4];
uniform vec3  uCascadeCentre[4];
uniform float uCascadeEnd[4];

uniform samplerBuffer  uLights;
uniform usamplerBuffer uClusters;
uniform sampler2DShadow uLocalShadow;
uniform int   uShadowBase;
uniform vec4  uClusterParams;

uniform vec3  uSkyAmbient;
uniform int   uUseVolume;
uniform sampler3D uVolume;
uniform vec3  uVolumeMin;
uniform vec3  uVolumeStep;
uniform vec3  uVolumeCount;

out vec2  vCorner;
out vec4  vColor;
out vec3  vSun;
out vec3  vAmbient;
out vec3  vSunView;
out float vDistance;
out float vSize;
flat out int vKind;
out vec2  vNoise;
out float vDensity;

const int SPARK = 1;
const int FIRE = 2;
const int SMOKE = 3;
const int DUST = 4;
const int LEAF = 5;
const int MOST_LIGHTS = 16;
const float PI = 3.14159265359;

float sunShadow(vec3 p) {
    for (int level = 0; level < 4; level++) {
        if (level >= uCascadeCount) {
            break;
        }
        if (length(p - uCascadeCentre[level]) < uCascadeEnd[level]) {
            vec3 uvz = (uCascadeMatrix[level] * vec4(p, 1.0)).xyz * 0.5 + 0.5;
            return texture(uShadowMap, vec4(uvz.xy, float(level), uvz.z - 0.003));
        }
    }
    return 1.0;
}

float localShadow(int entry, vec3 p) {
    int base = uShadowBase + entry * 5;
    mat4 m = mat4(texelFetch(uLights, base), texelFetch(uLights, base + 1),
                  texelFetch(uLights, base + 2), texelFetch(uLights, base + 3));
    vec4 rect = texelFetch(uLights, base + 4);
    vec4 clip = m * vec4(p, 1.0);

    if (clip.w <= 0.0) {
        return 1.0;
    }

    vec3 ndc = clip.xyz / clip.w;

    if (any(greaterThan(abs(ndc.xy), vec2(1.0))) || ndc.z >= 1.0) {
        return 1.0;
    }

    vec2 uv = rect.xy + (ndc.xy * 0.5 + 0.5) * vec2(rect.z, rect.z * 2.0);
    return texture(uLocalShadow, vec3(uv, ndc.z * 0.5 + 0.5 - 0.0005));
}

int pointFace(vec3 v) {
    vec3 a = abs(v);

    if (a.x >= a.y && a.x >= a.z) {
        return v.x > 0.0 ? 0 : 1;
    }
    if (a.y >= a.z) {
        return v.y > 0.0 ? 2 : 3;
    }
    return v.z > 0.0 ? 4 : 5;
}

vec3 localLight(vec3 p, vec2 pixel, float viewDepth) {
    int x = clamp(int(pixel.x * uClusterParams.x), 0, 15);
    int y = clamp(int(pixel.y * uClusterParams.y), 0, 8);
    int z = clamp(int(log(max(viewDepth, 0.0001)) * uClusterParams.z - uClusterParams.w), 0, 23);
    int cluster = (z * 9 + y) * 16 + x;
    uint first = texelFetch(uClusters, cluster * 4).r;
    uint count = min(texelFetch(uClusters, cluster * 4 + 1).r, uint(MOST_LIGHTS));
    vec3 sum = vec3(0.0);

    for (uint i = 0u; i < count; i++) {
        int index = int(texelFetch(uClusters, int(first + i)).r) * 4;
        vec4 a = texelFetch(uLights, index);
        vec4 b = texelFetch(uLights, index + 1);
        vec4 c = texelFetch(uLights, index + 2);
        vec4 d = texelFetch(uLights, index + 3);
        vec3 toLight = a.xyz - p;
        float dist = max(length(toLight), 0.0001);

        if (dist >= a.w) {
            continue;
        }

        vec3 L = toLight / dist;
        float fade = clamp(1.0 - pow(dist / a.w, 4.0), 0.0, 1.0);
        float attenuation = fade * fade / (dist * dist + 1.0);

        if (b.w > 0.5) {
            attenuation *= smoothstep(c.w, d.x, dot(-L, c.xyz));
        }
        if (attenuation <= 0.00001) {
            continue;
        }

        float shadow = 1.0;

        if (d.y >= 0.0) {
            shadow = localShadow(int(d.y) + (b.w > 0.5 ? 0 : pointFace(-toLight)), p);
        }
        sum += b.rgb * attenuation * shadow;
    }
    return sum;
}

vec3 ambientAt(vec3 p) {
    if (uUseVolume == 0) {
        return uSkyAmbient;
    }

    vec3 grid = clamp((p - uVolumeMin) / uVolumeStep, vec3(0.0), uVolumeCount - 1.0);
    vec3 size = vec3(textureSize(uVolume, 0));
    vec3 inside = texture(uVolume, (grid + 0.5) / size).rgb;
    vec3 high = uVolumeMin + uVolumeStep * (uVolumeCount - 1.0);
    vec3 outside = max(max(uVolumeMin - p, p - high), vec3(0.0));
    return mix(inside, uSkyAmbient, smoothstep(0.0, 10.0, length(outside)));
}

vec3 heat(float t) {
    vec3 white = vec3(1.0, 0.78, 0.4);
    vec3 orange = vec3(1.0, 0.45, 0.08);
    vec3 red = vec3(0.6, 0.08, 0.02);
    return t < 0.35 ? mix(white, orange, t / 0.35) : mix(orange, red, (t - 0.35) / 0.65);
}

void main() {
    int kind = int(aExtra.x + 0.5);
    float age = aPlace.w;
    float life = aMotion.w;
    vKind = kind;

    if (age >= life || life <= 0.0) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        return;
    }

    float t = age / life;
    vec2 corner = vec2(gl_VertexID & 1, gl_VertexID >> 1) * 2.0 - 1.0;
    vec3 centre = aPlace.xyz;
    float size = aLook.w;
    vec4 color = vec4(aLook.rgb, 0.0);
    vec3 right = vec3(uView[0][0], uView[1][0], uView[2][0]);
    vec3 up = vec3(uView[0][1], uView[1][1], uView[2][1]);
    float angle = aExtra.z * age + aExtra.y;
    vec2 turned = vec2(cos(angle) * corner.x - sin(angle) * corner.y, sin(angle) * corner.x + cos(angle) * corner.y);
    vec3 offset = (right * turned.x + up * turned.y) * size;
    vSun = vec3(0.0);
    vAmbient = vec3(0.0);
    vDensity = 0.0;

    if (kind == SPARK) {
        vec3 look = normalize(centre - uEye);
        vec3 sideways = aMotion.xyz - dot(aMotion.xyz, look) * look;
        float speed = length(sideways);
        vec3 axis = speed > 0.001 ? sideways / speed : right;
        vec3 across = normalize(cross(axis, look));
        offset = axis * corner.x * (size + speed * 0.025) + across * corner.y * size * 0.5;
        float glow = 1.0 - t;
        color.rgb = aLook.rgb * heat(t * 0.8) * 10.0 * glow * glow;
    } else if (kind == FIRE) {
        size *= 0.8 + 0.6 * sin(min(t, 1.0) * PI * 0.8) - 0.5 * t;
        offset = right * corner.x * size + up * corner.y * size * 1.6;
        float fade = smoothstep(0.0, 0.1, t) * (1.0 - t) * (1.0 - t);
        color.rgb = aLook.rgb * heat(t) * 3.5 * fade;
    } else if (kind == SMOKE) {
        size *= 1.0 + 1.6 * sqrt(t);
        offset = (right * turned.x + up * turned.y) * size;
        vDensity = smoothstep(0.0, 0.15, t) * pow(1.0 - t, 1.5);
        vec4 view = uView * vec4(centre, 1.0);
        vec4 clip = uProj * view;
        vec2 pixel = (clip.xy / max(clip.w, 0.0001) * 0.5 + 0.5) * uScreenSize;
        vSun = uSunColor * sunShadow(centre);
        vAmbient = ambientAt(centre) + localLight(centre, pixel, -view.z) * 0.25;
        vSunView = normalize((uView * vec4(uSunDir, 0.0)).xyz);
        color.rgb = aLook.rgb;
        color.a = 1.0;
    } else if (kind == DUST) {
        vDensity = smoothstep(0.0, 0.1, t) * (1.0 - t) * 0.7;
        vec4 view = uView * vec4(centre, 1.0);
        vec4 clip = uProj * view;
        vec2 pixel = (clip.xy / max(clip.w, 0.0001) * 0.5 + 0.5) * uScreenSize;
        vSun = uSunColor * sunShadow(centre);
        vAmbient = ambientAt(centre) + localLight(centre, pixel, -view.z) * 0.25;
        vSunView = normalize((uView * vec4(uSunDir, 0.0)).xyz);
        color.rgb = aLook.rgb;
        color.a = 1.0;
    } else if (kind == LEAF) {
        float flip = 0.35 + 0.65 * abs(sin(age * 3.1 + aExtra.y * 5.0));
        offset = (right * turned.x + up * turned.y * 0.55) * size;
        offset = right * dot(offset, right) * flip + up * dot(offset, up);
        vec4 view = uView * vec4(centre, 1.0);
        vec4 clip = uProj * view;
        vec2 pixel = (clip.xy / max(clip.w, 0.0001) * 0.5 + 0.5) * uScreenSize;
        vec3 light = uSunColor * sunShadow(centre) * 0.6 / PI + ambientAt(centre) + localLight(centre, pixel, -view.z) * 0.3;
        color.rgb = aLook.rgb * light;
        color.a = smoothstep(0.0, 0.04, t) * (1.0 - smoothstep(0.85, 1.0, t));
    } else {
        color.rgb = aLook.rgb * (1.0 - t);
    }

    vec4 view = uView * vec4(centre + offset, 1.0);
    vCorner = corner;
    vColor = color;
    vDistance = -view.z;
    vSize = size;
    vNoise = turned * 0.35 + vec2(aExtra.y * 0.37, aExtra.y * 0.61 + age * 0.05);
    gl_Position = uProj * view;
}
