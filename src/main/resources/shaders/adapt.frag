#version 330 core
uniform sampler2D uLuminance;
uniform sampler2D uPrevious;
uniform float uLevel;
uniform float uDelta;
uniform float uBrighter;
uniform float uDarker;
uniform float uLowest;
uniform float uHighest;
uniform float uKey;
uniform int   uReset;

out vec4 FragColor;

void main() {
    vec2 sum = textureLod(uLuminance, vec2(0.5), uLevel).rg;
    float average = exp(sum.x / max(sum.y, 0.0001));
    float key = uKey * mix(0.3, 1.0, smoothstep(0.002, 0.08, average));
    float target = clamp(key / max(average, 0.0001), uLowest, uHighest);
    float before = texelFetch(uPrevious, ivec2(0), 0).r;

    if (uReset == 1 || !(before > 0.0) || isinf(before)) {
        FragColor = vec4(target, average, 0.0, 1.0);
        return;
    }

    float speed = target > before ? uDarker : uBrighter;
    float adapted = exp(mix(log(before), log(target), 1.0 - exp(-uDelta * speed)));
    FragColor = vec4(adapted, average, 0.0, 1.0);
}
