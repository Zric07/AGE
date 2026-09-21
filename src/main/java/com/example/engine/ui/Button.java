package com.example.engine.ui;

public class Button extends Widget {
    public interface Action {
        void run();
    }

    public String caption;

    private Action action;
    private boolean pressed;

    public Button(String caption) {
        this.caption = caption;
    }

    public Button onPress(Action action) {
        this.action = action;
        return this;
    }

    @Override
    public void onClick(Gui gui) {
        pressed = true;
    }

    @Override
    public void onRelease(Gui gui) {
        if (pressed && hovered && action != null) {
            action.run();
        }
        pressed = false;
    }

    @Override
    public void draw(Text text, Theme theme) {
        float[] face = !enabled ? theme.buttonOff
                : pressed ? theme.buttonDown
                : hovered ? theme.buttonHover
                : theme.button;

        fill(text, face);
        border(text, theme.frameBorder, theme.border);
        label(text, theme, caption, enabled ? theme.text : theme.textOff);
    }
}
