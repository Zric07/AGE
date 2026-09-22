#version 330 core
in vec4 vNow;
in vec4 vBefore;

out vec2 Velocity;

void main() {
    Velocity = (vNow.xy / vNow.w - vBefore.xy / vBefore.w) * 0.5;
}
