package com.example.engine.ui;

public class Label extends Widget {
    public boolean centred;
    public boolean right;
    public float size;
    public float[] tint;
    public boolean wrap;
    private String split;
    private String[] lines;
    private float wrappedAt = -1.0f;
    private String[] wrapped;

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

    public Label wrap() {
        wrap = true;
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

    private String[] shown(Text text, Theme theme) {
        if (!wrap || width <= 1.0f) {
            return lines();
        }
        if (wrappedAt == width && split == caption && wrapped != null) {
            return wrapped;
        }

        lines();
        java.util.List<String> out = new java.util.ArrayList<>();
        float scale = scale(theme);

        for (String line : lines) {
            StringBuilder current = new StringBuilder();

            for (String word : line.split(" ")) {
                String next = current.length() == 0 ? word : current + " " + word;

                if (current.length() > 0 && text.width(next, scale) > width) {
                    out.add(current.toString());
                    current = new StringBuilder(word);
                } else {
                    current = new StringBuilder(next);
                }
            }
            out.add(current.toString());
        }

        wrapped = out.toArray(new String[0]);
        wrappedAt = width;
        return wrapped;
    }

    @Override
    protected float naturalWidth(Text text, Theme theme) {
        if (wrap) {
            return 1.0f;
        }

        float widest = 0.0f;

        for (String line : lines()) {
            widest = Math.max(widest, text.width(line, scale(theme)));
        }
        return widest;
    }

    @Override
    protected float naturalHeight(Text text, Theme theme) {
        int count = caption.isEmpty() ? 1 : shown(text, theme).length;
        return text.height(scale(theme)) * count + 4.0f;
    }

    @Override
    public void draw(Text text, Theme theme) {
        float[] color = tint != null ? tint : enabled ? theme.text : theme.textOff;
        float scale = scale(theme);
        String[] lines = shown(text, theme);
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
            float tx = centred ? x + (width - text.width(lines[i], scale)) * 0.5f
                    : right ? x + width - text.width(lines[i], scale) : x;
            text.draw(lines[i], tx, top + i * line, scale, color);
        }
    }
}
