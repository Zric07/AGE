#version 330 core
in vec2 vUV;

uniform sampler2D uSource;

out vec4 FragColor;

void main() {
    vec3 c = texture(uSource, vUV).rgb;
    float lum = dot(max(c, vec3(0.0)), vec3(0.2126, 0.7152, 0.0722));
    vec2 d = vUV - 0.5;
    float weight = 1.0 - 0.75 * clamp(dot(d, d) * 3.0, 0.0, 1.0);
    float value = (any(isnan(c)) || any(isinf(c))) ? 0.0 : log(clamp(lum, 0.0001, 10000.0));
    FragColor = vec4(value * weight, weight, 0.0, 1.0);
}
