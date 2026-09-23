#version 330 core
in vec2 vUV;

uniform sampler2D uReflection;
uniform sampler2D uMirror;
uniform sampler2D uGloss;

out vec4 FragColor;

void main() {
    vec4 found = texture(uReflection, vUV);

    if (found.a <= 0.0005) {
        FragColor = vec4(0.0);
        return;
    }

    vec3 probe = texture(uMirror, vUV).rgb;
    vec3 gloss = texture(uGloss, vUV).rgb;
    FragColor = vec4(gloss * found.rgb - probe * found.a, 0.0);
}
