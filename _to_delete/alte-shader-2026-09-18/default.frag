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

        /* Genau ein Punktlicht wirft Schatten; -1 heisst keines. */
        uniform samplerCube uPointShadow;
        uniform samplerCube uPointShadow1;
        uniform samplerCube uPointShadow2;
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

        /* --- Spiegelung im Bildraum ------------------------------------ */
        uniform sampler2D uSceneDepth;
        uniform mat4  uPrevViewProj;
        uniform mat4  uView;
        uniform mat4  uProj;
        uniform float uSsr;
        uniform float uNear;
        uniform float uFar;

        /* --- Feinheiten des Materials ---------------------------------- */
        uniform float uParallax;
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
            return texture(uPointShadow2, dir).r;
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

        /*
         * Mehrfachstreuung. Das Split-Sum-Modell verliert Licht, weil es
         * nur eine Spiegelung je Mikrofacette zaehlt. Rauhe Metalle sehen
         * dadurch stumpf aus. Der Faktor gibt das fehlende Licht zurueck.
         */
        vec3 multiScatter(vec3 F0, vec2 ab) {
            float energy = ab.x + ab.y;
            return vec3(1.0) + F0 * (1.0 - energy) / max(energy, 0.001);
        }

        /*
         * Reliefabbildung. Der Blickstrahl laeuft im Tangentenraum durch
         * die Hoehenkarte, bis er unter die Oberflaeche taucht. Die
         * Hoehe steht in der Hohlraumkarte - 1 ist oben, 0 ist tief.
         */
        vec2 parallaxUV(vec2 uv, vec3 Vt) {
            if (uParallax <= 0.0) {
                return uv;
            }

            float steps = mix(28.0, 10.0, clamp(abs(Vt.z), 0.0, 1.0));
            float layer = 1.0 / steps;
            float depth = 0.0;

            vec2 delta = (Vt.xy / max(abs(Vt.z), 0.25)) * uParallax * layer;
            vec2 here = uv;
            float sampled = 1.0 - texture(uAOMap, here).r;

            for (int i = 0; i < 28; i++) {
                if (float(i) >= steps || depth >= sampled) {
                    break;
                }

                here -= delta;
                sampled = 1.0 - texture(uAOMap, here).r;
                depth += layer;
            }

            vec2 before = here + delta;
            float after = sampled - depth;
            float ahead = (1.0 - texture(uAOMap, before).r) - depth + layer;

            return mix(here, before, clamp(after / (after - ahead), 0.0, 1.0));
        }

        float sceneDistance(vec2 uv) {
            float d = texture(uSceneDepth, uv).r * 2.0 - 1.0;
            return (2.0 * uNear * uFar) / (uFar + uNear - d * (uFar - uNear));
        }

        /*
         * Spiegelung im Bildraum. Der Strahl laeuft in Schritten durch die
         * Welt; an jedem Schritt wird gefragt, ob im Tiefenbild an dieser
         * Stelle etwas naeher liegt. Wenn ja, wurde etwas getroffen und
         * seine Farbe steht im Bild des vorigen Durchgangs. So spiegelt
         * eine Kugel den Wuerfel neben ihr - eine Sonde kann das nicht.
         */
        vec4 screenReflection(vec3 from, vec3 dir, float roughness) {
            float travel = 0.30;
            float stride = 0.30;

            for (int i = 0; i < 24; i++) {
                vec3 p = from + dir * travel;
                vec4 clip = uProj * uView * vec4(p, 1.0);

                if (clip.w <= 0.0) {
                    break;
                }

                vec2 uv = clip.xy / clip.w * 0.5 + 0.5;

                if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
                    break;
                }

                float here = -(uView * vec4(p, 1.0)).z;
                float gap = here - sceneDistance(uv);

                if (gap > 0.02 && gap < stride + 0.5) {
                    vec4 seen = uPrevViewProj * vec4(p, 1.0);

                    if (seen.w <= 0.0) {
                        break;
                    }

                    vec2 old = seen.xy / seen.w * 0.5 + 0.5;
                    vec2 edge = smoothstep(vec2(0.0), vec2(0.12), old)
                              * smoothstep(vec2(0.0), vec2(0.12), vec2(1.0) - old);

                    float fade = edge.x * edge.y * (1.0 - clamp(travel / 16.0, 0.0, 1.0));

                    return vec4(textureLod(uSceneColor, clamp(old, 0.001, 0.999),
                                           roughness * 6.0).rgb, fade);
                }

                travel += stride;
                stride *= 1.18;
            }

            return vec4(0.0);
        }

        vec3 tonemap(vec3 c) {
            return clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14),
                         0.0, 1.0);
        }

        void main() {
            vec2 uv = vUV * uUvScale;

            vec3 Vworld = normalize(uViewPos - vWorldPos);
            uv = parallaxUV(uv, normalize(transpose(vTBN) * Vworld));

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

            vec3 N = normalize(vTBN * normalize(nMap));
            vec3 V = Vworld;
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

            if (uSsr > 0.0 && roughness < 0.55) {
                vec4 hit = screenReflection(vWorldPos + N * 0.03, R, roughness);
                float weight = hit.a * uSsr * (1.0 - roughness / 0.55);

                reflection = mix(reflection, hit.rgb * uAmbientStrength * uReflection,
                                 clamp(weight, 0.0, 1.0));
            }

            float horizon = clamp(1.0 + dot(R, normalize(vNormal)), 0.0, 1.0);

            reflection *= horizon * horizon;

            /* Split-Sum: die Tabelle liefert Skalierung und Versatz. */
            vec2 ab = texture(uBrdfLut, vec2(ndotv, roughness)).rg;
            vec3 scatter = multiScatter(F0, ab);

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
                         + reflection * (Fa * ab.x + ab.y) * scatter * specOcclusion;

            /* --- zusammensetzen --------------------------------------- */
            vec3 color = ambient + direct * scatter + uEmissive;

            /* --- Klarlack --------------------------------------------- */
            if (uClearcoat > 0.0) {
                vec3 Nc = normalize(vNormal);
                float ccRough = clamp(uClearcoatRoughness, 0.03, 1.0);
                vec3 ccF0 = vec3(0.04);

                vec3 ccDirect = shade(Nc, V, Lrep, vec3(0.0), ccF0, ccRough, 1.0)
                                * uLightColor * shadow;

                vec3 ccReflection = textureLod(uPrefilter, reflect(-V, Nc),
                                               ccRough * uPrefilterMaxLod).rgb
                                    * uAmbientStrength * uReflection;

                float ccFresnel = 0.04 + 0.96
                                * pow(1.0 - max(dot(Nc, V), 0.0), 5.0);

                color = color * (1.0 - ccFresnel * uClearcoat)
                      + (ccDirect + ccReflection * ccFresnel) * uClearcoat;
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

