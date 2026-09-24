package com.example.engine.ui;

public class Bar extends Widget {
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
    protected float naturalWidth(Text text, Theme theme) {
        return Math.max(200.0f, text.width(caption, theme.scale) + theme.padding * 2.0f);
    }

    @Override
    protected float naturalHeight(Text text, Theme theme) {
        return text.height(theme.scale) + 8.0f;
    }

    @Override
    public void draw(Text text, Theme theme) {
        fill(text, theme.field);
        text.rect(x, y, width * fraction, height, fill);
        border(text, theme.frameBorder, theme.border);
        text.draw(caption, x + theme.padding, middle(text, theme.scale), theme.scale, theme.text);
    }
}
