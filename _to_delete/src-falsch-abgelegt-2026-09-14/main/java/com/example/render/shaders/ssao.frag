#version 330 core
        in vec2 vUV;

        uniform sampler2D uDepth;
        uniform mat4 uProj;
        uniform mat4 uInvProj;
        uniform vec2 uTexel;

        uniform vec3  uKernel[16];
        uniform float uRadius;
        uniform float uBias;
        uniform float uStrength;

        out vec4 FragColor;

        float depthAt(vec2 uv) {
            return textureLod(uDepth, clamp(uv, vec2(0.0), vec2(1.0)), 0.0).r;
        }

        /* Vom Tiefenwert zurueck auf den Punkt im Blickraum. */
        vec3 viewPosition(vec2 uv, float d) {
            vec4 clip = vec4(uv * 2.0 - 1.0, d * 2.0 - 1.0, 1.0);
            vec4 view = uInvProj * clip;

            return view.xyz / view.w;
        }

        /*
         * Die Normale aus der Tiefe ableiten, statt sie zu speichern.
         * Von den beiden Nachbarn links und rechts zaehlt nur der, dessen
         * Tiefe naeher am Mittelpunkt liegt - genauso oben und unten.
         * Eine einfache Ableitung greift an einer Silhouette ueber die
         * Kante hinweg und liefert dort eine erfundene Normale; davon
         * entstanden die dunklen Flecken an den Raendern der Objekte.
         */
        vec3 normalAt(vec2 uv, vec3 centre, float d) {
            vec2 stepX = vec2(uTexel.x, 0.0);
            vec2 stepY = vec2(0.0, uTexel.y);

            float dl = depthAt(uv - stepX);
            float dr = depthAt(uv + stepX);
            float dd = depthAt(uv - stepY);
            float du = depthAt(uv + stepY);

            vec3 horizontal = abs(dr - d) < abs(dl - d)
                    ? viewPosition(uv + stepX, dr) - centre
                    : centre - viewPosition(uv - stepX, dl);

            vec3 vertical = abs(du - d) < abs(dd - d)
                    ? viewPosition(uv + stepY, du) - centre
                    : centre - viewPosition(uv - stepY, dd);

            vec3 N = cross(horizontal, vertical);
            float length2 = dot(N, N);

            if (length2 < 1e-12) {
                return normalize(-centre);
            }

            N = N * inversesqrt(length2);

            return dot(N, normalize(-centre)) < 0.0 ? -N : N;
        }

        void main() {
            float d = depthAt(vUV);

            /* Nichts gezeichnet: die ferne Ebene bleibt unverdeckt. */
            if (d >= 0.9999) {
                FragColor = vec4(1.0);
                return;
            }

            vec3 pos = viewPosition(vUV, d);
            vec3 N = normalAt(vUV, pos, d);

            /* Zufaellig gedrehtes Achsenkreuz - bricht das Abtastmuster auf. */
            float angle = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233)))
                                * 43758.5453) * 6.2831853;
            vec3 randomVec = vec3(cos(angle), sin(angle), 0.0);

            vec3 T = normalize(randomVec - N * dot(randomVec, N));
            vec3 B = cross(N, T);
            mat3 TBN = mat3(T, B, N);

            float occlusion = 0.0;

            for (int i = 0; i < 16; i++) {
                /*
                 * Punkt in der Halbkugel ueber der Flaeche. Liegt an dieser
                 * Stelle etwas naeher an der Kamera als der Punkt selbst,
                 * ist er von dort verdeckt.
                 */
                vec3 samplePos = pos + TBN * uKernel[i] * uRadius;

                vec4 projected = uProj * vec4(samplePos, 1.0);

                if (projected.w <= 0.0) {
                    continue;
                }

                vec2 uv = (projected.xy / projected.w) * 0.5 + 0.5;

                if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
                    continue;
                }

                float sceneDepth = depthAt(uv);

                /* Der Himmel verdeckt nichts. */
                if (sceneDepth >= 0.9999) {
                    continue;
                }

                float sceneZ = viewPosition(uv, sceneDepth).z;

                /*
                 * Nur Nachbarn in Reichweite zaehlen. Ohne diese Pruefung
                 * dunkeln weit entfernte Vordergrundobjekte den Hintergrund
                 * ab und es entstehen dunkle Saeume.
                 */
                float gap = abs(pos.z - sceneZ);
                float range = 1.0 - smoothstep(uRadius, uRadius * 2.0, gap);

                occlusion += (sceneZ >= samplePos.z + uBias ? 1.0 : 0.0) * range;
            }

            /*
             * In der Ferne wird die Verdeckung ausgeblendet. Dort deckt
             * ein Bildpunkt so viel Welt ab, dass die Schaetzung nur noch
             * Rauschen waere.
             */
            float fade = 1.0 - smoothstep(18.0, 30.0, -pos.z);

            occlusion = 1.0 - (occlusion / 16.0) * uStrength * fade;

            FragColor = vec4(clamp(occlusion, 0.0, 1.0));
        }
