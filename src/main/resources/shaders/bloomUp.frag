#version 330 core
in vec2 vUV;

uniform sampler2D uSource;
uniform vec2 uTexel;

out vec4 FragColor;

void main() {
    vec3 c = texture(uSource, vUV).rgb * 4.0;

    c += texture(uSource, vUV + uTexel * vec2(-1.0,  0.0)).rgb * 2.0;
    c += texture(uSource, vUV + uTexel * vec2( 1.0,  0.0)).rgb * 2.0;
    c += texture(uSource, vUV + uTexel * vec2( 0.0, -1.0)).rgb * 2.0;
    c += texture(uSource, vUV + uTexel * vec2( 0.0,  1.0)).rgb * 2.0;
    c += texture(uSource, vUV + uTexel * vec2(-1.0, -1.0)).rgb;
    c += texture(uSource, vUV + uTexel * vec2( 1.0, -1.0)).rgb;
    c += texture(uSource, vUV + uTexel * vec2(-1.0,  1.0)).rgb;
    c += texture(uSource, vUV + uTexel * vec2( 1.0,  1.0)).rgb;

    FragColor = vec4(c / 16.0, 1.0);
}
