package com.example.engine.ui;

import java.util.List;

public abstract class Widget {
    public enum Align { START, CENTER, END, FILL }

    public float x;
    public float y;
    public float width = 120.0f;
    public float height = 34.0f;

    public boolean visible = true;
    public boolean enabled = true;

    public String caption = "";
    public String tip = "";
    public String key;
    public Object[] keyValues = new Object[0];

    public float prefWidth;
    public float prefHeight;
    public float minWidth;
    public float grow;
    public Align align;

    public float measuredWidth;
    public float measuredHeight;

    protected boolean hovered;
    protected boolean focused;
    protected Panel parent;

    private float baseWidth = -1.0f;
    private float baseHeight = -1.0f;
    private float screenX;
    private float screenY;
    private int painted = -1;

    public Pointer pointer() {
        return Pointer.ARROW;
    }

    @SuppressWarnings("unchecked")
    public <T extends Widget> T tip(String text) {
        this.tip = text == null ? "" : text;
        return (T) this;
    }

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
        this.baseWidth = width;
        this.baseHeight = height;
        return (T) this;
    }

    @SuppressWarnings("unchecked")
    public <T extends Widget> T prefer(float width, float height) {
        this.prefWidth = width;
        this.prefHeight = height;
        return (T) this;
    }

    @SuppressWarnings("unchecked")
    public <T extends Widget> T grow(float share) {
        this.grow = share;
        return (T) this;
    }

    @SuppressWarnings("unchecked")
    public <T extends Widget> T align(Align align) {
        this.align = align;
        return (T) this;
    }

    @SuppressWarnings("unchecked")
    public <T extends Widget> T key(String key, Object... values) {
        this.key = key;
        this.keyValues = values;
        translate();
        return (T) this;
    }

    @SuppressWarnings("unchecked")
    public <T extends Widget> T show(boolean visible) {
        this.visible = visible;
        return (T) this;
    }

    public void translate() {
        if (key != null) {
            caption = Language.text(key, keyValues);
        }
    }

    public Panel parent() {
        return parent;
    }

    public boolean focusable() {
        return false;
    }

    public boolean focused() {
        return focused;
    }

    public boolean hovered() {
        return hovered;
    }

    public void measure(Text text, Theme theme) {
        if (baseWidth < 0.0f) {
            baseWidth = width;
            baseHeight = height;
        }
        measuredWidth = Math.max(prefWidth > 0.0f ? prefWidth : naturalWidth(text, theme), minWidth);
        measuredHeight = prefHeight > 0.0f ? prefHeight : naturalHeight(text, theme);
    }

    protected float naturalWidth(Text text, Theme theme) {
        return baseWidth;
    }

    protected float naturalHeight(Text text, Theme theme) {
        return baseHeight;
    }

    public void arrange(float x, float y, float width, float height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public boolean contains(float px, float py) {
        return px >= x && px <= x + width && py >= y && py <= y + height;
    }

    public Widget pick(float px, float py) {
        return visible && enabled && contains(px, py) ? this : null;
    }

    public void collect(List<Widget> into) {
        if (visible && enabled && focusable()) {
            into.add(this);
        }
    }

    public void update(Gui gui, float mouseX, float mouseY) {
        hovered = enabled && contains(mouseX, mouseY);
    }

    public void onClick(Gui gui) {
    }

    public void onRelease(Gui gui) {
    }

    public void activate(Gui gui) {
        onClick(gui);
    }

    public boolean adjust(Gui gui, int direction) {
        return false;
    }

    public boolean cancel(Gui gui) {
        return false;
    }

    public abstract void draw(Text text, Theme theme);

    public void drawOver(Text text, Theme theme) {
    }

    public final void paint(Text text, Theme theme) {
        screenX = x + text.offsetX();
        screenY = y + text.offsetY();
        painted = text.frame();
        draw(text, theme);
    }

    public float screenX() {
        return screenX;
    }

    public float screenY() {
        return screenY;
    }

    public boolean shown() {
        return painted >= 0;
    }

    public boolean shownIn(Text text) {
        return painted == text.frame();
    }

    void hide() {
        painted = -1;
    }

    protected void fill(Text text, float[] color) {
        text.rect(x, y, width, height, color);
    }

    protected void border(Text text, float[] color, float thickness) {
        text.outline(x, y, width, height, color, thickness);
    }

    protected float middle(Text text, float scale) {
        return y + (height - text.height(scale)) * 0.5f;
    }

    protected float buttonHeight(Text text, Theme theme) {
        return text.height(theme.scale) + theme.padding * 1.3f;
    }

    protected void label(Text text, Theme theme, String caption, float[] color) {
        String shown = text.fit(caption, width - theme.padding, theme.scale);
        float tx = x + (width - text.width(shown, theme.scale)) * 0.5f;

        text.draw(shown, tx, middle(text, theme.scale), theme.scale, color);
    }

    protected void choice(Text text, Theme theme, String caption, boolean on, float margin, float inset) {
        float box = Math.min(height - margin * 2.0f, text.height(theme.scale) + 2.0f);
        float by = y + (height - box) * 0.5f;

        text.rect(x, by, box, box, theme.field);
        text.outline(x, by, box, box, hovered || focused ? theme.fieldFocus : theme.frameBorder, theme.border);

        if (on) {
            text.rect(x + inset, by + inset, box - inset * 2.0f, box - inset * 2.0f, theme.mark);
        }

        text.draw(caption, x + box + theme.padding, middle(text, theme.scale), theme.scale,
                enabled ? theme.text : theme.textOff);
    }
}
