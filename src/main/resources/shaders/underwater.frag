#version 330 core
in vec2 vUV;

uniform sampler2D uSource;
uniform sampler2D uDepth;
uniform mat4  uInvProj;
uniform vec3  uColor;
uniform vec3  uAmbient;
uniform float uClarity;
uniform float uDepthBelow;
uniform float uTime;

out vec4 FragColor;

void main() {
    vec2 wobble = vec2(sin(vUV.y * 40.0 + uTime * 2.0), cos(vUV.x * 35.0 + uTime * 1.7)) * 0.0025;
    vec2 uv = clamp(vUV + wobble, vec2(0.001), vec2(0.999));
    vec3 color = texture(uSource, uv).rgb;
    float raw = texture(uDepth, uv).r;
    vec4 view = uInvProj * vec4(uv * 2.0 - 1.0, raw * 2.0 - 1.0, 1.0);
    float distance = raw >= 0.9999 ? 60.0 : length(view.xyz / view.w);

    vec3 absorb = vec3(0.45, 0.09, 0.06) * (6.0 / uClarity);
    vec3 through = exp(-absorb * distance);
    vec3 dim = exp(-absorb * uDepthBelow * 0.5);
    vec3 scatter = uColor * uAmbient * 1.2 * dim;

    FragColor = vec4(color * through + scatter * (1.0 - through), 1.0);
}
