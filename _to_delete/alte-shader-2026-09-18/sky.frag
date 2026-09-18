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

        uniform float uAtmosphere;  /* 0 = Farbverlauf, 1 = Streuung */
        uniform float uTurbidity;   /* Dunst: 1 klar, 8 diesig */

        out vec4 FragColor;

        const float PI = 3.14159265359;

        /*
         * Einfache Streuung in der Luft. Rayleigh macht den Himmel blau
         * und den Sonnenuntergang rot, Mie den hellen Hof um die Sonne.
         * Die Luftsaeule waechst zum Horizont hin - darum wird es dort
         * heller und waermer, ohne dass man eine Farbe vorgeben muss.
         */
        vec3 scattering(vec3 dir, vec3 sun) {
            float cosTheta = dot(dir, sun);
            float up = max(dir.y, 0.0);

            float rayleighPhase = 3.0 / (16.0 * PI) * (1.0 + cosTheta * cosTheta);

            float g = 0.76;
            float miePhase = 3.0 / (8.0 * PI)
                           * ((1.0 - g * g) * (1.0 + cosTheta * cosTheta))
                           / ((2.0 + g * g) * pow(1.0 + g * g - 2.0 * g * cosTheta, 1.5));

            vec3 betaR = vec3(5.8, 13.5, 33.1) * 0.6;
            vec3 betaM = vec3(21.0) * 0.1 * uTurbidity;

            float airMass = 1.0 / (up + 0.15 * pow(max(0.03, up) + 0.03, -1.253));
            float sunHeight = max(sun.y, 0.0);
            float sunMass = 1.0 / (sunHeight + 0.15 * pow(max(0.03, sunHeight) + 0.03, -1.253));

            vec3 extinction = exp(-(betaR + betaM) * airMass * 0.06);
            vec3 sunTint = exp(-(betaR + betaM) * sunMass * 0.06);

            vec3 inScatter = (betaR * rayleighPhase + betaM * miePhase)
                           / (betaR + betaM)
                           * (vec3(1.0) - extinction);

            return inScatter * sunTint;
        }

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

            vec3 sun = normalize(uSunDir);

            if (uAtmosphere > 0.0) {
                vec3 air = scattering(dir, sun) * uSunColor;
                sky = mix(sky, air, clamp(uAtmosphere, 0.0, 1.0));
                ground = mix(ground, ground * (0.25 + 0.75 * air), clamp(uAtmosphere, 0.0, 1.0));
            }

            vec3 color = mix(ground, sky, smoothstep(-0.04, 0.04, dir.y));

            float cosAngle = dot(dir, sun);

            /* Sonnenscheibe mit weicher Kante. */
            float disc = smoothstep(uSunSize - 0.002, uSunSize + 0.002, cosAngle);

            /* Der Hof drumherum - Dunst streut das Licht in die Breite. */
            float halo = pow(max(cosAngle, 0.0), 250.0) * 0.6
                       + pow(max(cosAngle, 0.0), 8.0) * 0.05;

            /*
             * Sonnenscheibe und Hof haengen an uAtmosphere. Mit
             * atmosphere 0 bleibt der Hintergrund eine glatte Farbe -
             * ohne Verlauf, ohne Scheibe.
             */
            color += uSunColor * (disc * 30.0 + halo) * clamp(uAtmosphere, 0.0, 1.0);

            /* Ohne Post-Pass muss hier belichtet und umgesetzt werden. */
            if (uTonemap == 1) {
                vec3 c = color * uExposure;
                c = clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14),
                          0.0, 1.0);
                color = pow(c, vec3(1.0 / 2.2));
            }

            FragColor = vec4(color, 1.0);
        }
