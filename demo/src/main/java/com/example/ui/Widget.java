package com.example.ui;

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

    @SuppressWarnings("unchecked")
    public <T extends Widget> T enabled(boolean enabled) {
        this.enabled = enabled;
        return (T) this;
    }

    @SuppressWarnings("unchecked")
    public <T extends Widget> T visible(boolean visible) {
        this.visible = visible;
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

    public void onCharacter(char character) {
    }

    public void onBackspace() {
    }

    public abstract void draw(Text text, Theme theme);

    protected void fill(Text text, float[] color) {
        text.rect(x, y, width, height, color[0], color[1], color[2], color[3]);
    }

    protected void border(Text text, float[] color, float thickness) {
        text.rect(x, y, width, thickness, color[0], color[1], color[2], color[3]);
        text.rect(x, y + height - thickness, width, thickness, color[0], color[1], color[2], color[3]);
        text.rect(x, y, thickness, height, color[0], color[1], color[2], color[3]);
        text.rect(x + width - thickness, y, thickness, height, color[0], color[1], color[2], color[3]);
    }

    protected void label(Text text, Theme theme, String caption, float[] color) {
        float scale = theme.scale;
        float tx = x + (width - text.width(caption, scale)) * 0.5f;
        float ty = y + (height - text.height(scale)) * 0.5f;

        text.draw(caption, tx, ty, scale, color[0], color[1], color[2], color[3]);
    }
}
