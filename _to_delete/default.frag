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

        /* Genau ein Punktlicht wirft Schatten; -1 heisst keines. */
        uniform samplerCube uPointShadow;
        uniform samplerCube uPointShadow1;
        uniform samplerCube uPointShadow2;
        uniform samplerCube uPointShadow3;
        uniform float uPointShadowFar;
        uniform int   uPointShadowIndex;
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

        /* --- Atmosphaere und Ausgabe ----------------------------------- */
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

            return a2 / (PI * d * d);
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
         */
        vec3 shade(vec3 N, vec3 V, vec3 L, vec3 albedo, vec3 F0,
                   float roughness, float metallic) {
            vec3 H = normalize(L + V);

            float ndotv = max(dot(N, V), 0.0001);
            float ndotl = max(dot(N, L), 0.0);

            float D = distributionGGX(N, H, roughness);
            float G = geometrySmith(N, V, L, roughness);
            vec3  F = fresnelSchlick(max(dot(H, V), 0.0), F0);

            vec3 specular = (D * G * F) / (4.0 * ndotv * ndotl + 0.0001);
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
         */
        const vec3 CUBE_OFFSETS[4] = vec3[](
            vec3( 1.0,  1.0,  1.0), vec3(-1.0, -1.0,  1.0),
            vec3(-1.0,  1.0, -1.0), vec3( 1.0, -1.0, -1.0)
        );

        float cubeDepth(int which, vec3 dir) {
            if (which == 0) return texture(uPointShadow,  dir).r;
            if (which == 1) return texture(uPointShadow1, dir).r;
            if (which == 2) return texture(uPointShadow2, dir).r;
            return texture(uPointShadow3, dir).r;
        }

        float pointShadowFactor(int which, vec3 fragPos, vec3 lightPos) {
            vec3 toFrag = fragPos - lightPos;
            float current = length(toFrag) / uPointShadowFar;

            /* Ausserhalb der Reichweite gibt es nichts zu verschatten. */
            if (current > 1.0) {
                return 1.0;
            }

            float bias = 0.015;
            float lit = 0.0;

            for (int i = 0; i < 4; i++) {
                float closest = cubeDepth(which, toFrag + CUBE_OFFSETS[i] * 0.03);
                lit += (current - bias > closest) ? 0.0 : 1.0;
            }

            return lit * 0.25;
        }

        /* ---------------------------------------------------------------- */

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
            vec3 F0 = mix(vec3(0.04), albedo, uMetallic);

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

            vec3 direct = shade(N, V, Lrep, albedo, F0, roughness, uMetallic)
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
                                  ? pointShadowFactor(i, vWorldPos, uPointPos[i])
                                  : 1.0;

                    direct += shade(N, V, toLight / dist, albedo, F0, roughness, uMetallic)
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

            float horizon = clamp(1.0 + dot(R, normalize(vNormal)), 0.0, 1.0);

            reflection *= horizon * horizon;

            /* Split-Sum: die Tabelle liefert Skalierung und Versatz. */
            vec2 ab = texture(uBrdfLut, vec2(ndotv, roughness)).rg;

            vec3 Fa  = fresnelRoughness(ndotv, F0, roughness);
            vec3 kDa = (vec3(1.0) - Fa) * (1.0 - uMetallic);

            /* Verdeckung: aus der Textur und aus dem Bildraum. */
            float occlusion = ao;

            if (uUseSSAO == 1) {
                occlusion *= texture(uSSAO, gl_FragCoord.xy / uScreenSize).r;
            }

            float specOcclusion = clamp(pow(ndotv + occlusion,
                                            exp2(-16.0 * roughness - 1.0)) - 1.0 + occlusion,
                                        0.0, 1.0);

            vec3 ambient = kDa * albedo * irradiance * occlusion
                         + reflection * (Fa * ab.x + ab.y) * specOcclusion;

            /* --- zusammensetzen --------------------------------------- */
            vec3 color = ambient + direct + uEmissive;

            if (uTonemap == 1) {
                color = pow(tonemap(color * uExposure), vec3(1.0 / 2.2));
            }

            FragColor = vec4(color, uAlpha);
        }
