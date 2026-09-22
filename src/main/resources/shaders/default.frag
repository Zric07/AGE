#version 330 core
in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUV;
in vec4 vTangent;

uniform sampler2DArrayShadow uShadowMap;
uniform sampler2DArray uShadowDepth;
uniform int   uCascadeCount;
uniform mat4  uCascadeMatrix[3];
uniform vec3  uCascadeCentre[3];
uniform float uCascadeEnd[3];
uniform float uCascadeTexel[3];
uniform float uCascadeDepth[3];

uniform vec3  uAlbedo;
uniform float uMetallic;
uniform float uRoughness;
uniform float uSpecular;
uniform vec3  uEmissive;
uniform float uAlpha;
uniform float uClearcoat;
uniform float uClearcoatRoughness;

uniform sampler2D uColorMap;
uniform sampler2D uNormalMap;
uniform sampler2D uSurfaceMap;
uniform sampler2D uEmissiveMap;
uniform int   uHasNormal;
uniform vec2  uTiling;
uniform float uTriplanar;
uniform float uNormalStrength;
uniform float uCutout;

uniform vec3  uLightDir;
uniform vec3  uLightColor;
uniform float uSunAngularRadius;
uniform vec3  uViewPos;

#define MAX_POINT_LIGHTS 4
uniform int   uPointCount;
uniform vec3  uPointPos[MAX_POINT_LIGHTS];
uniform vec3  uPointColor[MAX_POINT_LIGHTS];
uniform float uPointRange[MAX_POINT_LIGHTS];
uniform samplerCubeShadow uPointShadow0;
uniform samplerCubeShadow uPointShadow1;
uniform samplerCubeShadow uPointShadow2;
uniform vec3  uPointShadowPos[3];
uniform float uPointShadowFar;
uniform int   uPointShadowCount;

uniform samplerCube uIrradiance;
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
uniform sampler2D uSceneColor;
uniform int   uRefract;
uniform float uIor;
uniform float uThickness;
uniform vec3  uAbsorption;

uniform sampler2D uSSAO;
uniform vec2  uScreenSize;
uniform int   uUseSSAO;

uniform float uFog;
uniform vec3  uFogColor;

out vec4 FragColor;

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
    return F0 + (1.0 - F0) * pow(1.0 - cosTheta, 5.0);
}

vec3 fresnelRoughness(float cosTheta, vec3 F0, float roughness) {
    return F0 + (max(vec3(1.0 - roughness), F0) - F0) * pow(1.0 - cosTheta, 5.0);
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

float noise() {
    return fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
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

vec3 unpackNormal(vec4 texel) {
    vec3 n = texel.xyz * 2.0 - 1.0;
    n.xy *= uNormalStrength;
    return n;
}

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

    for (int i = 0; i < SEARCH_TAPS; i++) {
        float d = shadowDepth(level, uvz.xy + vogel(i, SEARCH_TAPS, turn) * search);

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

    for (int i = 0; i < SHADOW_TAPS; i++) {
        lit += shadowTest(level, vec3(uvz.xy + vogel(i, SHADOW_TAPS, turn) * radius, uvz.z));
    }

    return lit / float(SHADOW_TAPS);
}

float sunShadow(vec3 N, vec3 L, float ndotl) {
    if (ndotl <= 0.0) {
        return 0.0;
    }

    float turn = noise() * 6.2831853;

    for (int level = 0; level < 3; level++) {
        if (level >= uCascadeCount) {
            break;
        }

        float reach = length(vWorldPos - uCascadeCentre[level]) / uCascadeEnd[level];

        if (reach < 1.0) {
            float shadow = cascadeShadow(level, N, L, ndotl, turn);
            float blend = smoothstep(0.8, 1.0, reach);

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

float pointShadowTest(int which, vec4 lookup) {
    if (which == 0) return texture(uPointShadow0, lookup);
    if (which == 1) return texture(uPointShadow1, lookup);
    return texture(uPointShadow2, lookup);
}

float pointShadow(int which, vec3 N, vec3 L) {
    vec3 lookup = vWorldPos + N * 0.02 + L * 0.02 - uPointShadowPos[which];
    float dist = length(lookup);

    if (dist >= uPointShadowFar) {
        return 1.0;
    }

    float ref = dist / uPointShadowFar - 0.0015;
    vec3 side = normalize(cross(lookup, abs(lookup.y) < 0.9 * dist ? vec3(0, 1, 0) : vec3(1, 0, 0)));
    vec3 up = cross(side, lookup / dist);
    float radius = 0.004 * dist + 0.01;
    float lit = pointShadowTest(which, vec4(lookup, ref));

    lit += pointShadowTest(which, vec4(lookup + side * radius, ref));
    lit += pointShadowTest(which, vec4(lookup - side * radius, ref));
    lit += pointShadowTest(which, vec4(lookup + up * radius, ref));
    lit += pointShadowTest(which, vec4(lookup - up * radius, ref));

    return lit * 0.2;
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

void main() {
    vec3 N = length(vNormal) > 0.0001 ? normalize(vNormal) : vec3(0.0, 1.0, 0.0);
    N = gl_FrontFacing ? N : -N;

    Surface surface = uTriplanar > 0.0 ? sampleWorld(N) : sampleUV(N);

    if (surface.color.a < uCutout) {
        discard;
    }

    vec3 albedo = pow(uAlbedo, vec3(2.2)) * surface.color.rgb;
    float alphaMap = uCutout > 0.0 ? 1.0 : surface.color.a;

    vec3 geometric = N;
    N = surface.normal;

    float metallic = uMetallic * surface.orm.b;
    float mapOcclusion = surface.orm.r;

    vec3 V = normalize(uViewPos - vWorldPos);
    vec3 L = normalize(uLightDir);
    vec3 R = reflect(-V, N);

    vec3 dNdx = dFdx(N);
    vec3 dNdy = dFdy(N);
    float variance = 0.25 * (dot(dNdx, dNdx) + dot(dNdy, dNdy));
    float roughness = clamp(uRoughness * surface.orm.g + min(2.0 * variance, 0.18), 0.045, 1.0);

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

    float widened = clamp(roughness + uSunAngularRadius * 0.5, 0.0, 1.0);
    float normalisation = (roughness / widened) * (roughness / widened);
    float sun = sunShadow(geometric, L, dot(geometric, L));

    vec3 direct = shade(N, V, Lsun, diffuse, F0, roughness, scatter * normalisation) * uLightColor * sun;

    for (int i = 0; i < uPointCount && i < MAX_POINT_LIGHTS; i++) {
        vec3 toLight = uPointPos[i] - vWorldPos;
        float dist = max(length(toLight), 0.0001);
        float cutoff = clamp(1.0 - pow(dist / max(uPointRange[i], 0.001), 4.0), 0.0, 1.0);
        float attenuation = cutoff * cutoff / (dist * dist + 1.0);

        if (attenuation > 0.0001) {
            vec3 Lp = toLight / dist;
            float blocked = i < uPointShadowCount && dot(N, Lp) > 0.0 ? pointShadow(i, geometric, Lp) : 1.0;

            direct += shade(N, V, Lp, diffuse, F0, roughness, scatter) * uPointColor[i] * attenuation * blocked;
        }
    }

    vec3 Fa = fresnelRoughness(ndotv, F0, roughness);

    float occlusion = (uUseSSAO == 1 ? texture(uSSAO, gl_FragCoord.xy / uScreenSize).r : 1.0) * mapOcclusion;
    float specOcclusion = clamp(pow(ndotv + occlusion, exp2(-16.0 * roughness - 1.0)) - 1.0 + occlusion, 0.0, 1.0);

    float horizon = clamp(1.0 + dot(R, N), 0.0, 1.0);
    vec3 reflection = textureLod(uPrefilter, probeDirection(R), roughness * (2.0 - roughness) * uPrefilterMaxLod).rgb
                    * uReflection * horizon * horizon;

    vec3 ambient = (vec3(1.0) - Fa) * diffuse * texture(uIrradiance, N).rgb * occlusion
                 + reflection * (F0 * ab.x + ab.y) * scatter * specOcclusion;

    vec3 color = ambient + direct + uEmissive * surface.glow;

    if (uClearcoat > 0.0) {
        float ccRough = clamp(uClearcoatRoughness, 0.03, 1.0);
        vec3 ccDirect = shade(N, V, Lsun, vec3(0.0), vec3(0.04), ccRough, vec3(1.0)) * uLightColor * sun;
        vec3 ccReflection = textureLod(uPrefilter, probeDirection(R), ccRough * uPrefilterMaxLod).rgb * uReflection;
        float ccFresnel = 0.04 + 0.96 * pow(1.0 - ndotv, 5.0);

        color = color * (1.0 - ccFresnel * uClearcoat) + (ccDirect + ccReflection * ccFresnel) * uClearcoat;
    }

    float alpha = uAlpha * alphaMap;

    if (uRefract == 1) {
        vec3 bent = refract(-V, N, 1.0 / max(uIor, 1.0));
        vec4 clip = uProj * uView * vec4(vWorldPos + bent * uThickness, 1.0);
        vec2 screen = clamp(clip.xy / max(clip.w, 0.0001) * 0.5 + 0.5, vec2(0.001), vec2(0.999));

        vec3 behind = textureLod(uSceneColor, screen, roughness * 5.0).rgb;
        vec3 tint = albedo * exp(-uAbsorption * uThickness);

        color += behind * tint * (vec3(1.0) - Fa);
        alpha = 1.0;
    }

    if (uFog > 0.0) {
        float fog = exp(-length(uViewPos - vWorldPos) * uFog);
        color = mix(pow(uFogColor, vec3(2.2)), color, fog);
    }

    if (any(isnan(color)) || any(isinf(color))) {
        color = vec3(0.0);
    }

    FragColor = vec4(color, alpha);
}
