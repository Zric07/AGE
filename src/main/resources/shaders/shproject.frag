#version 330 core
uniform samplerCube uCube;
uniform int uSize;

out vec4 FragColor;

vec3 direction(int face, float s, float t) {
    if (face == 0) return vec3(1.0, -t, -s);
    if (face == 1) return vec3(-1.0, -t, s);
    if (face == 2) return vec3(s, 1.0, t);
    if (face == 3) return vec3(s, -1.0, -t);
    if (face == 4) return vec3(s, -t, 1.0);
    return vec3(-s, -t, -1.0);
}

void main() {
    int block = int(gl_FragCoord.x) % 4;
    vec3 sum = vec3(0.0);
    float weight = 0.0;
    float back = 0.0;

    for (int face = 0; face < 6; face++) {
        for (int y = 0; y < uSize; y++) {
            for (int x = 0; x < uSize; x++) {
                float s = (float(x) + 0.5) / float(uSize) * 2.0 - 1.0;
                float t = (float(y) + 0.5) / float(uSize) * 2.0 - 1.0;
                float tmp = 1.0 + s * s + t * t;
                float solid = 4.0 / (tmp * sqrt(tmp) * float(uSize * uSize));
                vec3 dir = normalize(direction(face, s, t));
                vec4 texel = texture(uCube, dir);
                float basis = block == 0 ? 0.0795775 : 0.1591549 * dir[block - 1];

                sum += texel.rgb * basis * solid;
                weight += solid;
                back += (1.0 - texel.a) * solid;
            }
        }
    }

    FragColor = vec4(sum * (12.5663706 / weight), block == 0 ? back / weight : 1.0);
}
