package com.example.engine.ui;

public class Label extends Widget {
    public boolean centred;
    public float size;
    public float[] tint;
    private String split;
    private String[] lines;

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

    private float scale(Theme theme) {
        return size > 0.0f ? size : theme.scale;
    }

    private String[] lines() {
        if (split != caption) {
            split = caption;
            lines = caption.split("\n", -1);
        }
        return lines;
    }

    @Override
    protected float naturalWidth(Text text, Theme theme) {
        float widest = 0.0f;

        for (String line : lines()) {
            widest = Math.max(widest, text.width(line, scale(theme)));
        }
        return widest;
    }

    @Override
    protected float naturalHeight(Text text, Theme theme) {
        int count = caption.isEmpty() ? 1 : lines().length;
        return text.height(scale(theme)) * count + 4.0f;
    }

    @Override
    public void draw(Text text, Theme theme) {
        float[] color = tint != null ? tint : enabled ? theme.text : theme.textOff;
        float scale = scale(theme);
        String[] lines = lines();
        float widest = 0.0f;

        for (String line : lines) {
            widest = Math.max(widest, text.width(line, scale));
        }
        if (widest > width && width > 1.0f) {
            scale *= width / widest;
        }

        float line = text.height(scale);
        float top = lines.length == 1 ? middle(text, scale) : y + 2.0f;

        for (int i = 0; i < lines.length; i++) {
            float tx = centred ? x + (width - text.width(lines[i], scale)) * 0.5f : x;
            text.draw(lines[i], tx, top + i * line, scale, color);
        }
    }
}
