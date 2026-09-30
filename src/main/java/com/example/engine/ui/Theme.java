package com.example.engine.ui;

public class Theme {
    public float[] backdrop = { 0.035f, 0.038f, 0.045f, 1.00f };
    public float[] frame = { 0.075f, 0.082f, 0.098f, 0.96f };
    public float[] frameBorder = { 0.20f, 0.22f, 0.27f, 1.00f };
    public float[] title = { 0.105f, 0.115f, 0.135f, 1.00f };
    public float[] section = { 0.055f, 0.060f, 0.072f, 1.00f };

    public float[] button = { 0.145f, 0.160f, 0.192f, 1.00f };
    public float[] buttonHover = { 0.225f, 0.255f, 0.310f, 1.00f };
    public float[] buttonDown = { 0.855f, 0.310f, 0.255f, 1.00f };
    public float[] buttonOff = { 0.105f, 0.112f, 0.130f, 1.00f };
    public float[] buttonOn;

    public float[] field = { 0.045f, 0.050f, 0.062f, 1.00f };
    public float[] fieldFocus = { 0.855f, 0.310f, 0.255f, 1.00f };

    public float[] text = { 0.930f, 0.940f, 0.960f, 1.00f };
    public float[] textOff = { 0.420f, 0.450f, 0.500f, 1.00f };
    public float[] mark = { 0.900f, 0.370f, 0.300f, 1.00f };

    public float[] accent = { 0.900f, 0.370f, 0.300f, 1.00f };
    public float[] focus = { 1.000f, 0.780f, 0.350f, 1.00f };

    public float scale = 0.56f;
    public float titleScale = 0.62f;
    public float padding = 12.0f;
    public float spacing = 8.0f;
    public float border = 1.0f;

    public Theme studio() {
        backdrop = colour(0.098f, 0.100f, 0.106f);
        frame = colour(0.137f, 0.141f, 0.150f);
        frameBorder = colour(0.215f, 0.222f, 0.238f);
        title = colour(0.114f, 0.118f, 0.126f);
        section = colour(0.165f, 0.170f, 0.182f);
        button = colour(0.192f, 0.198f, 0.214f);
        buttonHover = colour(0.250f, 0.258f, 0.280f);
        buttonDown = colour(0.180f, 0.400f, 0.700f);
        buttonOff = colour(0.150f, 0.154f, 0.164f);
        buttonOn = colour(0.170f, 0.290f, 0.470f);
        field = colour(0.090f, 0.093f, 0.100f);
        fieldFocus = colour(0.290f, 0.560f, 0.900f);
        text = colour(0.860f, 0.870f, 0.890f);
        textOff = colour(0.520f, 0.540f, 0.580f);
        mark = colour(0.330f, 0.600f, 0.950f);
        accent = colour(0.330f, 0.600f, 0.950f);
        focus = colour(0.450f, 0.700f, 1.000f);
        padding = 7.0f;
        spacing = 4.0f;
        return this;
    }

    private static float[] colour(float r, float g, float b) {
        return new float[] { r, g, b, 1.0f };
    }
}
