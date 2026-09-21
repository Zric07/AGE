#version 330 core
in vec2 vNdc;

uniform mat4 uInvViewProj;
uniform samplerCube uEnvMap;

out vec4 FragColor;

const float PI = 3.14159265359;

/* Diffuses Umgebungslicht: kosinusgewichtete Summe ueber die Halbkugel. */
void main() {
    vec4 far = uInvViewProj * vec4(vNdc, 1.0, 1.0);
    vec3 N = normalize(far.xyz / far.w);

    vec3 up = abs(N.y) < 0.999 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
    vec3 right = normalize(cross(up, N));
    up = normalize(cross(N, right));

    vec3 sum = vec3(0.0);
    float samples = 0.0;
    float step = 0.05;

    for (float phi = 0.0; phi < 2.0 * PI; phi += step * 4.0) {
        for (float theta = 0.0; theta < 0.5 * PI; theta += step) {
            vec3 dir = sin(theta) * cos(phi) * right
                     + sin(theta) * sin(phi) * up
                     + cos(theta) * N;

            sum += texture(uEnvMap, dir).rgb * cos(theta) * sin(theta);
            samples += 1.0;
        }
    }

    FragColor = vec4(PI * sum / samples, 1.0);
}
