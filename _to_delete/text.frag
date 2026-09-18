#version 330 core
in vec2 vUV;
in vec4 vColor;

uniform sampler2D uAtlas;

out vec4 FragColor;

void main() {
    float mask = texture(uAtlas, vUV).r;

    if (mask < 0.02) {
        discard;
    }

    FragColor = vec4(vColor.rgb, vColor.a * mask);
}
