package com.example.ui;

public class Label extends Widget {
    public String caption;
    public boolean centred;
    public float size;
    public float[] tint;

    public Label(String caption) {
        this.caption = caption;
        this.height = 20.0f;
    }

    public Label size(float size) {
        this.size = size;
        this.height = Math.max(this.height, size * 34.0f + 4.0f);
        return this;
    }

    public Label tint(float[] tint) {
        this.tint = tint;
        return this;
    }

    public Label centred(boolean centred) {
        this.centred = centred;
        return this;
    }

    @Override
    public void draw(Text text, Theme theme) {
        float[] color = tint != null ? tint : (enabled ? theme.text : theme.textOff);
        float scale = size > 0.0f ? size : theme.scale;
        float ty = y + (height - text.height(scale)) * 0.5f;
        float tx = centred ? x + (width - text.width(caption, scale)) * 0.5f : x;

        text.draw(caption, tx, ty, scale, color[0], color[1], color[2], color[3]);
    }
}
