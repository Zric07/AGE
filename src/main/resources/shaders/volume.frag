#version 330 core
uniform sampler2D uStaging;
uniform ivec3 uCount;
uniform int   uLayer;
uniform vec3  uFallback[4];

out vec4 FragColor;

vec4 probe(ivec3 at, int block) {
    int index = (at.z * uCount.y + at.y) * uCount.x + at.x;
    return texelFetch(uStaging, ivec2((index % 64) * 4 + block, index / 64), 0);
}

bool valid(ivec3 at) {
    return probe(at, 0).a < 0.25;
}

void main() {
    int x = int(gl_FragCoord.x);
    int block = x / uCount.x;
    ivec3 at = ivec3(x % uCount.x, int(gl_FragCoord.y), uLayer);

    if (valid(at)) {
        FragColor = vec4(probe(at, block).rgb, 1.0);
        return;
    }

    vec3 sum = vec3(0.0);
    float count = 0.0;

    for (int dz = -1; dz <= 1; dz++) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                ivec3 other = at + ivec3(dx, dy, dz);

                if (any(lessThan(other, ivec3(0))) || any(greaterThanEqual(other, uCount)) || !valid(other)) {
                    continue;
                }
                sum += probe(other, block).rgb;
                count += 1.0;
            }
        }
    }

    FragColor = vec4(count > 0.0 ? sum / count : uFallback[block], 1.0);
}
