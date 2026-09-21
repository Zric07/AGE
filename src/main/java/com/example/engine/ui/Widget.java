package com.example.engine.ui;

public abstract class Widget {
    public float x;
    public float y;
    public float width = 120.0f;
    public float height = 34.0f;

    public boolean visible = true;
    public boolean enabled = true;

    protected boolean hovered;

    @SuppressWarnings("unchecked")
    public <T extends Widget> T at(float x, float y) {
        this.x = x;
        this.y = y;
        return (T) this;
    }

    @SuppressWarnings("unchecked")
    public <T extends Widget> T size(float width, float height) {
        this.width = width;
        this.height = height;
        return (T) this;
    }

    public boolean contains(float px, float py) {
        return px >= x && px <= x + width && py >= y && py <= y + height;
    }

    public void update(Gui gui, float mouseX, float mouseY) {
        hovered = enabled && contains(mouseX, mouseY);
    }

    public void onClick(Gui gui) {
    }

    public void onRelease(Gui gui) {
    }

    public abstract void draw(Text text, Theme theme);

    protected void fill(Text text, float[] color) {
        text.rect(x, y, width, height, color);
    }

    protected void border(Text text, float[] color, float thickness) {
        text.outline(x, y, width, height, color, thickness);
    }

    protected float middle(Text text, float scale) {
        return y + (height - text.height(scale)) * 0.5f;
    }

    protected void label(Text text, Theme theme, String caption, float[] color) {
        float tx = x + (width - text.width(caption, theme.scale)) * 0.5f;

        text.draw(caption, tx, middle(text, theme.scale), theme.scale, color);
    }

    protected void choice(Text text, Theme theme, String caption, boolean on, float margin, float inset) {
        float box = height - margin * 2.0f;
        float by = y + margin;

        text.rect(x, by, box, box, theme.field);
        text.outline(x, by, box, box, hovered ? theme.fieldFocus : theme.frameBorder, theme.border);

        if (on) {
            text.rect(x + inset, by + inset, box - inset * 2.0f, box - inset * 2.0f, theme.mark);
        }

        text.draw(caption, x + box + theme.padding, middle(text, theme.scale), theme.scale,
                enabled ? theme.text : theme.textOff);
    }
}
