package com.example.engine.sky;

import com.example.engine.math.Vertex;
import com.example.engine.scene.Scene;

public final class Daylight {
    public static final float SWITCH = -4.0f;
    public static final float NIGHT = -12.0f;
    private static final float HEIGHT = 2.0f;
    private static final float GROUND = 0.18f;

    private Daylight() {
    }

    public static Vertex towardsSun(float hours, float noonHeight) {
        double angle = (hours - 12.0) / 24.0 * 2.0 * Math.PI;
        double tilt = Math.toRadians(noonHeight);

        return new Vertex((float) -Math.sin(angle), (float) (Math.cos(angle) * Math.sin(tilt)),
                (float) (Math.cos(angle) * Math.cos(tilt))).normalize();
    }

    public static Vertex towardsMoon(float hours, float noonHeight) {
        return towardsSun(hours + 11.2f, noonHeight * 0.85f);
    }

    public static float elevation(Vertex direction) {
        return (float) Math.toDegrees(Math.asin(Math.max(-1.0f, Math.min(1.0f, direction.normalize().y))));
    }

    public static void apply(Scene scene) {
        Vertex sun = towardsSun(scene.time, scene.sunHeight);
        Vertex moon = towardsMoon(scene.time, scene.sunHeight);
        float height = elevation(sun);
        float[] color = Atmosphere.sunColor(sun, scene.sunStrength, HEIGHT);
        float[] outside = Atmosphere.outside(scene.sunStrength, HEIGHT);

        scene.sunDirection = sun;
        scene.moonDirection = moon;
        scene.sunOutside = new Vertex(outside[0], outside[1], outside[2]);
        scene.sunLight = new Vertex(color[0], color[1], color[2]);

        if (height > SWITCH || moon.y <= 0.02f) {
            scene.sun = sun.negate();
            scene.sunColor = new Vertex(color[0], color[1], color[2]);
            scene.moon = false;
        } else {
            float rise = smooth(SWITCH, NIGHT, height) * smooth(0.02f, 0.25f, moon.y);
            float strength = scene.moonStrength * rise;
            scene.sun = moon.negate();
            scene.sunColor = new Vertex(strength * 0.72f, strength * 0.84f, strength);
            scene.moon = true;
        }

        float[] fog = new float[3];
        int samples = 8;

        for (int i = 0; i < samples; i++) {
            double a = i * Math.PI * 2 / samples;
            float[] l = Atmosphere.radiance(new Vertex((float) Math.cos(a), 0.06f, (float) Math.sin(a)), sun, HEIGHT);

            for (int c = 0; c < 3; c++) {
                fog[c] += l[c] * outside[c] / samples;
            }
        }

        Vertex moonFloor = new Vertex(0.010f, 0.013f, 0.022f).mul(scene.moonStrength / 0.15f * smooth(-2.0f, NIGHT, height));

        float cover = Math.min(Math.max(scene.overcast, 0.0f), 1.0f);
        float[] clear = ambient(sun, outside, color, moonFloor);
        float grey = overcastLight(clear, cover);
        float[] tone = { 0.94f, 0.97f, 1.04f };
        float[] horizon = new float[3];

        for (int c = 0; c < 3; c++) {
            horizon[c] = fog[c] + (c == 0 ? moonFloor.x : c == 1 ? moonFloor.y : moonFloor.z);
            horizon[c] += (grey * tone[c] * 0.72f - horizon[c]) * cover;
        }

        scene.fogColor = new Vertex(encode(horizon[0]), encode(horizon[1]), encode(horizon[2]));
        scene.skyHorizon = scene.fogColor;
        scene.fogSun = new Vertex(color[0], color[1], color[2]).mul(0.02f * (1.0f - cover));
        scene.cloudLight = new Vertex(grey * tone[0], grey * tone[1], grey * tone[2]);
        scene.sunColor = scene.sunColor.mul(1.0f - 0.8f * cover);

        for (int c = 0; c < 3; c++) {
            clear[c] += (grey * tone[c] * 0.62f - clear[c]) * cover;
            clear[3 + c] -= clear[3 + c] * cover;
            clear[6 + c] += (grey * tone[c] * 0.38f - clear[6 + c]) * cover;
            clear[9 + c] -= clear[9 + c] * cover;
        }
        scene.skyLight = clear;
    }

    static float overcastLight(float[] clear, float cover) {
        float up = 0.0f;

        for (int c = 0; c < 3; c++) {
            up += (clear[c] + clear[6 + c]) * (c == 0 ? 0.2126f : c == 1 ? 0.7152f : 0.0722f);
        }
        return up * (1.35f - 0.4f * Math.max(cover - 0.8f, 0.0f) / 0.2f);
    }

    static float[] ambient(Vertex sun, float[] outside, float[] sunColor, Vertex floor) {
        float[] sh = new float[12];
        int rings = 6;
        int around = 12;
        float total = 0.0f;
        float up = Math.max(sun.y, 0.0f);

        for (int r = 0; r < rings * 2; r++) {
            double theta = (r + 0.5) / (rings * 2) * Math.PI;
            float y = (float) Math.cos(theta);
            float side = (float) Math.sin(theta);

            for (int a = 0; a < around; a++) {
                double phi = (a + 0.5) / around * 2 * Math.PI;
                Vertex dir = new Vertex(side * (float) Math.cos(phi), y, side * (float) Math.sin(phi));
                float[] light = new float[3];

                if (y > 0.0f) {
                    float[] l = Atmosphere.radiance(dir, sun, HEIGHT);

                    for (int c = 0; c < 3; c++) {
                        light[c] = l[c] * outside[c];
                    }
                } else {
                    for (int c = 0; c < 3; c++) {
                        light[c] = GROUND * sunColor[c] * up / (float) Math.PI;
                    }
                }

                light[0] += floor.x;
                light[1] += floor.y;
                light[2] += floor.z;

                float weight = side;
                total += weight;
                float[] basis = { 1.0f, dir.x, dir.y, dir.z };

                for (int b = 0; b < 4; b++) {
                    for (int c = 0; c < 3; c++) {
                        sh[b * 3 + c] += light[c] * basis[b] * weight;
                    }
                }
            }
        }

        float norm = (float) (4.0 * Math.PI) / total / (float) Math.PI;
        float[] irradiance = new float[12];

        for (int c = 0; c < 3; c++) {
            irradiance[c] = sh[c] * norm * 0.25f;
            irradiance[3 + c] = sh[3 + c] * norm * 0.5f;
            irradiance[6 + c] = sh[6 + c] * norm * 0.5f;
            irradiance[9 + c] = sh[9 + c] * norm * 0.5f;
        }
        return irradiance;
    }

    static float encode(float linear) {
        return (float) Math.pow(Math.max(linear, 0.0f), 1.0 / 2.2);
    }

    static float smooth(float edge0, float edge1, float x) {
        float t = Math.min(Math.max((x - edge0) / (edge1 - edge0), 0.0f), 1.0f);
        return t * t * (3 - 2 * t);
    }
}
