package com.example.engine.ui;

public class Bar extends Widget {
    public String caption;
    public float fraction;

    public float[] fill = { 0.78f, 0.24f, 0.22f, 1.0f };

    public Bar(String caption) {
        this.caption = caption;
        this.height = 26.0f;
    }

    public Bar fraction(float fraction) {
        this.fraction = Math.min(Math.max(fraction, 0.0f), 1.0f);
        return this;
    }

    public Bar color(float r, float g, float b) {
        fill = new float[] { r, g, b, 1.0f };
        return this;
    }

    @Override
    public void draw(Text text, Theme theme) {
        fill(text, theme.field);
        text.rect(x, y, width * fraction, height, fill);
        border(text, theme.frameBorder, theme.border);
        text.draw(caption, x + theme.padding, middle(text, theme.scale), theme.scale, theme.text);
    }
}
