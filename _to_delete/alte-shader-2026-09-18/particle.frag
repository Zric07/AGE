#version 330 core
in vec2 vCorner;
in vec4 vColor;

out vec4 FragColor;

void main() {
    float radius = length(vCorner);

    if (radius > 1.0) {
        discard;
    }

    float soft = 1.0 - radius * radius;

    FragColor = vec4(vColor.rgb, vColor.a * soft);
}
