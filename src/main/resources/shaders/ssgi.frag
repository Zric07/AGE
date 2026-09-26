#version 330 core
/* Streulicht im Bild: je Bildpunkt zwei Strahlen in die Halbkugel,
   Treffer holen ihr Licht aus dem letzten Bild. */
in vec2 vUV;

uniform sampler2D uDepth;
uniform sampler2D uRadiance;
uniform mat4  uProj;
uniform mat4  uInvProj;
uniform mat4  uReproject;
uniform vec2  uDepthParams;
uniform vec2  uTexel;
uniform float uFrame;
uniform float uReach;

out vec4 FragColor;

const int RAYS = 2;
const int STEPS = 14;
const float TAU = 6.2831853;

vec3 viewPosition(vec2 uv, float raw) {
    vec4 view = uInvProj * vec4(uv * 2.0 - 1.0, raw * 2.0 - 1.0, 1.0);
    return view.xyz / view.w;
}

float linearDepth(float raw) {
    return uDepthParams.y / (raw * 2.0 - 1.0 + uDepthParams.x);
}

float noise(vec2 pixel, float salt) {
    return fract(52.9829189 * fract(dot(pixel + salt * vec2(47.0, 17.0), vec2(0.06711056, 0.00583715))));
}

/* Normale aus den Nachbarn mit dem kleineren Sprung, damit Kanten sauber bleiben. */
vec3 normalAt(vec2 uv, vec3 centre) {
    vec3 r = viewPosition(uv + vec2(uTexel.x, 0.0), texture(uDepth, uv + vec2(uTexel.x, 0.0)).r) - centre;
    vec3 l = centre - viewPosition(uv - vec2(uTexel.x, 0.0), texture(uDepth, uv - vec2(uTexel.x, 0.0)).r);
    vec3 u = viewPosition(uv + vec2(0.0, uTexel.y), texture(uDepth, uv + vec2(0.0, uTexel.y)).r) - centre;
    vec3 d = centre - viewPosition(uv - vec2(0.0, uTexel.y), texture(uDepth, uv - vec2(0.0, uTexel.y)).r);
    vec3 dx = abs(r.z) < abs(l.z) ? r : l;
    vec3 dy = abs(u.z) < abs(d.z) ? u : d;
    return normalize(cross(dx, dy));
}

vec3 hemisphere(vec3 N, float a, float b) {
    float phi = TAU * a;
    float cosTheta = sqrt(1.0 - b);
    float sinTheta = sqrt(b);
    vec3 up = abs(N.y) < 0.999 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
    vec3 tx = normalize(cross(up, N));
    vec3 ty = cross(N, tx);
    return normalize(tx * cos(phi) * sinTheta + ty * sin(phi) * sinTheta + N * cosTheta);
}

void main() {
    float raw = texture(uDepth, vUV).r;

    if (raw >= 0.9999) {
        FragColor = vec4(0.0);
        return;
    }

    vec3 P = viewPosition(vUV, raw);
    vec3 N = normalAt(vUV, P);

    if (dot(N, -P) < 0.0) {
        N = -N;
    }

    float distanceToEye = -P.z;
    vec2 pixel = gl_FragCoord.xy;
    vec3 light = vec3(0.0);
    float hits = 0.0;

    for (int r = 0; r < RAYS; r++) {
        float a = fract(noise(pixel, uFrame) + float(r) * 0.61803399);
        float b = fract(noise(pixel.yx, uFrame + 13.0) + float(r) * 0.38196601);
        vec3 dir = hemisphere(N, a, b);
        vec3 origin = P + N * (0.02 + distanceToEye * 0.002);
        float step = uReach * (0.02 + 0.03 * noise(pixel, uFrame + float(r) * 7.0));
        float t = step;

        for (int i = 0; i < STEPS; i++) {
            vec3 p = origin + dir * t;
            vec4 clip = uProj * vec4(p, 1.0);

            if (clip.w <= 0.0) {
                break;
            }

            vec2 uv = clip.xy / clip.w * 0.5 + 0.5;

            if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) {
                break;
            }

            float sceneRaw = texture(uDepth, uv).r;
            float gap = -p.z - linearDepth(sceneRaw);

            if (gap > 0.0 && gap < 0.25 + t * 0.35 && sceneRaw < 0.9999) {
                vec4 before = uReproject * vec4(uv * 2.0 - 1.0, sceneRaw * 2.0 - 1.0, 1.0);
                vec2 previous = before.xy / before.w * 0.5 + 0.5;

                if (all(greaterThanEqual(previous, vec2(0.0))) && all(lessThanEqual(previous, vec2(1.0)))) {
                    vec3 seen = max(textureLod(uRadiance, previous, 0.0).rgb, vec3(0.0));
                    float bright = max(seen.r, max(seen.g, seen.b));
                    light += seen / max(1.0, bright / 16.0);
                    hits += 1.0;
                }
                break;
            }

            t += step;
            step *= 1.45;

            if (t > uReach) {
                break;
            }
        }
    }

    float fade = 1.0 - smoothstep(40.0, 80.0, distanceToEye);
    FragColor = vec4(hits > 0.0 ? light / hits : vec3(0.0), hits / float(RAYS) * fade);
}
