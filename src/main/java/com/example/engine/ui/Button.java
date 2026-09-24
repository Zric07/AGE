package com.example.engine.ui;

public class Button extends Widget {
    public interface Action {
        void run();
    }

    public boolean selected;
    public float[] tint;

    private Action action;
    private boolean pressed;

    public Button(String caption) {
        this.caption = caption;
    }

    public Button onPress(Action action) {
        this.action = action;
        return this;
    }

    public void press() {
        if (enabled && action != null) {
            action.run();
        }
    }

    @Override
    public boolean focusable() {
        return true;
    }

    @Override
    protected float naturalWidth(Text text, Theme theme) {
        return text.width(caption, theme.scale) + theme.padding * 3.0f;
    }

    @Override
    protected float naturalHeight(Text text, Theme theme) {
        return buttonHeight(text, theme);
    }

    @Override
    public void onClick(Gui gui) {
        pressed = true;
    }

    @Override
    public void onRelease(Gui gui) {
        if (pressed && hovered) {
            press();
        }
        pressed = false;
    }

    @Override
    public void activate(Gui gui) {
        press();
    }

    @Override
    public void draw(Text text, Theme theme) {
        float[] face = !enabled ? theme.buttonOff
                : pressed ? theme.buttonDown
                : hovered || focused ? theme.buttonHover
                : tint != null ? tint : theme.button;

        fill(text, face);
        border(text, focused ? theme.focus : theme.frameBorder, theme.border);

        if (selected) {
            text.rect(x, y + height - 3.0f, width, 3.0f, theme.accent);
        }
        label(text, theme, caption, enabled ? theme.text : theme.textOff);
    }
}
