#version 330 core
in vec2 vUV;

uniform sampler2D uDepth;
uniform mat4  uInvViewProj;
uniform mat4  uView;
uniform vec3  uEye;
uniform vec2  uFullSize;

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

uniform float uDensity;
uniform float uStrength;
uniform float uFrame;
uniform float uReach;

out vec4 FragColor;

const int STEPS = 24;
const int MOST_LIGHTS = 32;
const float PI = 3.14159265359;

float phase(float cosTheta, float g) {
    float g2 = g * g;
    return (1.0 - g2) / (4.0 * PI * pow(max(1.0 + g2 - 2.0 * g * cosTheta, 0.0001), 1.5));
}

float sunShadow(vec3 p) {
    for (int level = 0; level < 4; level++) {
        if (level >= uCascadeCount) {
            break;
        }
        if (length(p - uCascadeCentre[level]) < uCascadeEnd[level]) {
            vec3 uvz = (uCascadeMatrix[level] * vec4(p, 1.0)).xyz * 0.5 + 0.5;
            return texture(uShadowMap, vec4(uvz.xy, float(level), uvz.z - 0.002));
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

vec3 localLight(vec3 p, vec3 dir, vec2 pixel, float viewDepth) {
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

        if (d.z < 0.5) {
            continue;
        }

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

        sum += b.rgb * attenuation * shadow * phase(dot(dir, L), 0.35);
    }
    return sum;
}

float noise(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

void main() {
    float depth = texture(uDepth, vUV).r;
    vec4 far = uInvViewProj * vec4(vUV * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 target = far.xyz / far.w;
    vec3 ray = target - uEye;
    float length0 = length(ray);
    vec3 dir = ray / max(length0, 0.0001);
    float reach = depth >= 0.9999 ? uReach : min(length0, uReach);

    float step = reach / float(STEPS);
    float t = step * noise(gl_FragCoord.xy + uFrame * 5.588238);
    vec3 forward = -vec3(uView[0][2], uView[1][2], uView[2][2]);
    float along = dot(dir, forward);
    vec2 pixel = vUV * uFullSize;
    float sunPhase = phase(dot(dir, uSunDir), 0.55);
    vec3 light = vec3(0.0);

    for (int i = 0; i < STEPS; i++) {
        vec3 p = uEye + dir * t;
        float transmittance = exp(-uDensity * t);
        vec3 inscatter = uSunColor * sunShadow(p) * sunPhase + localLight(p, dir, pixel, t * along);

        light += inscatter * transmittance * uDensity * step;
        t += step;
    }

    FragColor = vec4(light * uStrength, 1.0);
}
