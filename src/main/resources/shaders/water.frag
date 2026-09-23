#version 330 core
in vec3 vWorldPos;
in vec3 vNormal;
in float vCrest;

const float PI = 3.14159265359;

uniform sampler2D uScene;
uniform sampler2D uDepth;
uniform sampler2D uRipples;
uniform samplerCube uPrefilter;
uniform sampler2DArrayShadow uShadowMap;

uniform mat4  uView;
uniform mat4  uProj;
uniform mat4  uViewProj;
uniform vec3  uViewPos;
uniform vec2  uScreenSize;
uniform vec2  uDepthParams;
uniform float uPrefilterMaxLod;

uniform vec3  uLightDir;
uniform vec3  uLightColor;
uniform mat4  uCascadeMatrix[3];
uniform float uCascadeEnd[3];
uniform vec3  uCascadeCentre[3];
uniform int   uCascadeCount;

uniform vec4  uArea;
uniform vec3  uColor;
uniform float uClarity;
uniform float uFoam;
uniform float uTime;
uniform vec2  uWind;
uniform vec3  uAmbient;

uniform float uFog;
uniform vec3  uFogColor;
uniform vec3  uFogSun;

out vec4 FragColor;

float linearDepth(float raw) {
    return uDepthParams.y / (raw * 2.0 - 1.0 + uDepthParams.x);
}

float sunShadow() {
    for (int i = 0; i < 3; i++) {
        if (i >= uCascadeCount) {
            break;
        }
        vec3 d = abs(vWorldPos - uCascadeCentre[i]);
        if (max(d.x, max(d.y, d.z)) > uCascadeEnd[i]) {
            continue;
        }
        vec4 p = uCascadeMatrix[i] * vec4(vWorldPos, 1.0);
        vec3 uvz = p.xyz / p.w * 0.5 + 0.5;
        return texture(uShadowMap, vec4(uvz.xy, float(i), uvz.z - 0.002));
    }
    return 1.0;
}

vec2 project(vec3 world) {
    vec4 clip = uViewProj * vec4(world, 1.0);
    return clip.xy / clip.w * 0.5 + 0.5;
}

vec3 reflection(vec3 R, float distanceToEye, out float found) {
    found = 0.0;
    vec3 start = vWorldPos;
    float step = clamp(distanceToEye * 0.05, 0.25, 4.0);
    vec3 p = start;

    for (int i = 0; i < 32; i++) {
        p += R * step;
        step *= 1.12;
        vec4 clip = uViewProj * vec4(p, 1.0);

        if (clip.w <= 0.0) {
            break;
        }

        vec2 uv = clip.xy / clip.w * 0.5 + 0.5;

        if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) {
            break;
        }

        float scene = linearDepth(texture(uDepth, uv).r);
        float ray = clip.w;

        if (ray > scene && ray - scene < step * 2.5 + 0.5) {
            vec2 edge = smoothstep(vec2(0.0), vec2(0.08), uv) * smoothstep(vec2(0.0), vec2(0.08), 1.0 - uv);
            found = edge.x * edge.y * (1.0 - float(i) / 32.0);
            return texture(uScene, uv).rgb;
        }
    }
    return vec3(0.0);
}

void main() {
    if (vWorldPos.x < uArea.x || vWorldPos.z < uArea.y || vWorldPos.x > uArea.z || vWorldPos.z > uArea.w) {
        discard;
    }

    vec3 toEye = uViewPos - vWorldPos;
    float distanceToEye = length(toEye);
    vec3 V = toEye / distanceToEye;
    bool below = !gl_FrontFacing;

    vec2 flow = uWind * 0.03 * uTime;
    vec3 r1 = texture(uRipples, vWorldPos.xz * 0.11 + flow).xyz * 2.0 - 1.0;
    vec3 r2 = texture(uRipples, vWorldPos.xz * 0.037 - flow * 0.6 + 0.37).xyz * 2.0 - 1.0;
    vec3 r3 = texture(uRipples, mat2(0.8, -0.6, 0.6, 0.8) * vWorldPos.xz * 0.009 + flow * 0.2).xyz * 2.0 - 1.0;
    float detail = 1.0 - smoothstep(20.0, 160.0, distanceToEye);
    vec3 ripple = (r1 * 0.6 + r2 * 0.4) * detail + r3 * (1.0 - detail * 0.5) * 0.5;
    vec3 wave = normalize(mix(vNormal, vec3(0.0, 1.0, 0.0), smoothstep(40.0, 220.0, distanceToEye) * 0.75));
    vec3 N = normalize(wave + vec3(ripple.x, 0.0, ripple.y) * 0.22);

    if (below) {
        N = -N;
    }

    vec2 screen = gl_FragCoord.xy / uScreenSize;
    float sceneDepth = linearDepth(texture(uDepth, screen).r);
    float waterDepth = linearDepth(gl_FragCoord.z);
    float thickness = max(sceneDepth - waterDepth, 0.0);

    vec2 bent = screen + N.xz * 0.04 * clamp(thickness, 0.0, 1.0) * (1.0 - smoothstep(10.0, 80.0, distanceToEye));
    if (linearDepth(texture(uDepth, bent).r) < waterDepth) {
        bent = screen;
    }
    vec3 behind = texture(uScene, bent).rgb;
    float path = max(linearDepth(texture(uDepth, bent).r) - waterDepth, 0.0);

    vec3 absorb = vec3(0.45, 0.09, 0.06) * (6.0 / uClarity);
    vec3 through = exp(-absorb * path);
    vec3 scatter = uColor * (uAmbient + uLightColor * max(uLightDir.y, 0.0) * 0.25);
    vec3 water = behind * through + scatter * (1.0 - through);

    float cosine = max(dot(N, V), 0.0);
    float fresnel = below ? 0.0 : 0.02 + 0.98 * pow(1.0 - cosine, 5.0);

    vec3 R = reflect(-V, N);
    R.y = abs(R.y);
    float found;
    vec3 mirrored = below ? vec3(0.0) : reflection(R, distanceToEye, found);
    vec3 sky = textureLod(uPrefilter, R, 0.08 * uPrefilterMaxLod).rgb;
    vec3 reflected = mix(sky, mirrored, found);

    float shadow = sunShadow();
    vec3 L = normalize(uLightDir);
    vec3 H = normalize(L + V);
    float roughness = 0.06;
    float a2 = roughness * roughness * roughness * roughness;
    float nh = max(dot(N, H), 0.0);
    float d = nh * nh * (a2 - 1.0) + 1.0;
    float spec = a2 / (PI * d * d) * 0.25 * max(dot(N, L), 0.0);
    vec3 glint = uLightColor * spec * fresnel * shadow;

    vec3 color = mix(water, reflected, fresnel) + glint;

    float shore = 1.0 - smoothstep(0.0, 0.3, thickness * max(V.y, 0.2));
    float surf = 0.5 + 0.5 * sin(thickness * 9.0 - uTime * 1.6);
    float noise = texture(uRipples, vWorldPos.xz * 0.35 + flow * 2.0).z;
    float noise2 = texture(uRipples, vWorldPos.xz * 0.9 - flow * 3.0 + 0.5).z;
    float grain = noise * 0.6 + noise2 * 0.4;
    float foam = uFoam * clamp(shore * smoothstep(0.55, 0.8, grain + surf * 0.25)
                               + smoothstep(0.7, 1.1, vCrest) * smoothstep(0.5, 0.8, grain), 0.0, 1.0);
    color = mix(color, (uAmbient + uLightColor * max(L.y, 0.0) * shadow) * 0.7, foam * 0.7);

    if (below) {
        color = mix(uColor * uAmbient * 1.2, behind, exp(-distanceToEye * 0.15));
    }

    if (uFog > 0.0 && !below) {
        float fog = exp(-distanceToEye * uFog);
        float glow = 0.12 / pow(1.36 - 1.2 * dot(-V, L), 1.5);
        color = mix(pow(uFogColor, vec3(2.2)) + uFogSun * glow, color, fog);
    }

    float edge = smoothstep(0.0, 0.08, thickness);
    color = mix(behind, color, below ? 1.0 : edge);

    if (any(isnan(color)) || any(isinf(color))) {
        color = behind;
    }

    FragColor = vec4(color, 1.0);
}
