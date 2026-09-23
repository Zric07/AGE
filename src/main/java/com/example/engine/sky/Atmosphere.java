package com.example.engine.sky;

import com.example.engine.math.Vertex;

public final class Atmosphere {
    public static final float GROUND = 6360e3f;
    public static final float TOP = 6460e3f;
    public static final float[] RAYLEIGH = { 5.802e-6f, 13.558e-6f, 33.1e-6f };
    public static final float RAYLEIGH_HEIGHT = 8000.0f;
    public static final float MIE = 3.996e-6f;
    public static final float MIE_EXTINCTION = 4.40e-6f;
    public static final float MIE_HEIGHT = 1200.0f;
    public static final float MIE_G = 0.8f;
    public static final float[] OZONE = { 0.650e-6f, 1.881e-6f, 0.085e-6f };
    public static final float MULTIPLE = 0.6f;

    private static final int STEPS = 32;
    private static final int LIGHT_STEPS = 12;

    private Atmosphere() {
    }

    public static float[] transmittance(float height, float cosZenith) {
        double r = GROUND + Math.max(height, 1.0f);
        double mu = cosZenith;

        if (hitsGround(r, mu)) {
            return new float[] { 0, 0, 0 };
        }

        double length = toTop(r, mu);
        double step = length / LIGHT_STEPS;
        double[] depth = new double[3];

        for (int i = 0; i < LIGHT_STEPS; i++) {
            double t = (i + 0.5) * step;
            double h = altitude(r, mu, t);
            add(depth, extinction(h), step);
        }

        return new float[] { (float) Math.exp(-depth[0]), (float) Math.exp(-depth[1]), (float) Math.exp(-depth[2]) };
    }

    public static float[] radiance(Vertex view, Vertex sun, float height) {
        Vertex v = view.normalize();
        Vertex s = sun.normalize();
        double r = GROUND + Math.max(height, 1.0f);
        double mu = v.y;
        boolean ground = hitsGround(r, mu);
        double length = ground ? toGround(r, mu) : toTop(r, mu);
        double step = length / STEPS;
        double cos = v.dot(s);
        double rayleighPhase = 3.0 / (16.0 * Math.PI) * (1.0 + cos * cos);
        double miePhase = miePhase(cos);

        double[] sum = new double[3];
        double[] depth = new double[3];

        for (int i = 0; i < STEPS; i++) {
            double t = (i + 0.5) * step;
            double h = altitude(r, mu, t);
            double[] ext = extinction(h);
            double rayleigh = Math.exp(-h / RAYLEIGH_HEIGHT);
            double mie = Math.exp(-h / MIE_HEIGHT);

            depth[0] += ext[0] * step * 0.5;
            depth[1] += ext[1] * step * 0.5;
            depth[2] += ext[2] * step * 0.5;

            double px = v.x * t;
            double py = r + v.y * t;
            double pz = v.z * t;
            double pr = Math.sqrt(px * px + py * py + pz * pz);
            double sunMu = (px * s.x + py * s.y + pz * s.z) / pr;
            float[] sunlight = transmittance((float) (pr - GROUND), (float) sunMu);
            double fill = (sunlight[0] + sunlight[1] + sunlight[2]) / 3.0 * MULTIPLE / (4.0 * Math.PI);

            for (int c = 0; c < 3; c++) {
                double seen = Math.exp(-depth[c]);
                double single = (RAYLEIGH[c] * rayleigh * rayleighPhase + MIE * mie * miePhase) * sunlight[c];
                double multiple = (RAYLEIGH[c] * rayleigh + MIE * mie) * fill;
                sum[c] += seen * (single + multiple) * step;
            }

            depth[0] += ext[0] * step * 0.5;
            depth[1] += ext[1] * step * 0.5;
            depth[2] += ext[2] * step * 0.5;
        }

        return new float[] { (float) sum[0], (float) sum[1], (float) sum[2] };
    }

    public static float[] sunColor(Vertex sun, float strength, float height) {
        float[] zenith = transmittance(height, 1.0f);
        float[] now = transmittance(height, sun.normalize().y);
        float[] color = new float[3];

        for (int c = 0; c < 3; c++) {
            color[c] = strength * now[c] / zenith[c];
        }
        return color;
    }

    public static float[] outside(float strength, float height) {
        float[] zenith = transmittance(height, 1.0f);
        return new float[] { strength / zenith[0], strength / zenith[1], strength / zenith[2] };
    }

    static double miePhase(double cos) {
        double g = MIE_G;
        double k = 3.0 / (8.0 * Math.PI) * (1.0 - g * g) / (2.0 + g * g);
        return k * (1.0 + cos * cos) / Math.pow(1.0 + g * g - 2.0 * g * cos, 1.5);
    }

    private static double[] extinction(double h) {
        double rayleigh = Math.exp(-h / RAYLEIGH_HEIGHT);
        double mie = Math.exp(-h / MIE_HEIGHT);
        double ozone = Math.max(0.0, 1.0 - Math.abs(h - 25000.0) / 15000.0);
        double[] e = new double[3];

        for (int c = 0; c < 3; c++) {
            e[c] = RAYLEIGH[c] * rayleigh + MIE_EXTINCTION * mie + OZONE[c] * ozone;
        }
        return e;
    }

    private static void add(double[] depth, double[] ext, double step) {
        for (int c = 0; c < 3; c++) {
            depth[c] += ext[c] * step;
        }
    }

    private static double altitude(double r, double mu, double t) {
        return Math.sqrt(r * r + t * t + 2.0 * r * mu * t) - GROUND;
    }

    private static boolean hitsGround(double r, double mu) {
        return mu < 0.0 && r * r * (mu * mu - 1.0) + (double) GROUND * GROUND >= 0.0;
    }

    private static double toTop(double r, double mu) {
        double d = r * r * (mu * mu - 1.0) + (double) TOP * TOP;
        return Math.max(-r * mu + Math.sqrt(Math.max(d, 0.0)), 0.0);
    }

    private static double toGround(double r, double mu) {
        double d = r * r * (mu * mu - 1.0) + (double) GROUND * GROUND;
        return Math.max(-r * mu - Math.sqrt(Math.max(d, 0.0)), 0.0);
    }
}
