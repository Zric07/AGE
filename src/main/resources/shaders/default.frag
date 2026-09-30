#version 330 core
in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUV;
in vec4 vTangent;
in vec3 vTint;

uniform sampler2DArrayShadow uShadowMap;
uniform sampler2DArray uShadowDepth;
uniform int   uCascadeCount;
uniform mat4  uCascadeMatrix[4];
uniform vec3  uCascadeCentre[4];
uniform float uCascadeEnd[4];
uniform float uCascadeTexel[4];
uniform float uCascadeDepth[4];

uniform vec3  uAlbedo;
uniform float uMetallic;
uniform float uRoughness;
uniform float uSpecular;
uniform vec3  uEmissive;
uniform float uAlpha;
uniform float uClearcoat;
uniform float uClearcoatRoughness;

#ifdef TERRAIN
uniform sampler2D uGround;
uniform sampler2D uSplat;
uniform sampler2DArray uLayerColor;
uniform sampler2DArray uLayerNormal;
uniform sampler2DArray uLayerSurface;
uniform vec4  uArea;
uniform vec2  uHeightRange;
uniform vec4  uLayerScale;
uniform vec4  uLayerRoughness;
uniform vec3  uLayerTint[4];
uniform int   uLayers;
#else
uniform sampler2D uColorMap;
uniform sampler2D uNormalMap;
uniform sampler2D uSurfaceMap;
uniform sampler2D uEmissiveMap;
#endif
uniform int   uHasNormal;
uniform vec2  uTiling;
uniform float uTriplanar;
uniform float uNormalStrength;
uniform float uCutout;

uniform vec3  uLightDir;
uniform vec3  uLightColor;
uniform float uSunAngularRadius;
uniform vec3  uViewPos;

uniform samplerBuffer  uLights;
uniform usamplerBuffer uClusters;
uniform sampler2DShadow uLocalShadow;
uniform int   uShadowBase;
uniform vec4  uClusterParams;

uniform sampler2DArray uDecalMaps;
uniform sampler2DArray uDecalNormals;
uniform int   uDecals;
uniform int   uDecalBase;

uniform sampler3D uVolume;
uniform vec3  uVolumeMin;
uniform vec3  uVolumeStep;
uniform vec3  uVolumeCount;
uniform int   uCapture;
uniform int   uLightCount;
uniform float uFeedback;
uniform float uWetness;
uniform float uRain;
uniform samplerCube uPrefilter;
uniform sampler2D   uBrdfLut;
uniform float uPrefilterMaxLod;
uniform float uReflection;
uniform int   uProbeBox;
uniform vec3  uProbeMin;
uniform vec3  uProbeMax;
uniform vec3  uProbePos;

uniform mat4  uView;
uniform mat4  uProj;
#ifndef TERRAIN
uniform sampler2D uSceneColor;
#endif
uniform int   uRefract;
uniform float uIor;
uniform float uThickness;
uniform vec3  uAbsorption;

uniform sampler2D uSSAO;
uniform vec2  uScreenSize;
uniform int   uUseSSAO;
uniform sampler2D uGI;
uniform int   uUseGI;
#ifdef FEEDBACK
layout(std430, binding = 6) buffer Wanted { uint wanted[]; };
uniform int   uWantedSlot;
uniform int   uWantedPhase;
#endif

uniform float uFog;
uniform vec3  uFogColor;
uniform vec3  uFogSun;
uniform int   uSkyAmbient;
uniform vec3  uSkyLight[4];
uniform float uClouds;
uniform vec2  uCloudOffset;
uniform float uTranslucency;
uniform float uCaustics;
uniform float uWaterLevel;
uniform vec4  uWaterArea;
uniform float uTime;
uniform float uRainFall;
uniform float uFlash;
uniform float uOvercast;
uniform int   uModel;
uniform vec3  uModelColor;
uniform float uModelAmount;

layout(location = 0) out vec4 FragColor;
layout(location = 1) out vec4 Mirror;
layout(location = 2) out vec4 Gloss;
layout(location = 3) out vec2 Facing;

const float PI = 3.14159265359;
const float LIGHT_SIZE = 0.015;
const int SHADOW_TAPS = 16;
const int SEARCH_TAPS = 8;

float distributionGGX(float ndoth, float roughness) {
    float a = roughness * roughness;
    float a2 = a * a;
    float d = ndoth * ndoth * (a2 - 1.0) + 1.0;

    return a2 / (PI * d * d);
}

float visibilitySmith(float ndotv, float ndotl, float roughness) {
    float k = (roughness + 1.0) * (roughness + 1.0) / 8.0;

    return (ndotv / (ndotv * (1.0 - k) + k)) * (ndotl / (ndotl * (1.0 - k) + k));
}

vec3 fresnelSchlick(float cosTheta, vec3 F0) {
    return F0 + (1.0 - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
}

vec3 fresnelRoughness(float cosTheta, vec3 F0, float roughness) {
    return F0 + (max(vec3(1.0 - roughness), F0) - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
}

vec3 shade(vec3 N, vec3 V, vec3 L, vec3 diffuse, vec3 F0, float roughness, vec3 energy) {
    vec3 H = normalize(L + V);

    float ndotv = max(dot(N, V), 0.0001);
    float ndotl = max(dot(N, L), 0.0);

    vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);
    vec3 specular = distributionGGX(max(dot(N, H), 0.0), roughness)
                  * visibilitySmith(ndotv, ndotl, roughness) * F
                  / (4.0 * ndotv * ndotl + 0.0001);

    return ((vec3(1.0) - F) * diffuse / PI + specular * energy) * ndotl;
}

vec3 hairStrand = vec3(0.0, 1.0, 0.0);

/* Haut: Licht dringt etwas ein und kommt weich wieder heraus, Rot am weitesten. */
vec3 shadeSkin(vec3 N, vec3 V, vec3 L, vec3 diffuse, vec3 F0, float roughness, vec3 energy) {
    vec3 H = normalize(L + V);
    float ndotv = max(dot(N, V), 0.0001);
    float raw = dot(N, L);
    float ndotl = max(raw, 0.0);
    vec3 wrap = uModelColor * uModelAmount;
    vec3 soft = clamp((raw + wrap) / (1.0 + wrap), 0.0, 1.0) / (1.0 + wrap);
    vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);
    vec3 specular = distributionGGX(max(dot(N, H), 0.0), roughness) * visibilitySmith(ndotv, ndotl, roughness) * F
                  / (4.0 * ndotv * ndotl + 0.0001);
    return (vec3(1.0) - F) * diffuse / PI * soft * (1.0 + wrap * 0.5) + specular * energy * ndotl;
}

float strandLight(vec3 T, vec3 H, float exponent) {
    float along = dot(T, H);
    float across = sqrt(max(1.0 - along * along, 0.0));
    return pow(across, exponent) * smoothstep(-1.0, 0.0, along);
}

/* Haare: zwei Glanzlinien quer zur Straehne, die zweite in der Haarfarbe. */
vec3 shadeHair(vec3 N, vec3 V, vec3 L, vec3 diffuse, float roughness) {
    vec3 H = normalize(L + V);
    float ndotl = dot(N, L);
    float wrapped = clamp(ndotl * 0.75 + 0.25, 0.0, 1.0);
    float exponent = max(2.0 / max(roughness * roughness * roughness * roughness, 0.0005) - 2.0, 4.0);
    vec3 first = normalize(hairStrand + N * uModelAmount);
    vec3 second = normalize(hairStrand + N * (uModelAmount - 0.15));
    vec3 glossy = vec3(0.06) * strandLight(first, H, exponent)
                + uModelColor * diffuse * strandLight(second, H, exponent * 0.25) * 0.8;
    float visible = smoothstep(-0.2, 0.3, ndotl);
    return diffuse / PI * wrapped + glossy * visible;
}

/* Stoff: samtiger Glanz am Rand (Charlie-Verteilung). */
vec3 shadeCloth(vec3 N, vec3 V, vec3 L, vec3 diffuse, vec3 F0, float roughness, vec3 energy) {
    vec3 H = normalize(L + V);
    float ndotv = max(dot(N, V), 0.0001);
    float raw = dot(N, L);
    float ndotl = max(raw, 0.0);
    float ndoth = max(dot(N, H), 0.0);
    float alpha = max(roughness * roughness, 0.07);
    float inverse = 1.0 / alpha;
    float sine = max(1.0 - ndoth * ndoth, 0.0078125);
    float charlie = (2.0 + inverse) * pow(sine, inverse * 0.5) / (2.0 * PI);
    float neubelt = 1.0 / (4.0 * (ndotl + ndotv - ndotl * ndotv) + 0.0001);
    vec3 sheen = uModelColor * uModelAmount * charlie * neubelt;
    float soft = clamp((raw + 0.5) / 1.5, 0.0, 1.0) / 1.5;
    vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);
    vec3 specular = distributionGGX(ndoth, roughness) * visibilitySmith(ndotv, ndotl, roughness) * F
                  / (4.0 * ndotv * ndotl + 0.0001);
    return diffuse / PI * soft + (sheen + specular * energy) * ndotl;
}

vec3 shadeModel(vec3 N, vec3 V, vec3 L, vec3 diffuse, vec3 F0, float roughness, vec3 energy) {
    if (uModel == 1) {
        return shadeSkin(N, V, L, diffuse, F0, roughness, energy);
    }
    if (uModel == 2) {
        return shadeHair(N, V, L, diffuse, roughness);
    }
    if (uModel == 3) {
        return shadeCloth(N, V, L, diffuse, F0, roughness, energy);
    }
    return shade(N, V, L, diffuse, F0, roughness, energy);
}

uniform int uNoiseFrame;

float noise() {
    vec2 p = gl_FragCoord.xy + float(max(uNoiseFrame, 0)) * 5.588238;
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

vec2 vogel(int i, int count, float turn) {
    float r = sqrt((float(i) + 0.5) / float(count));
    float angle = float(i) * 2.4 + turn;

    return vec2(cos(angle), sin(angle)) * r;
}

float shadowTest(int level, vec3 uvz) {
    return texture(uShadowMap, vec4(uvz.xy, float(level), uvz.z));
}

float shadowDepth(int level, vec2 uv) {
    return texture(uShadowDepth, vec3(uv, float(level))).r;
}

struct Surface {
    vec4 color;
    vec3 normal;
    vec3 orm;
    vec3 glow;
};

vec3 normalTexel(vec4 texel) {
    vec2 xy = texel.xy * 2.0 - 1.0;
    return vec3(xy, sqrt(max(1.0 - dot(xy, xy), 0.0)));
}

vec3 unpackNormal(vec4 texel) {
    vec3 n = normalTexel(texel);
    n.xy *= uNormalStrength;
    return n;
}

#ifdef TERRAIN
vec2 groundUV(vec2 xz) {
    return ((xz - uArea.xy) / uArea.z * (uArea.w - 1.0) + 0.5) / uArea.w;
}

float groundHeight(vec2 xz) {
    return texture(uGround, groundUV(xz)).r * uHeightRange.y;
}

float hash2(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash2(i), hash2(i + vec2(1, 0)), f.x), mix(hash2(i + vec2(0, 1)), hash2(i + vec2(1, 1)), f.x), f.y);
}

vec3 layerNormal(int layer, vec3 uvX, vec3 uvY, vec3 uvZ, vec3 w, vec3 N) {
    vec3 nY = normalTexel(texture(uLayerNormal, uvY));
    nY = vec3(nY.xy + N.xz, abs(nY.z) * N.y);

    if (w.y > 0.97) {
        return normalize(nY.xzy);
    }

    vec3 nX = normalTexel(texture(uLayerNormal, uvX));
    vec3 nZ = normalTexel(texture(uLayerNormal, uvZ));
    nX = vec3(nX.xy + N.zy, abs(nX.z) * N.x);
    nZ = vec3(nZ.xy + N.xy, abs(nZ.z) * N.z);
    return normalize(nX.zyx * w.x + nY.xzy * w.y + nZ.xyz * w.z);
}

vec4 layerSample(sampler2DArray maps, vec3 uvX, vec3 uvY, vec3 uvZ, vec3 w) {
    vec4 top = texture(maps, uvY);

    if (w.y > 0.97) {
        return top;
    }
    return texture(maps, uvX) * w.x + top * w.y + texture(maps, uvZ) * w.z;
}

Surface sampleTerrain(inout vec3 N) {
    float step = uArea.z / (uArea.w - 1.0);
    vec2 xz = vWorldPos.xz;
    float dx = groundHeight(xz + vec2(step, 0.0)) - groundHeight(xz - vec2(step, 0.0));
    float dz = groundHeight(xz + vec2(0.0, step)) - groundHeight(xz - vec2(0.0, step));
    N = normalize(vec3(-dx, 2.0 * step, -dz));

    vec4 weights = texture(uSplat, groundUV(xz));
    float visible = texture(uGround, groundUV(xz)).g;
    vec3 tri = pow(abs(N), vec3(6.0));
    tri /= tri.x + tri.y + tri.z;

    float far = smoothstep(15.0, 60.0, length(uViewPos - vWorldPos));
    float macro = mix(0.82, 1.14, valueNoise(xz * 0.021) * 0.65 + valueNoise(xz * 0.093) * 0.35);

    vec4 color[4];
    vec4 surface[4];
    float lift[4];
    float best = 0.0;

    for (int i = 0; i < 4; i++) {
        lift[i] = -1.0;

        if (i >= uLayers || weights[i] < 0.01) {
            continue;
        }

        vec3 p = vWorldPos / uLayerScale[i];
        vec3 uvX = vec3(p.zy, float(i));
        vec3 uvY = vec3(p.xz, float(i));
        vec3 uvZ = vec3(p.xy, float(i));

        color[i] = layerSample(uLayerColor, uvX, uvY, uvZ, tri);

        if (far > 0.0) {
            vec3 wide = vec3(p.xz * 0.21, float(i));
            color[i] = mix(color[i], texture(uLayerColor, wide), far * 0.45);
        }

        surface[i] = layerSample(uLayerSurface, uvX, uvY, uvZ, tri);
        lift[i] = surface[i].a + weights[i];
        best = max(best, lift[i]);
    }

    Surface s;
    s.color = vec4(0.0);
    s.orm = vec3(0.0);
    s.glow = vec3(0.0);
    vec3 normal = vec3(0.0);
    float total = 0.0;

    for (int i = 0; i < 4; i++) {
        float share = max(lift[i] - (best - 0.25), 0.0);

        if (share <= 0.0) {
            continue;
        }

        vec3 p = vWorldPos / uLayerScale[i];
        normal += layerNormal(i, vec3(p.zy, float(i)), vec3(p.xz, float(i)), vec3(p.xy, float(i)), tri, N) * share;
        s.color += vec4(color[i].rgb * uLayerTint[i], 1.0) * share;
        s.orm += vec3(surface[i].r, surface[i].g * uLayerRoughness[i], surface[i].b) * share;
        total += share;
    }

    s.color /= max(total, 0.0001);
    s.color.rgb *= macro;
    s.orm /= max(total, 0.0001);
    s.orm.r *= mix(0.35, 1.0, visible);
    s.normal = total > 0.0 ? normalize(normal) : N;
    return s;
}
#else
Surface sampleUV(vec3 N) {
    vec2 uv = vUV * uTiling;
    Surface s;

    s.color = texture(uColorMap, uv);
    s.orm = texture(uSurfaceMap, uv).rgb;
    s.glow = texture(uEmissiveMap, uv).rgb;
    s.normal = N;

    if (uHasNormal == 1) {
        vec3 T = normalize(vTangent.xyz - N * dot(vTangent.xyz, N));
        vec3 B = cross(N, T) * (vTangent.w < 0.0 ? -1.0 : 1.0);
        vec3 n = unpackNormal(texture(uNormalMap, uv));

        s.normal = normalize(T * n.x + B * n.y + N * n.z);
    }
    return s;
}

Surface sampleWorld(vec3 N) {
    vec3 p = vWorldPos / uTriplanar;
    vec3 w = pow(abs(N), vec3(4.0));
    w /= w.x + w.y + w.z;

    vec3 side = vec3(N.x < 0.0 ? -1.0 : 1.0, N.y < 0.0 ? -1.0 : 1.0, N.z < 0.0 ? -1.0 : 1.0);
    vec2 uvX = vec2(p.z * side.x, p.y);
    vec2 uvY = vec2(p.x * side.y, p.z);
    vec2 uvZ = vec2(-p.x * side.z, p.y);

    Surface s;
    s.color = texture(uColorMap, uvX) * w.x + texture(uColorMap, uvY) * w.y + texture(uColorMap, uvZ) * w.z;
    s.orm = texture(uSurfaceMap, uvX).rgb * w.x + texture(uSurfaceMap, uvY).rgb * w.y
          + texture(uSurfaceMap, uvZ).rgb * w.z;
    s.glow = texture(uEmissiveMap, uvX).rgb * w.x + texture(uEmissiveMap, uvY).rgb * w.y
           + texture(uEmissiveMap, uvZ).rgb * w.z;
    s.normal = N;

    if (uHasNormal == 1) {
        vec3 nX = unpackNormal(texture(uNormalMap, uvX));
        vec3 nY = unpackNormal(texture(uNormalMap, uvY));
        vec3 nZ = unpackNormal(texture(uNormalMap, uvZ));

        nX.x *= side.x;
        nY.x *= side.y;
        nZ.x *= -side.z;

        nX = vec3(nX.xy + N.zy, abs(nX.z) * N.x);
        nY = vec3(nY.xy + N.xz, abs(nY.z) * N.y);
        nZ = vec3(nZ.xy + N.xy, abs(nZ.z) * N.z);

        s.normal = normalize(nX.zyx * w.x + nY.xzy * w.y + nZ.xyz * w.z);
    }
    return s;
}

#endif

float cascadeShadow(int level, vec3 N, vec3 L, float ndotl, float turn) {
    float texel = uCascadeTexel[level];
    float span = texel * float(textureSize(uShadowDepth, 0).x);
    float slope = 1.0 - ndotl;

    vec3 pos = vWorldPos + N * texel * (1.0 + 1.5 * slope);
    vec3 uvz = (uCascadeMatrix[level] * vec4(pos, 1.0)).xyz * 0.5 + 0.5;

    if (uvz.z >= 1.0) {
        return 1.0;
    }

    uvz.z -= texel * (0.5 + slope) / uCascadeDepth[level];

    float search = LIGHT_SIZE * 6.0 / span;
    float blockers = 0.0;
    float found = 0.0;
    int searchTaps = uNoiseFrame >= 0 ? SEARCH_TAPS / 2 : SEARCH_TAPS;
    int shadowTaps = uNoiseFrame >= 0 ? SHADOW_TAPS / 2 : SHADOW_TAPS;

    for (int i = 0; i < searchTaps; i++) {
        float d = shadowDepth(level, uvz.xy + vogel(i, searchTaps, turn) * search);

        if (d < uvz.z) {
            blockers += d;
            found += 1.0;
        }
    }

    if (found == 0.0) {
        return 1.0;
    }

    float gap = (uvz.z - blockers / found) * uCascadeDepth[level];
    float radius = max(gap * LIGHT_SIZE, texel * 2.0) / span;
    float lit = 0.0;

    for (int i = 0; i < shadowTaps; i++) {
        lit += shadowTest(level, vec3(uvz.xy + vogel(i, shadowTaps, turn) * radius, uvz.z));
    }

    return lit / float(shadowTaps);
}

float sunShadow(vec3 N, vec3 L, float ndotl) {
    if (ndotl <= 0.0) {
        return 0.0;
    }

    float turn = noise() * 6.2831853;

    for (int level = 0; level < 4; level++) {
        if (level >= uCascadeCount) {
            break;
        }

        float reach = length(vWorldPos - uCascadeCentre[level]) / uCascadeEnd[level];

        if (reach < 1.0) {
            float blend = smoothstep(0.8, 1.0, reach);

            if (uNoiseFrame >= 0 && blend > 0.0) {
                float pick = fract(turn * 1.1140846 + 0.618034);

                if (pick >= blend) {
                    return cascadeShadow(level, N, L, ndotl, turn);
                }
                return level + 1 < uCascadeCount ? cascadeShadow(level + 1, N, L, ndotl, turn) : 1.0;
            }

            float shadow = cascadeShadow(level, N, L, ndotl, turn);

            if (blend > 0.0 && level + 1 < uCascadeCount) {
                shadow = mix(shadow, cascadeShadow(level + 1, N, L, ndotl, turn), blend);
            } else if (blend > 0.0) {
                shadow = mix(shadow, 1.0, blend);
            }

            return shadow;
        }
    }

    return 1.0;
}

const float ATLAS_ASPECT = 2.0;

float localShadow(int entry, vec3 N, vec3 toLight, float dist) {
    int base = uShadowBase + entry * 5;
    mat4 m = mat4(texelFetch(uLights, base), texelFetch(uLights, base + 1),
                  texelFetch(uLights, base + 2), texelFetch(uLights, base + 3));
    vec4 rect = texelFetch(uLights, base + 4);

    vec3 pos = vWorldPos + N * rect.w * dist * 1.5 + toLight * rect.w * dist * 0.5;
    vec4 clip = m * vec4(pos, 1.0);

    if (clip.w <= 0.0) {
        return 1.0;
    }

    vec3 ndc = clip.xyz / clip.w;

    if (any(greaterThan(abs(ndc.xy), vec2(1.0))) || ndc.z >= 1.0) {
        return 1.0;
    }

    vec2 size = vec2(rect.z, rect.z * ATLAS_ASPECT);
    vec2 texel = 1.0 / vec2(textureSize(uLocalShadow, 0));
    vec2 low = rect.xy + texel * 1.5;
    vec2 high = rect.xy + size - texel * 1.5;
    vec2 uv = rect.xy + (ndc.xy * 0.5 + 0.5) * size;
    float depth = ndc.z * 0.5 + 0.5 - 0.00015;
    float lit = 0.0;

    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            lit += texture(uLocalShadow, vec3(clamp(uv + vec2(x, y) * texel, low, high), depth));
        }
    }
    return lit / 9.0;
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

int clusterIndex() {
    float depth = max(-(uView * vec4(vWorldPos, 1.0)).z, 0.0001);
    int x = clamp(int(gl_FragCoord.x * uClusterParams.x), 0, 15);
    int y = clamp(int(gl_FragCoord.y * uClusterParams.y), 0, 8);
    int z = clamp(int(log(depth) * uClusterParams.z - uClusterParams.w), 0, 23);

    return (z * 9 + y) * 16 + x;
}

uvec2 cluster() {
    int index = clusterIndex() * 4;
    return uvec2(texelFetch(uClusters, index).r, texelFetch(uClusters, index + 1).r);
}

void applyDecals(inout vec3 albedo, inout vec3 N, inout float metallic, inout float roughness, vec3 geometric) {
    int index = clusterIndex() * 4;
    uint first = texelFetch(uClusters, index + 2).r;
    uint count = texelFetch(uClusters, index + 3).r;
    vec3 dx = dFdx(vWorldPos);
    vec3 dy = dFdy(vWorldPos);
    vec4 p = vec4(vWorldPos, 1.0);

    for (uint i = 0u; i < count; i++) {
        int at = uDecalBase + int(texelFetch(uClusters, int(first + i)).r) * 5;
        vec4 r0 = texelFetch(uLights, at);
        vec4 r1 = texelFetch(uLights, at + 1);
        vec4 r2 = texelFetch(uLights, at + 2);
        vec3 local = vec3(dot(r0, p), dot(r1, p), dot(r2, p));

        if (any(greaterThan(abs(local), vec3(0.5)))) {
            continue;
        }

        vec3 up = normalize(r1.xyz);
        float facing = smoothstep(0.2, 0.5, dot(geometric, up));
        float edge = 1.0 - smoothstep(0.3, 0.5, abs(local.y));

        if (facing * edge <= 0.0) {
            continue;
        }

        vec4 tint = texelFetch(uLights, at + 3);
        vec4 info = texelFetch(uLights, at + 4);
        vec2 uv = vec2(local.x + 0.5, 0.5 - local.z);
        vec2 gx = vec2(dot(r0.xyz, dx), -dot(r2.xyz, dx));
        vec2 gy = vec2(dot(r0.xyz, dy), -dot(r2.xyz, dy));

        vec4 decal = textureGrad(uDecalMaps, vec3(uv, info.x), gx, gy);
        float amount = decal.a * tint.a * facing * edge;

        if (amount <= 0.002) {
            continue;
        }

        albedo = mix(albedo, decal.rgb * tint.rgb, amount);
        metallic *= 1.0 - amount;

        if (info.z >= 0.0) {
            roughness = mix(roughness, info.z, amount);
        }

        if (info.y >= 0.0) {
            vec3 n = normalTexel(textureGrad(uDecalNormals, vec3(uv, info.y), gx, gy));
            vec3 bent = normalize(normalize(r0.xyz) * n.x - normalize(r2.xyz) * n.y + N * n.z);
            N = normalize(mix(N, bent, amount));
        }
    }
}

vec3 localLights(vec3 N, vec3 geometric, vec3 V, vec3 diffuse, vec3 F0, float roughness, vec3 scatter) {
    uvec2 range = uCapture == 1 ? uvec2(0u, uint(min(uLightCount, 32))) : cluster();
    vec3 sum = vec3(0.0);

    for (uint i = 0u; i < range.y; i++) {
        int index = (uCapture == 1 ? int(i) : int(texelFetch(uClusters, int(range.x + i)).r)) * 4;
        vec4 a = texelFetch(uLights, index);
        vec4 b = texelFetch(uLights, index + 1);
        vec4 c = texelFetch(uLights, index + 2);
        vec4 d = texelFetch(uLights, index + 3);

        vec3 toLight = a.xyz - vWorldPos;
        float dist = max(length(toLight), 0.0001);

        if (dist >= a.w) {
            continue;
        }

        vec3 L = toLight / dist;
        float fade = clamp(1.0 - pow(dist / a.w, 4.0), 0.0, 1.0);
        float attenuation = fade * fade / (dist * dist + 1.0);

        if (b.w > 0.5) {
            float cone = dot(-L, c.xyz);
            attenuation *= smoothstep(c.w, d.x, cone);
        }

        if (attenuation <= 0.00001 || dot(N, L) <= 0.0) {
            continue;
        }

        float shadow = 1.0;

        if (d.y >= 0.0) {
            int entry = int(d.y) + (b.w > 0.5 ? 0 : pointFace(-toLight));
            shadow = localShadow(entry, geometric, L, dist);
        }

        sum += shadeModel(N, V, L, diffuse, F0, roughness, scatter) * b.rgb * attenuation * shadow;
    }
    return sum;
}

float cloudHash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float cloudNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(cloudHash(i), cloudHash(i + vec2(1, 0)), f.x),
               mix(cloudHash(i + vec2(0, 1)), cloudHash(i + vec2(1, 1)), f.x), f.y);
}

float cloudShadow(vec3 L) {
    if (uClouds <= 0.0 || L.y < 0.05) {
        return 1.0;
    }

    vec2 xz = vWorldPos.xz + L.xz * ((1600.0 - vWorldPos.y) / L.y);
    vec2 p = (xz + uCloudOffset) * 0.00055;
    float sum = 0.0;
    float amplitude = 0.5;

    for (int i = 0; i < 4; i++) {
        sum += cloudNoise(p) * amplitude;
        p = mat2(1.6, 1.2, -1.2, 1.6) * p + 3.7;
        amplitude *= 0.5;
    }

    float edge = 1.0 - uClouds;
    return 1.0 - 0.8 * smoothstep(edge, edge + 0.28, sum / 0.97);
}

float caustics(vec2 xz) {
    vec2 p = mod(xz * 0.7, 62.831853) - 250.0;
    vec2 i = p;
    float c = 1.0;
    float t = uTime * 0.5 + 23.0;

    for (int n = 0; n < 4; n++) {
        float tt = t * (1.0 - 3.5 / float(n + 1));
        i = p + vec2(cos(tt - i.x) + sin(tt + i.y), sin(tt - i.y) + cos(tt + i.x));
        c += 1.0 / length(vec2(p.x / (sin(i.x + tt) / 0.005), p.y / (cos(i.y + tt) / 0.005)));
    }

    c = 1.17 - pow(c / 4.0, 1.4);
    return pow(abs(c), 8.0);
}

float underwater() {
    if (uCaustics <= 0.0 || vWorldPos.y >= uWaterLevel || vWorldPos.x < uWaterArea.x || vWorldPos.z < uWaterArea.y
            || vWorldPos.x > uWaterArea.z || vWorldPos.z > uWaterArea.w) {
        return -1.0;
    }
    return uWaterLevel - vWorldPos.y;
}

vec3 skyIrradiance(vec3 N) {
    return max(uSkyLight[0] + uSkyLight[1] * N.x + uSkyLight[2] * N.y + uSkyLight[3] * N.z, vec3(0.0));
}

vec3 volumeIrradiance(vec3 N, vec3 position) {
    vec3 grid = clamp((position + N * uVolumeStep * 0.35 - uVolumeMin) / uVolumeStep, vec3(0.0), uVolumeCount - 1.0);
    vec3 size = vec3(textureSize(uVolume, 0));
    vec3 base = (grid + 0.5) / size;
    float block = uVolumeCount.x / size.x;

    vec3 e0 = texture(uVolume, base).rgb;
    vec3 ex = texture(uVolume, base + vec3(block, 0.0, 0.0)).rgb;
    vec3 ey = texture(uVolume, base + vec3(block * 2.0, 0.0, 0.0)).rgb;
    vec3 ez = texture(uVolume, base + vec3(block * 3.0, 0.0, 0.0)).rgb;

    vec3 local = max(e0 + ex * N.x + ey * N.y + ez * N.z, vec3(0.0));

    if (uSkyAmbient == 0) {
        return local;
    }

    vec3 high = uVolumeMin + uVolumeStep * (uVolumeCount - 1.0);
    vec3 outside = max(max(uVolumeMin - position, position - high), vec3(0.0));
    float away = smoothstep(0.0, 10.0, length(outside));
    return mix(local, skyIrradiance(N), away);
}

vec2 encodeNormal(vec3 n) {
    n /= abs(n.x) + abs(n.y) + abs(n.z);
    vec2 folded = (1.0 - abs(n.zx)) * vec2(n.x >= 0.0 ? 1.0 : -1.0, n.z >= 0.0 ? 1.0 : -1.0);
    return n.y >= 0.0 ? n.xz : folded;
}

vec3 multiScatter(vec3 F0, vec2 ab) {
    float energy = ab.x + ab.y;
    return vec3(1.0) + F0 * (1.0 - energy) / max(energy, 0.001);
}

vec3 probeDirection(vec3 R) {
    if (uProbeBox == 0) {
        return R;
    }

    vec3 safeR = mix(R, vec3(0.0001), lessThan(abs(R), vec3(0.0001)));
    vec3 furthest = max((uProbeMax - vWorldPos) / safeR, (uProbeMin - vWorldPos) / safeR);
    float reach = min(min(furthest.x, furthest.y), furthest.z);

    return vWorldPos + R * reach - uProbePos;
}

vec2 rainRipples(vec2 p, float time) {
    vec2 sum = vec2(0.0);

    for (int layer = 0; layer < 2; layer++) {
        vec2 q = p * (layer == 0 ? 2.3 : 3.7) + float(layer) * 17.31;
        vec2 cell = floor(q);
        vec2 local = fract(q);

        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                vec2 c = cell + vec2(float(i), float(j));
                vec2 h = fract(sin(vec2(dot(c, vec2(12.9898, 78.233)), dot(c, vec2(39.3468, 11.135)))) * 43758.5453);
                float t = fract(time * (0.9 + h.y * 0.5) + h.x * 13.0);
                vec2 d = local - vec2(float(i), float(j)) - h;
                float r = length(d);
                float x = r - t * 0.85;
                float window = exp(-x * x * 180.0);
                float wave = cos(x * 42.0) * window * (1.0 - t) * (1.0 - t);
                sum += d / max(r, 0.0001) * wave;
            }
        }
    }
    return sum * 0.35;
}

void main() {
    vec3 N = length(vNormal) > 0.0001 ? normalize(vNormal) : vec3(0.0, 1.0, 0.0);
    N = gl_FrontFacing || uTranslucency > 0.0 ? N : -N;

#ifdef TERRAIN
    Surface surface = sampleTerrain(N);
#else
    Surface surface = uTriplanar > 0.0 ? sampleWorld(N) : sampleUV(N);
#endif

#ifdef FEEDBACK
    vec2 feedbackUv = vUV * uTiling;
    vec2 feedbackX = dFdx(feedbackUv);
    vec2 feedbackY = dFdy(feedbackUv);

    if (uWantedSlot >= 0 && uTriplanar <= 0.0 && uCapture == 0) {
        ivec2 cell = ivec2(gl_FragCoord.xy) & 3;

        if (cell.x + cell.y * 4 == uWantedPhase) {
            float longSide = sqrt(max(dot(feedbackX, feedbackX), dot(feedbackY, feedbackY)));
            float shortSide = sqrt(min(dot(feedbackX, feedbackX), dot(feedbackY, feedbackY)));
            float step = max(max(longSide / 8.0, shortSide), 1e-8);
            atomicMax(wanted[uWantedSlot], uint(clamp((16.0 - log2(step)) * 16.0, 1.0, 1023.0)));
        }
    }
#endif

    if (surface.color.a < uCutout) {
        discard;
    }

    vec3 albedo = pow(uAlbedo, vec3(2.2)) * surface.color.rgb * vTint;
    float alphaMap = uCutout > 0.0 ? 1.0 : surface.color.a;

    vec3 geometric = N;
    N = surface.normal;

    float metallic = uMetallic * surface.orm.b;
    float mapOcclusion = surface.orm.r;
    float surfaceRoughness = uRoughness * surface.orm.g;

    if (uDecals == 1 && uCapture == 0) {
        applyDecals(albedo, N, metallic, surfaceRoughness, geometric);
    }

    float wet = clamp(uWetness + uRain * smoothstep(0.3, 0.9, geometric.y), 0.0, 1.0) * (1.0 - metallic);

    if (wet > 0.0) {
        albedo *= mix(1.0, 0.6, wet);
        surfaceRoughness = mix(surfaceRoughness, 0.14, wet);
        N = normalize(mix(N, geometric, wet * 0.7));
    }

#ifdef TERRAIN
    if (uRain > 0.2) {
        float low = valueNoise(vWorldPos.xz * 0.23) * 0.65 + valueNoise(vWorldPos.xz * 1.1) * 0.35;
        float edge = 0.7 - uRain * 0.14;
        float puddle = smoothstep(edge, edge + 0.04, low) * smoothstep(0.965, 0.995, geometric.y) * smoothstep(0.2, 0.7, uRain);

        if (puddle > 0.0) {
            vec2 ripple = uRainFall > 0.0 ? rainRipples(vWorldPos.xz, uTime) * uRainFall : vec2(0.0);
            albedo *= mix(1.0, 0.35, puddle);
            surfaceRoughness = mix(surfaceRoughness, 0.03, puddle);
            N = normalize(mix(N, normalize(geometric + vec3(ripple.x, 0.0, ripple.y)), puddle));
        }
    }
#endif

    vec3 V = normalize(uViewPos - vWorldPos);
    vec3 L = normalize(uLightDir);
    vec3 R = reflect(-V, N);

    vec3 dNdx = dFdx(N);
    vec3 dNdy = dFdy(N);
    float variance = 0.25 * (dot(dNdx, dNdx) + dot(dNdy, dNdy));
    float roughness = clamp(surfaceRoughness + min(2.0 * variance, 0.18), 0.045, 1.0);

    float ndotv = max(dot(N, V), 0.0001);
    float transmission = float(uRefract);

    vec3 F0 = mix(vec3(0.16 * uSpecular * uSpecular), albedo, metallic);
    vec3 diffuse = albedo * (1.0 - metallic) * (1.0 - transmission);

    vec2 ab = texture(uBrdfLut, vec2(ndotv, roughness)).rg;
    vec3 scatter = multiScatter(F0, ab);

    float cosLR = clamp(dot(L, R), -1.0, 1.0);
    vec3 tangentDir = R - L * cosLR;
    float tangentLen = length(tangentDir);
    vec3 Lsun = L;

    if (tangentLen > 0.0001) {
        float swing = min(acos(cosLR), uSunAngularRadius);
        Lsun = normalize(L * cos(swing) + (tangentDir / tangentLen) * sin(swing));
    }

    float sunRoughness = mix(roughness, max(roughness, 0.6), uOvercast);
    float widened = clamp(sunRoughness + uSunAngularRadius * 0.5, 0.0, 1.0);
    float normalisation = (sunRoughness / widened) * (sunRoughness / widened);
    float contact = uUseSSAO == 1 && uCapture == 0 ? texture(uSSAO, gl_FragCoord.xy / uScreenSize).g : 1.0;
    float sun = sunShadow(geometric, L, dot(geometric, L)) * cloudShadow(L) * contact;

    if (uModel != 0) {
        float facing = dot(geometric, L);
        float band = uModel == 1 ? max(uModelAmount * 0.6, 0.05) : uModel == 2 ? 0.25 : 0.4;

        if (facing < 0.2) {
            sun = max(sun, smoothstep(-band, 0.2, facing) * cloudShadow(L) * contact);
        }
    }

    if (uModel == 2 && length(vTangent.xyz) > 0.0001) {
        vec3 T = normalize(vTangent.xyz - N * dot(vTangent.xyz, N));
        hairStrand = normalize(cross(N, T) * (vTangent.w < 0.0 ? -1.0 : 1.0));
    }

    vec3 direct = shadeModel(N, V, Lsun, diffuse, F0, sunRoughness, scatter * normalisation) * uLightColor * sun;
    float submerged = underwater();

    if (submerged > 0.0) {
        vec3 fade = exp(-vec3(0.45, 0.09, 0.06) * submerged);
        float light = caustics(vWorldPos.xz + L.xz * submerged / max(L.y, 0.2)) * uCaustics;
        direct = direct * fade * (0.55 + light * 2.2);
    }

    direct += localLights(N, geometric, V, diffuse, F0, roughness, scatter);

    if (uTranslucency > 0.0) {
        direct += diffuse * uLightColor * sun * uTranslucency * (0.25 + pow(max(dot(-V, L), 0.0), 4.0) * 1.5);
    }

    vec3 Fa = fresnelRoughness(ndotv, F0, roughness);

    float occlusion = (uUseSSAO == 1 ? texture(uSSAO, gl_FragCoord.xy / uScreenSize).r : 1.0) * mapOcclusion;
    float specOcclusion = clamp(pow(ndotv + occlusion, exp2(-16.0 * roughness - 1.0)) - 1.0 + occlusion, 0.0, 1.0);

    float horizon = clamp(1.0 + dot(R, N), 0.0, 1.0);
    vec3 reflection = textureLod(uPrefilter, probeDirection(R), roughness * (2.0 - roughness) * uPrefilterMaxLod).rgb
                    * uReflection * horizon * horizon;

    float bounce = uCapture == 1 ? uFeedback : 1.0;
    vec3 glossWeight = (F0 * ab.x + ab.y) * scatter * specOcclusion;
    vec3 irradiance = volumeIrradiance(N, vWorldPos);

    if (uUseGI == 1) {
        vec4 screen = texture(uGI, gl_FragCoord.xy / uScreenSize);
        irradiance = mix(irradiance, screen.rgb, screen.a * 0.85);
    }

    vec3 ambient = (vec3(1.0) - Fa) * diffuse * irradiance * occlusion * bounce
                 + reflection * glossWeight;

    vec3 color = ambient + direct + uEmissive * surface.glow
               + diffuse * vec3(0.75, 0.8, 1.0) * uFlash * (0.55 + 0.45 * max(N.y, 0.0)) * occlusion;

    if (uClearcoat > 0.0) {
        float ccRough = clamp(uClearcoatRoughness, 0.03, 1.0);
        vec3 ccDirect = shade(N, V, Lsun, vec3(0.0), vec3(0.04), ccRough, vec3(1.0)) * uLightColor * sun;
        vec3 ccReflection = textureLod(uPrefilter, probeDirection(R), ccRough * uPrefilterMaxLod).rgb * uReflection;
        float ccFresnel = 0.04 + 0.96 * pow(clamp(1.0 - ndotv, 0.0, 1.0), 5.0);

        color = color * (1.0 - ccFresnel * uClearcoat) + (ccDirect + ccReflection * ccFresnel) * uClearcoat;
    }

    float alpha = uAlpha * alphaMap;

    if (uRefract == 1) {
        vec3 bent = refract(-V, N, 1.0 / max(uIor, 1.0));
        vec4 clip = uProj * uView * vec4(vWorldPos + bent * uThickness, 1.0);
        vec2 screen = clamp(clip.xy / max(clip.w, 0.0001) * 0.5 + 0.5, vec2(0.001), vec2(0.999));

#ifdef TERRAIN
        vec3 behind = vec3(0.0);
#else
        vec3 behind = textureLod(uSceneColor, screen, roughness * 5.0).rgb;
#endif
        vec3 tint = albedo * exp(-uAbsorption * uThickness);

        color += behind * tint * (vec3(1.0) - Fa);
        alpha = 1.0;
    }

    float keep = 1.0;

    if (uFog > 0.0) {
        float fog = exp(-length(uViewPos - vWorldPos) * uFog);
        keep = fog;
        float toward = dot(normalize(vWorldPos - uViewPos), L);
        float glow = 0.12 / pow(1.36 - 1.2 * toward, 1.5);
        color = mix(pow(uFogColor, vec3(2.2)) + uFogSun * glow, color, fog);
    }

    if (any(isnan(color)) || any(isinf(color))) {
        color = vec3(0.0);
    }

    if (uCapture == 1) {
        alpha = gl_FrontFacing ? 1.0 : 0.0;
    }

    FragColor = vec4(color, alpha);

    float mirror = uRefract == 1 || uClearcoat > 0.99 ? 0.0 : keep * alpha;
    Mirror = vec4(reflection * glossWeight * mirror, roughness);
    Gloss = vec4(glossWeight * uReflection * horizon * horizon * mirror, 1.0);
    Facing = encodeNormal(N);
}
