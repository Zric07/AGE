#version 330 core
in vec2  vCorner;
in vec4  vColor;
in vec3  vSun;
in vec3  vAmbient;
in vec3  vSunView;
in float vDistance;
in float vSize;
flat in int vKind;
in vec2  vNoise;
in float vDensity;

uniform sampler2D uDepth;
uniform sampler2D uNoise;
uniform vec2  uScreenSize;
uniform vec2  uDepthParams;
uniform float uFog;
uniform vec3  uFogColor;

out vec4 FragColor;

const int SPARK = 1;
const int FIRE = 2;
const int SMOKE = 3;
const int DUST = 4;
const int LEAF = 5;
const float PI = 3.14159265359;

void main() {
    float radius = length(vCorner);

    if (radius > 1.0 && vKind != SPARK) {
        discard;
    }

    float ndc = texture(uDepth, gl_FragCoord.xy / uScreenSize).r * 2.0 - 1.0;
    float scene = uDepthParams.y / (ndc + uDepthParams.x);
    float soft = clamp((scene - vDistance) / max(vSize, 0.01), 0.0, 1.0);
    float near = smoothstep(0.05, 0.6, vDistance);
    float haze = exp(-vDistance * uFog);

    if (vKind == SPARK) {
        float line = max(1.0 - abs(vCorner.y), 0.0) * (1.0 - smoothstep(0.6, 1.0, abs(vCorner.x)));
        FragColor = vec4(vColor.rgb * line * soft * haze, 0.0);
        return;
    }

    float shape = 1.0 - radius * radius;

    if (vKind == LEAF) {
        float alpha = vColor.a * smoothstep(1.0, 0.8, radius) * near;
        vec3 color = mix(uFogColor, vColor.rgb * (0.8 + 0.2 * vCorner.y), haze);
        FragColor = vec4(color * alpha, alpha);
        return;
    }

    if (vKind == FIRE || vKind == SMOKE) {
        float n = texture(uNoise, vNoise).r * 0.6 + texture(uNoise, vNoise * 2.3 + 0.5).r * 0.4;
        shape = clamp(shape * (n * 2.4 - 0.7), 0.0, 1.0);
    }

    if (vKind == SMOKE || vKind == DUST) {
        vec3 normal = vec3(vCorner, sqrt(max(1.0 - radius * radius, 0.0)));
        float alpha = 1.0 - exp(-vDensity * shape * normal.z * 4.0);
        float facing = dot(normal, vSunView);
        float through = pow(clamp(-facing, 0.0, 1.0), 4.0) * 0.6;
        float lit = mix(0.35, 1.0, facing * 0.5 + 0.5) + through;
        vec3 color = vColor.rgb * (vSun * lit / PI + vAmbient);
        color = mix(uFogColor, color, haze);
        alpha *= soft * near;
        FragColor = vec4(color * alpha, alpha);
        return;
    }

    FragColor = vec4(vColor.rgb * shape * soft * near * haze, 0.0);
}
