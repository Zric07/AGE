package com.example.engine.ui;

public class Button extends Widget {
    public interface Action {
        void run();
    }

    public boolean selected;
    public float[] tint;
    public boolean left;
    public float[] textColor;
    public float[] edge;
    public float edgeWidth = 1.0f;
    public float textSize;

    private Action action;
    private boolean pressed;

    public Button(String caption) {
        this.caption = caption;
    }

    public Button leftAligned() {
        left = true;
        return this;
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
        return text.width(caption, textSize > 0.0f ? textSize : theme.scale) + theme.padding * 3.0f;
    }

    @Override
    protected float naturalHeight(Text text, Theme theme) {
        return textSize > 0.0f ? text.height(textSize) + theme.padding * 1.3f : buttonHeight(text, theme);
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
        float[] face;

        if (!enabled) {
            face = theme.buttonOff;
        } else if (tint != null && !selected) {
            face = pressed ? shade(tint, 0.82f) : hovered || focused ? shade(tint, 1.18f) : tint;
        } else {
            face = pressed ? theme.buttonDown
                    : hovered || focused ? theme.buttonHover
                    : selected && theme.buttonOn != null ? theme.buttonOn
                    : tint != null ? tint : theme.button;
        }

        fill(text, face);

        if (edgeWidth > 0.0f) {
            border(text, focused ? theme.focus : edge != null ? edge : theme.frameBorder, edge != null ? edgeWidth : theme.border);
        }

        if (selected) {
            text.rect(x, y + height - 3.0f, width, 3.0f, theme.accent);
        }

        float scale = textSize > 0.0f ? textSize : theme.scale;
        float[] ink = !enabled ? theme.textOff : textColor != null ? textColor : theme.text;

        if (left) {
            String shown = text.fit(caption, width - theme.padding * 1.5f, scale);
            text.draw(shown, x + theme.padding * 0.75f, middle(text, scale), scale, ink);
        } else {
            String shown = text.fit(caption, width - theme.padding, scale);
            text.draw(shown, x + (width - text.width(shown, scale)) * 0.5f, middle(text, scale), scale, ink);
        }
    }

    private static float[] shade(float[] color, float amount) {
        if (amount > 1.0f) {
            float t = amount - 1.0f;
            return new float[] { color[0] + (1.0f - color[0]) * t, color[1] + (1.0f - color[1]) * t,
                    color[2] + (1.0f - color[2]) * t, color[3] };
        }
        return new float[] { color[0] * amount, color[1] * amount, color[2] * amount, color[3] };
    }
}
