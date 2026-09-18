#version 330 core
        in vec2 vNdc;

        uniform mat4 uInvViewProj;
        uniform samplerCube uEnvMap;

        out vec4 FragColor;

        const float PI = 3.14159265359;

        void main() {
            /* Blickrichtung dieses Pixels - dieselbe Rechnung wie im Himmel. */
            vec4 far = uInvViewProj * vec4(vNdc, 1.0, 1.0);
            vec3 N = normalize(far.xyz / far.w);

            /* Achsenkreuz auf der Flaeche, um die Halbkugel abzutasten. */
            vec3 up = abs(N.y) < 0.999 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
            vec3 right = normalize(cross(up, N));
            up = normalize(cross(N, right));

            /*
             * Diffuses Umgebungslicht ist die Summe allen Lichts, das aus
             * der oberen Halbkugel eintrifft - mit dem Kosinus gewichtet,
             * weil schraeg einfallendes Licht sich auf mehr Flaeche
             * verteilt. Genau das wird hier einmal ausgerechnet und
             * gespeichert, damit es zur Laufzeit ein einziger Lookup ist.
             */
            vec3 sum = vec3(0.0);
            float samples = 0.0;
            float step = 0.05;

            for (float phi = 0.0; phi < 2.0 * PI; phi += step * 4.0) {
                for (float theta = 0.0; theta < 0.5 * PI; theta += step) {
                    vec3 tangentDir = vec3(sin(theta) * cos(phi),
                                           sin(theta) * sin(phi),
                                           cos(theta));

                    vec3 dir = tangentDir.x * right
                             + tangentDir.y * up
                             + tangentDir.z * N;

                    sum += texture(uEnvMap, dir).rgb * cos(theta) * sin(theta);
                    samples += 1.0;
                }
            }

            FragColor = vec4(PI * sum / samples, 1.0);
        }
