#version 330 core
in vec3 vNormal;
in vec2 vUV;

uniform vec3 uColor;
uniform vec3 uGlow;
uniform float uRough;
uniform float uMetal;
uniform int uTextured;
uniform sampler2D uAlbedo;
uniform vec3 uView;

out vec4 FragColor;

void main() {
    vec3 n = normalize(vNormal);

    if (!gl_FrontFacing) {
        n = -n;
    }

    vec3 base = uColor;

    if (uTextured == 1) {
        vec4 texel = texture(uAlbedo, vUV);

        if (texel.a < 0.3) {
            discard;
        }
        base *= texel.rgb;
    }

    vec3 key = normalize(vec3(0.5, 0.8, 0.35));
    vec3 fill = normalize(vec3(-0.6, 0.2, -0.4));
    float diffuse = max(dot(n, key), 0.0) * 0.85 + max(dot(n, fill), 0.0) * 0.25 + 0.28 + 0.12 * n.y;
    vec3 mid = normalize(key + uView);
    float shine = pow(max(dot(n, mid), 0.0), mix(90.0, 4.0, uRough)) * (1.0 - uRough) * 0.6;
    vec3 tint = mix(vec3(1.0), base, uMetal);
    vec3 color = base * diffuse * (1.0 - uMetal * 0.6) + tint * shine + uGlow;
    FragColor = vec4(color, 1.0);
}
