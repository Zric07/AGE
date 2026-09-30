package com.example.engine.ui;

public class Picture extends Widget {
    public String path;
    public float[] tint = { 1.0f, 1.0f, 1.0f, 1.0f };
    public boolean keepShape = true;

    public Picture(String path) {
        this.path = path;
        width = 64.0f;
        height = 64.0f;
    }

    @Override
    public void draw(Text text, Theme theme) {
        if (path == null || path.isEmpty()) {
            text.rect(x, y, width, height, new float[] { 0.5f, 0.5f, 0.55f, 0.25f });
            text.outline(x, y, width, height, theme.frameBorder, 1.0f);
            return;
        }

        float[] size = keepShape ? text.pictureSize(path) : null;

        if (size == null || size[0] <= 0.0f || size[1] <= 0.0f) {
            text.picture(path, x, y, width, height, tint);
            return;
        }

        float fit = Math.min(width / size[0], height / size[1]);
        float w = size[0] * fit;
        float h = size[1] * fit;
        text.picture(path, x + (width - w) * 0.5f, y + (height - h) * 0.5f, w, h, tint);
    }
}
