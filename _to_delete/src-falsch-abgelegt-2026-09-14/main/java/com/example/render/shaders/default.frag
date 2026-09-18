#version 330 core
        in vec3 vWorldPos;
        in vec3 vNormal;
        in vec2 vUV;
        in mat3 vTBN;
        in vec4 vLightSpacePos;

        /* --- Texturen -------------------------------------------------- */
        uniform sampler2D uAlbedoMap;
        uniform sampler2D uNormalMap;
        uniform sampler2D uRoughnessMap;
        uniform sampler2D uAOMap;
        uniform sampler2D uShadowMap;
        uniform sampler2D uShadowMap1;
        uniform sampler2D uShadowMap2;

        uniform float uUvScale;

        /* --- Material -------------------------------------------------- */
        uniform vec3  uAlbedo;
        uniform float uMetallic;
        uniform float uRoughness;
        uniform float uNormalStrength;
        uniform float uSpecular;
        uniform float uDetail;
        uniform float uDetailTiles;
        uniform vec3  uEmissive;
        uniform float uAlpha;

        /* --- Sonne ----------------------------------------------------- */
        uniform vec3  uLightDir;
        uniform vec3  uLightColor;
        uniform float uSunAngularRadius;
        uniform vec3  uViewPos;

        /* --- Punktlichter ---------------------------------------------- */
        #define MAX_POINT_LIGHTS 4
        uniform int   uPointCount;
        uniform vec3  uPointPos[MAX_POINT_LIGHTS];
        uniform vec3  uPointColor[MAX_POINT_LIGHTS];
        uniform float uPointRange[MAX_POINT_LIGHTS];

        /* Die ersten uPointShadowCount Lichter werfen Schatten. */
        uniform samplerCube uPointShadow;
        uniform samplerCube uPointShadow1;
        uniform samplerCube uPointShadow2;
        uniform float uPointShadowFar;
        uniform int   uPointShadowCount;

        /* --- Umgebungslicht (IBL) -------------------------------------- */
        uniform samplerCube uIrradiance;
        uniform samplerCube uPrefilter;
        uniform sampler2D   uBrdfLut;
        uniform float uPrefilterMaxLod;
        uniform float uAmbientStrength;

        uniform int   uProbeBox;
        uniform vec3  uProbeMin;
        uniform vec3  uProbeMax;
        uniform vec3  uProbePos;
        uniform float uReflection;

        /* --- Klarlack --------------------------------------------------- */
        uniform float uClearcoat;
        uniform float uClearcoatRoughness;

        /* --- Glas ------------------------------------------------------- */
        uniform sampler2D uSceneColor;
        uniform int   uRefract;
        uniform float uIor;
        uniform float uThickness;
        uniform vec3  uAbsorption;

        /* --- Verdeckung im Bildraum ------------------------------------ */
        uniform sampler2D uSSAO;
        uniform vec2  uScreenSize;
        uniform int   uUseSSAO;

        /* --- Schatten -------------------------------------------------- */
        uniform int   uUseShadow;
        uniform float uShadowDepthRange;
        uniform float uShadowWorldSpan;

        uniform int   uCascadeCount;
        uniform mat4  uCascadeMatrix[3];
        uniform float uCascadeEnd[3];
        uniform float uCascadeSpan[3];
        uniform float uNormalOffsetFrag;

        /* --- Ausgabe ---------------------------------------------------- */
        uniform int   uTonemap;
        uniform float uExposure;

        out vec4 FragColor;

        const float PI = 3.14159265359;

        const vec2 POISSON[16] = vec2[](
            vec2(-0.942016, -0.399062), vec2( 0.945586, -0.768907),
            vec2(-0.094184, -0.929389), vec2( 0.344959,  0.293878),
            vec2(-0.915886,  0.457714), vec2(-0.815442, -0.879125),
            vec2(-0.382775,  0.276768), vec2( 0.974844,  0.756484),
            vec2( 0.443233, -0.975116), vec2( 0.537430, -0.473734),
            vec2(-0.264969, -0.418930), vec2( 0.791975,  0.190902),
            vec2(-0.241888,  0.997065), vec2(-0.814100,  0.914376),
            vec2( 0.199841,  0.786414), vec2( 0.143832, -0.141008)
        );

        /* ---------------------------------------------------------------- */
        /* Mikrofacetten-Modell                                             */
        /* ---------------------------------------------------------------- */

        float distributionGGX(vec3 N, vec3 H, float roughness) {
            float a  = roughness * roughness;
            float a2 = a * a;
            float ndoth = max(dot(N, H), 0.0);
            float d = ndoth * ndoth * (a2 - 1.0) + 1.0;

            return a2 / (PI * d * d + 0.0001);
        }

        float geometrySmith(vec3 N, vec3 V, vec3 L, float roughness) {
            float k = (roughness + 1.0) * (roughness + 1.0) / 8.0;
            float ndotv = max(dot(N, V), 0.0);
            float ndotl = max(dot(N, L), 0.0);

            float gv = ndotv / (ndotv * (1.0 - k) + k);
            float gl = ndotl / (ndotl * (1.0 - k) + k);

            return gv * gl;
        }

        vec3 fresnelSchlick(float cosTheta, vec3 F0) {
            return F0 + (1.0 - F0) * pow(1.0 - cosTheta, 5.0);
        }

        vec3 fresnelRoughness(float cosTheta, vec3 F0, float roughness) {
            vec3 maxF = max(vec3(1.0 - roughness), F0);
            return F0 + (maxF - F0) * pow(1.0 - cosTheta, 5.0);
        }

        /*
         * Wie viel Licht aus Richtung L zur Kamera zurueckkommt.
         * Ohne die Lichtfarbe - die kommt beim Aufrufer dazu, damit
         * Sonne und Punktlichter dieselbe Rechnung teilen.
         *
         * energy gleicht nur den Glanzanteil aus. Frueher lag dieser
         * Faktor auf dem ganzen Ergebnis und hat auch die matte Farbe
         * mit aufgehellt - davon sah alles aus wie lackiert.
         */
        vec3 shade(vec3 N, vec3 V, vec3 L, vec3 albedo, vec3 F0,
                   float roughness, float metallic, vec3 energy) {
            vec3 H = normalize(L + V);

            float ndotv = max(dot(N, V), 0.0001);
            float ndotl = max(dot(N, L), 0.0);

            float D = distributionGGX(N, H, roughness);
            float G = geometrySmith(N, V, L, roughness);
            vec3  F = fresnelSchlick(max(dot(H, V), 0.0), F0);

            vec3 specular = (D * G * F) / (4.0 * ndotv * ndotl + 0.0001) * energy;
            vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);

            return (kD * albedo / PI + specular) * ndotl;
        }

        /* ---------------------------------------------------------------- */
        /* Schatten mit weicher, abstandsabhaengiger Kante (PCSS)           */
        /* ---------------------------------------------------------------- */

        float cascadeDepth(int level, vec2 uv) {
            if (level == 0) return texture(uShadowMap,  uv).r;
            if (level == 1) return texture(uShadowMap1, uv).r;
            return texture(uShadowMap2, uv).r;
        }

        float findBlocker(int level, vec2 uv, float receiver, float radius, float bias) {
            float sum = 0.0;
            int count = 0;

            for (int i = 0; i < 16; i++) {
                float d = cascadeDepth(level, uv + POISSON[i] * radius);

                if (d < receiver - bias) {
                    sum += d;
                    count++;
                }
            }

            return (count == 0) ? -1.0 : sum / float(count);
        }

        int cascadeFor(float viewDistance) {
            for (int i = 0; i < 3; i++) {
                if (i < uCascadeCount - 1 && viewDistance < uCascadeEnd[i]) {
                    return i;
                }
            }
            return uCascadeCount - 1;
        }

        float shadowFactor(float ndotl) {
            if (uUseShadow == 0) {
                return 1.0;
            }

            int level = 0;
            float span = uShadowWorldSpan;
            vec4 lightPos = vLightSpacePos;

            if (uCascadeCount > 1) {
                level = cascadeFor(length(uViewPos - vWorldPos));
                span = uCascadeSpan[level];
                lightPos = uCascadeMatrix[level]
                         * vec4(vWorldPos + normalize(vNormal) * uNormalOffsetFrag, 1.0);
            }

            vec3 proj = lightPos.xyz / lightPos.w;
            proj = proj * 0.5 + 0.5;

            if (proj.z > 1.0 ||
                proj.x < 0.0 || proj.x > 1.0 ||
                proj.y < 0.0 || proj.y > 1.0) {
                return 1.0;
            }

            vec2 texel = 1.0 / vec2(textureSize(uShadowMap, 0));
            float bias = max(0.0015 * (1.0 - ndotl), 0.0003);

            float sunUV = tan(uSunAngularRadius) * uShadowDepthRange / span;
            float searchRadius = max(sunUV, texel.x * 2.0);

            float blocker = findBlocker(level, proj.xy, proj.z, searchRadius, bias);

            if (blocker < 0.0) {
                return 1.0;
            }

            float distance = (proj.z - blocker) * uShadowDepthRange;
            float radius = distance * tan(uSunAngularRadius) / span;

            radius = clamp(radius, texel.x, 0.02);

            float lit = 0.0;

            for (int i = 0; i < 16; i++) {
                float d = cascadeDepth(level, proj.xy + POISSON[i] * radius);
                lit += (proj.z - bias > d) ? 0.0 : 1.0;
            }

            return lit / 16.0;
        }

        /*
         * Schatten eines Punktlichts.
         * In der Wuerfeltextur steht die Entfernung zum naechsten
         * Hindernis in jeder Richtung. Ist das Fragment weiter weg als
         * dieser Wert, liegt etwas dazwischen.
         *
         * Gegen die schwarzen Sprenkel (Schattenakne) helfen drei Dinge:
         * die Abfrage startet ein Stueck entlang der Normale, der
         * Sicherheitsabstand waechst mit der Entfernung, und acht statt
         * vier Abtastungen glaetten die Kante.
         */
        const vec3 CUBE_TAPS[8] = vec3[](
            vec3( 1.0,  1.0,  1.0), vec3(-1.0, -1.0, -1.0),
            vec3(-1.0, -1.0,  1.0), vec3( 1.0,  1.0, -1.0),
            vec3(-1.0,  1.0, -1.0), vec3( 1.0, -1.0,  1.0),
            vec3( 1.0, -1.0, -1.0), vec3(-1.0,  1.0,  1.0)
        );

        float cubeDepth(int which, vec3 dir) {
            if (which == 0) return texture(uPointShadow,  dir).r;
            if (which == 1) return texture(uPointShadow1, dir).r;
            return texture(uPointShadow2, dir).r;
        }

        float pointShadowFactor(int which, vec3 fragPos, vec3 lightPos, vec3 N) {
            vec3 toFrag = fragPos - lightPos;
            float dist = length(toFrag);

            /* Ausserhalb der Reichweite gibt es nichts zu verschatten. */
            if (dist >= uPointShadowFar) {
                return 1.0;
            }

            vec3 lookup = fragPos + N * 0.06 - lightPos;
            float current = length(lookup) / uPointShadowFar;

            float bias = 0.010 + 0.030 * (dist / uPointShadowFar);
            float radius = 0.02 + dist * 0.015;
            float lit = 0.0;

            for (int i = 0; i < 8; i++) {
                float closest = cubeDepth(which, lookup + CUBE_TAPS[i] * radius);
                lit += (current - bias > closest) ? 0.0 : 1.0;
            }

            return lit * 0.125;
        }

        /* ---------------------------------------------------------------- */

        /*
         * Mehrfachstreuung. Das Split-Sum-Modell verliert Licht, weil es
         * nur eine Spiegelung je Mikrofacette zaehlt. Rauhe Metalle sehen
         * dadurch stumpf aus. Der Faktor gibt das fehlende Licht zurueck -
         * begrenzt, damit eine Nachschlagetabelle nahe null nicht ganze
         * Flaechen ueberstrahlt.
         */
        vec3 multiScatter(vec3 F0, vec2 ab) {
            float energy = clamp(ab.x + ab.y, 0.05, 1.0);
            return vec3(1.0) + F0 * min((1.0 - energy) / energy, 1.5);
        }

        vec3 tonemap(vec3 c) {
            return clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14),
                         0.0, 1.0);
        }

        void main() {
            vec2 uv = vUV * uUvScale;

            /* --- Material aus den Texturen ---------------------------- */
            vec3 albedo = texture(uAlbedoMap, uv).rgb * pow(uAlbedo, vec3(2.2));
            float roughness = texture(uRoughnessMap, uv).r * uRoughness;
            float ao = texture(uAOMap, uv).r;

            vec3 nMap = texture(uNormalMap, uv).rgb * 2.0 - 1.0;
            nMap.xy *= uNormalStrength;

            /*
             * Feinnormale. Dieselbe Karte ein zweites Mal, viel enger
             * gekachelt: aus der Naehe bleibt die Oberflaeche dadurch
             * rau, statt zu einer glatten Flaeche zu verschmieren.
             */
            if (uDetail > 0.0) {
                vec3 fine = texture(uNormalMap, uv * uDetailTiles).rgb * 2.0 - 1.0;
                nMap.xy += fine.xy * uDetail;
            }

            vec3 G = normalize(vNormal);
            vec3 N = normalize(vTBN * normalize(nMap));
            vec3 V = normalize(uViewPos - vWorldPos);
            vec3 L = normalize(uLightDir);

            /* Specular-Aliasing daempfen. */
            vec3 dNdx = dFdx(N);
            vec3 dNdy = dFdy(N);
            float variance = 0.25 * (dot(dNdx, dNdx) + dot(dNdy, dNdy));

            roughness = clamp(roughness + min(2.0 * variance, 0.18), 0.045, 1.0);

            float ndotv = max(dot(N, V), 0.0001);
            vec3 R = reflect(-V, N);

            /*
             * Wie stark ein Nichtmetall ueberhaupt spiegelt. 0.5 ergibt
             * die ueblichen 4 Prozent; Putz und Stoff liegen darunter,
             * Lack und Glas darueber. Ohne das glaenzt alles gleich.
             */
            float reflectance = 0.16 * uSpecular * uSpecular;
            vec3 F0 = mix(vec3(reflectance), albedo, uMetallic);

            /* Split-Sum: die Tabelle liefert Skalierung und Versatz. */
            vec2 ab = texture(uBrdfLut, vec2(ndotv, roughness)).rg;
            vec3 scatter = multiScatter(F0, ab);

            /* --- Sonne als Flaechenlicht ------------------------------ */
            float cosLR = clamp(dot(L, R), -1.0, 1.0);
            vec3 tangentDir = R - L * cosLR;
            float tangentLen = length(tangentDir);

            vec3 Lrep = L;

            if (tangentLen > 0.0001) {
                float swing = min(acos(cosLR), uSunAngularRadius);
                Lrep = normalize(L * cos(swing) + (tangentDir / tangentLen) * sin(swing));
            }

            float widened = clamp(roughness + uSunAngularRadius * 0.5, 0.0, 1.0);
            float normalisation = (roughness / widened) * (roughness / widened);

            float ndotl = max(dot(N, L), 0.0);
            float shadow = shadowFactor(ndotl);

            vec3 direct = shade(N, V, Lrep, albedo, F0, roughness, uMetallic, scatter)
                          * normalisation * uLightColor * shadow;

            /* --- Punktlichter ----------------------------------------- */
            for (int i = 0; i < uPointCount && i < MAX_POINT_LIGHTS; i++) {
                vec3 toLight = uPointPos[i] - vWorldPos;
                float dist = length(toLight);

                /*
                 * Quadratische Abnahme wie in der Realitaet, dazu ein
                 * weiches Auslaufen an der Reichweite. Ohne das Auslaufen
                 * bricht ein Lichtkegel an seinem Rand sichtbar ab.
                 */
                float attenuation = 1.0 / (1.0 + dist * dist);
                float cutoff = clamp(1.0 - dist / max(uPointRange[i], 0.001), 0.0, 1.0);

                attenuation *= cutoff * cutoff;

                if (attenuation > 0.0001) {
                    float blocked = (i < uPointShadowCount)
                                  ? pointShadowFactor(i, vWorldPos, uPointPos[i], G)
                                  : 1.0;

                    direct += shade(N, V, toLight / dist, albedo, F0,
                                    roughness, uMetallic, scatter)
                              * uPointColor[i] * attenuation * blocked;
                }
            }

            /* --- Umgebungslicht aus der Umgebungskarte ---------------- */
            /*
             * Statt eines geratenen Farbverlaufs stehen hier die beiden
             * vorberechneten Karten: eine fuer diffuses Licht, eine fuer
             * die Spiegelung. Die Rauheit waehlt die Mip-Stufe - glatt
             * liest scharf, rau liest verwaschen.
             */
            vec3 irradiance = texture(uIrradiance, N).rgb * uAmbientStrength;
            vec3 probeDir = R;

            if (uProbeBox == 1) {
                vec3 safeR;
                safeR.x = abs(R.x) < 0.0001 ? 0.0001 : R.x;
                safeR.y = abs(R.y) < 0.0001 ? 0.0001 : R.y;
                safeR.z = abs(R.z) < 0.0001 ? 0.0001 : R.z;

                vec3 toMax = (uProbeMax - vWorldPos) / safeR;
                vec3 toMin = (uProbeMin - vWorldPos) / safeR;
                vec3 furthest = max(toMax, toMin);
                float reach = min(min(furthest.x, furthest.y), furthest.z);

                probeDir = (vWorldPos + R * reach) - uProbePos;
            }

            float reflectionLod = roughness * (2.0 - roughness) * uPrefilterMaxLod;

            vec3 reflection = textureLod(uPrefilter, probeDir, reflectionLod).rgb
                              * uAmbientStrength * uReflection;

            /*
             * Blickt der gespiegelte Strahl in die Flaeche hinein, kann
             * dort nichts herkommen. Ohne diese Bremse legt sich die
             * Umgebungskarte wie ein glaenzender Mantel um jede Kante.
             */
            float horizon = clamp(1.0 + dot(R, G), 0.0, 1.0);

            reflection *= horizon * horizon;

            vec3 Fa  = fresnelRoughness(ndotv, F0, roughness);
            vec3 kDa = (vec3(1.0) - Fa) * (1.0 - uMetallic);

            /* Verdeckung: aus der Textur und aus dem Bildraum. */
            float occlusion = ao;

            if (uUseSSAO == 1) {
                occlusion *= texture(uSSAO, gl_FragCoord.xy / uScreenSize).r;
            }

            /*
             * Eine raue Flaeche in einer Ecke spiegelt weniger als eine
             * freistehende. specOcclusion schaetzt das aus der Verdeckung.
             */
            float specOcclusion = clamp(pow(ndotv + occlusion,
                                            exp2(-16.0 * roughness - 1.0)) - 1.0 + occlusion,
                                        0.0, 1.0);

            vec3 ambient = kDa * albedo * irradiance * occlusion
                         + reflection * (Fa * ab.x + ab.y) * scatter * specOcclusion;

            /* --- zusammensetzen --------------------------------------- */
            vec3 color = ambient + direct + uEmissive;

            /* --- Klarlack --------------------------------------------- */
            /*
             * Eine duenne, klare Schicht ueber dem Material - Autolack,
             * lackiertes Holz. Sie spiegelt entlang der glatten
             * Geometrienormale und schluckt einen Teil des Lichts
             * darunter. Der Fresnel-Anteil wird mit uClearcoat gewichtet,
             * damit eine schwache Schicht auch am Rand schwach bleibt.
             */
            if (uClearcoat > 0.0) {
                float ccRough = clamp(uClearcoatRoughness, 0.03, 1.0);
                vec3 ccF0 = vec3(0.04);

                vec3 ccDirect = shade(G, V, Lrep, vec3(0.0), ccF0, ccRough, 1.0, vec3(1.0))
                                * uLightColor * shadow;

                vec3 ccReflection = textureLod(uPrefilter, reflect(-V, G),
                                               ccRough * uPrefilterMaxLod).rgb
                                    * uAmbientStrength * uReflection * specOcclusion;

                float ccFresnel = (0.04 + 0.96 * pow(1.0 - max(dot(G, V), 0.0), 5.0))
                                * clamp(uClearcoat, 0.0, 1.0);

                color = color * (1.0 - ccFresnel)
                      + ccReflection * ccFresnel
                      + ccDirect * uClearcoat;
            }

            /* --- Glas: das Bild hinter der Scheibe -------------------- */
            float alpha = uAlpha;

            if (uRefract == 1) {
                vec3 bent = refract(-V, N, 1.0 / max(uIor, 1.0));
                vec2 screen = gl_FragCoord.xy / uScreenSize;
                vec2 shifted = clamp(screen + bent.xy * uThickness * 0.08,
                                     vec2(0.001), vec2(0.999));

                vec3 behind = textureLod(uSceneColor, shifted, roughness * 6.0).rgb;
                vec3 tint = exp(-uAbsorption * uThickness);

                float through = 1.0 - clamp(Fa.r * ab.x + ab.y, 0.0, 1.0);

                color += behind * tint * through * (1.0 - uMetallic);
                alpha = 1.0;
            }

            if (uTonemap == 1) {
                color = pow(tonemap(color * uExposure), vec3(1.0 / 2.2));
            }

            FragColor = vec4(color, alpha);
        }
