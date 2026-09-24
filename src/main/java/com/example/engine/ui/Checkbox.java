package com.example.engine.ui;

public class Checkbox extends Widget {
    public interface Change {
        void changed(boolean checked);
    }

    public boolean checked;

    private Change change;

    public Checkbox(String caption) {
        this.caption = caption;
        this.height = 28.0f;
    }

    public Checkbox checked(boolean checked) {
        this.checked = checked;
        return this;
    }

    public Checkbox onChange(Change change) {
        this.change = change;
        return this;
    }

    public void toggle() {
        checked = !checked;

        if (change != null) {
            change.changed(checked);
        }
    }

    @Override
    public boolean focusable() {
        return true;
    }

    @Override
    protected float naturalWidth(Text text, Theme theme) {
        return text.height(theme.scale) + theme.padding * 2.0f + text.width(caption, theme.scale);
    }

    @Override
    protected float naturalHeight(Text text, Theme theme) {
        return text.height(theme.scale) + 10.0f;
    }

    @Override
    public void onRelease(Gui gui) {
        if (hovered) {
            toggle();
        }
    }

    @Override
    public void activate(Gui gui) {
        toggle();
    }

    @Override
    public boolean adjust(Gui gui, int direction) {
        if (checked != direction > 0) {
            toggle();
        }
        return true;
    }

    @Override
    public void draw(Text text, Theme theme) {
        choice(text, theme, caption, checked, 3.0f, 4.0f);
    }
}
