#version 330 core
in vec2 vUV;

uniform sampler2D uScene;
uniform sampler2D uBloom;
uniform sampler2D uDepth;

uniform float uExposure;
uniform float uBloomStrength;

uniform float uNear;
uniform float uFar;
uniform float uFocusDistance;
uniform float uFocusRange;
uniform float uBokeh;

out vec4 FragColor;

const vec2 POISSON[8] = vec2[](
    vec2( 0.000,  0.000), vec2( 0.707,  0.707),
    vec2(-0.707,  0.707), vec2(-0.707, -0.707),
    vec2( 0.707, -0.707), vec2( 1.000,  0.000),
    vec2(-1.000,  0.000), vec2( 0.000,  1.000)
);

vec3 tonemap(vec3 c) {
    return clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0);
}

float linearDepth(vec2 uv) {
    float d = texture(uDepth, uv).r * 2.0 - 1.0;

    return (2.0 * uNear * uFar) / (uFar + uNear - d * (uFar - uNear));
}

void main() {
    float depth = linearDepth(vUV);
    float coc = clamp(abs(depth - uFocusDistance) / max(uFocusRange, 0.001), 0.0, 1.0) * uBokeh;

    vec3 color;

    if (coc < 0.0008) {
        color = texture(uScene, vUV).rgb;
    } else {
        color = vec3(0.0);

        for (int i = 0; i < 8; i++) {
            color += texture(uScene, vUV + POISSON[i] * coc).rgb;
        }
        color /= 8.0;
    }

    color += texture(uBloom, vUV).rgb * uBloomStrength;
    color = tonemap(color * uExposure);

    FragColor = vec4(pow(color, vec3(1.0 / 2.2)), 1.0);
}
