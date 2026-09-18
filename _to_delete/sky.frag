#version 330 core
        in vec2 vNdc;

        uniform mat4 uInvViewProj;
        uniform vec3 uViewPos;

        uniform vec3 uSkyColor;     /* am Horizont */
        uniform vec3 uZenithColor;  /* direkt ueber Kopf */
        uniform vec3 uGroundColor;

        uniform vec3  uSunDir;      /* Richtung ZUR Sonne */
        uniform vec3  uSunColor;
        uniform float uSunSize;     /* Kosinus des Winkelradius */

        uniform int   uTonemap;     /* 1, wenn kein Post-Pass folgt */
        uniform float uExposure;

        out vec4 FragColor;

        void main() {
            /*
             * Aus dem Bildschirmpunkt zurueck in die Welt rechnen: der
             * Punkt auf der fernen Ebene minus Kameraposition ergibt den
             * Blickstrahl fuer genau dieses Pixel.
             */
            vec4 far = uInvViewProj * vec4(vNdc, 1.0, 1.0);
            vec3 dir = normalize(far.xyz / far.w - uViewPos);

            vec3 horizon = pow(uSkyColor, vec3(2.2));
            vec3 zenith  = pow(uZenithColor, vec3(2.2));
            vec3 ground  = pow(uGroundColor, vec3(2.2));

            /*
             * Der Himmel ist oben dunkler und am Horizont heller - genau
             * andersherum, als man erwartet. Der flache Exponent haelt den
             * Uebergang breit statt ihn als Ring sichtbar zu machen.
             */
            vec3 sky = mix(horizon, zenith, pow(clamp(dir.y, 0.0, 1.0), 0.55));
            vec3 color = mix(ground, sky, smoothstep(-0.04, 0.04, dir.y));

            float cosAngle = dot(dir, normalize(uSunDir));

            /* Sonnenscheibe mit weicher Kante. */
            float disc = smoothstep(uSunSize - 0.002, uSunSize + 0.002, cosAngle);

            /* Der Hof drumherum - Dunst streut das Licht in die Breite. */
            float halo = pow(max(cosAngle, 0.0), 250.0) * 0.6
                       + pow(max(cosAngle, 0.0), 8.0) * 0.05;

            color += uSunColor * (disc * 30.0 + halo);

            /* Ohne Post-Pass muss hier belichtet und umgesetzt werden. */
            if (uTonemap == 1) {
                vec3 c = color * uExposure;
                c = clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14),
                          0.0, 1.0);
                color = pow(c, vec3(1.0 / 2.2));
            }

            FragColor = vec4(color, 1.0);
        }
