package com.example.engine.ui;

public final class Radio extends Widget {
    public String caption;
    public RadioGroup group;
    public int value;

    public Radio(String caption, RadioGroup group, int value) {
        this.caption = caption;
        this.group = group;
        this.value = value;
        this.height = 22.0f;
    }

    public boolean selected() {
        return group.selected == value;
    }

    @Override
    public void onRelease(Gui gui) {
        if (hovered) {
            group.select(value);
        }
    }

    @Override
    public void draw(Text text, Theme theme) {
        choice(text, theme, caption, selected(), 4.0f, 3.0f);
    }
}
