package com.example.engine.ui;

public class Checkbox extends Widget {
    public interface Change {
        void changed(boolean checked);
    }

    public String caption;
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

    @Override
    public void onRelease(Gui gui) {
        if (!hovered) {
            return;
        }

        checked = !checked;

        if (change != null) {
            change.changed(checked);
        }
    }

    @Override
    public void draw(Text text, Theme theme) {
        choice(text, theme, caption, checked, 3.0f, 4.0f);
    }
}
