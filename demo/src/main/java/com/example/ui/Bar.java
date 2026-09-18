package com.example.ui;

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
        text.rect(x, y, width, height, theme.field[0], theme.field[1], theme.field[2], theme.field[3]);
        text.rect(x, y, width * fraction, height, fill[0], fill[1], fill[2], fill[3]);

        border(text, theme.frameBorder, theme.border);

        text.draw(caption, x + theme.padding, y + (height - text.height(theme.scale)) * 0.5f,
                theme.scale, theme.text[0], theme.text[1], theme.text[2], theme.text[3]);
    }
}
