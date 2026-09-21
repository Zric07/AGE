#version 330 core
in vec2 vUV;

uniform sampler2D uScene;
uniform sampler2D uBloom;
uniform float uExposure;
uniform float uBloomStrength;
uniform float uFrame;

out vec4 FragColor;

vec3 tonemap(vec3 c) {
    return clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0);
}

float noise(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

void main() {
    vec3 color = texture(uScene, vUV).rgb;

    if (any(isnan(color)) || any(isinf(color))) {
        color = vec3(0.0);
    }

    color += texture(uBloom, vUV).rgb * uBloomStrength;
    color = pow(tonemap(max(color, 0.0) * uExposure), vec3(1.0 / 2.2));
    color += (noise(gl_FragCoord.xy + uFrame * 5.588238) - 0.5) / 255.0;

    FragColor = vec4(color, 1.0);
}
