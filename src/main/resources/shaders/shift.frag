#version 330 core
uniform sampler2D uStaging;
uniform ivec3 uCount;
uniform ivec3 uShift;

out vec4 FragColor;

void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    int index = p.y * 64 + p.x / 4;
    int block = p.x % 4;
    int total = uCount.x * uCount.y * uCount.z;

    if (index >= total) {
        FragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    ivec3 at = ivec3(index % uCount.x, (index / uCount.x) % uCount.y, index / (uCount.x * uCount.y));
    ivec3 from = at + uShift;

    if (any(lessThan(from, ivec3(0))) || any(greaterThanEqual(from, uCount))) {
        FragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    int source = (from.z * uCount.y + from.y) * uCount.x + from.x;
    FragColor = texelFetch(uStaging, ivec2((source % 64) * 4 + block, source / 64), 0);
}
