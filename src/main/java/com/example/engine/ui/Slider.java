package com.example.engine.ui;

import java.util.Locale;

public final class Slider extends Widget {
    @Override
    public Pointer pointer() {
        return Pointer.ACROSS;
    }

    public interface Change {
        void changed(float value);
    }

    public interface Shown {
        String text(float value);
    }

    public float minimum;
    public float maximum = 1.0f;
    public float step;
    public String format = "%.2f";

    private float value;
    private boolean dragging;
    private float grabbed;
    private Change change;
    private Shown shown;

    public Slider(String caption, float minimum, float maximum) {
        this.caption = caption;
        this.minimum = minimum;
        this.maximum = maximum;
        this.value = minimum;
        this.height = 30.0f;
    }

    public Slider step(float step) {
        this.step = step;
        return this;
    }

    public Slider shown(Shown shown) {
        this.shown = shown;
        return this;
    }

    public Slider onChange(Change change) {
        this.change = change;
        return this;
    }

    public float value() {
        return value;
    }

    public Slider value(float wanted) {
        float clamped = Math.min(Math.max(wanted, minimum), maximum);

        if (step > 0.0f) {
            clamped = minimum + Math.round((clamped - minimum) / step) * step;
            clamped = Math.min(Math.max(clamped, minimum), maximum);
        }

        if (clamped != value) {
            value = clamped;

            if (change != null) {
                change.changed(value);
            }
        }
        return this;
    }

    public Slider show(float wanted) {
        Change quiet = change;
        change = null;
        value(wanted);
        change = quiet;
        return this;
    }

    public boolean dragging() {
        return dragging;
    }

    public float fraction() {
        return maximum > minimum ? (value - minimum) / (maximum - minimum) : 0.0f;
    }

    @Override
    public boolean focusable() {
        return true;
    }

    @Override
    protected float naturalWidth(Text text, Theme theme) {
        return Math.max(220.0f, text.width(caption, theme.scale) + 90.0f);
    }

    @Override
    protected float naturalHeight(Text text, Theme theme) {
        return text.height(theme.scale) + 16.0f;
    }

    @Override
    public boolean adjust(Gui gui, int direction) {
        float stride = step > 0.0f ? step : (maximum - minimum) * 0.05f;
        value(value + stride * direction);
        return true;
    }

    @Override
    public void onClick(Gui gui) {
        dragging = true;
        slideTo(grabbed);
    }

    @Override
    public void update(Gui gui, float mouseX, float mouseY) {
        super.update(gui, mouseX, mouseY);

        grabbed = mouseX - x;

        if (dragging) {
            slideTo(grabbed);
        }
    }

    @Override
    public void onRelease(Gui gui) {
        dragging = false;
    }

    @Override
    public void draw(Text text, Theme theme) {
        float scale = theme.scale;
        float trackY = y + height - 8.0f;
        float trackHeight = 5.0f;
        float knob = 10.0f;
        String label = this.shown != null ? this.shown.text(value) : String.format(Locale.ROOT, format, value);

        text.draw(caption, x, y, scale, theme.text);
        text.draw(label, x + width - text.width(label, scale), y, scale, theme.mark);

        text.rect(x, trackY, width, trackHeight, theme.field);
        text.rect(x, trackY, width * fraction(), trackHeight, theme.mark);
        text.rect(x + width * fraction() - knob * 0.5f, trackY - 5.0f, knob, trackHeight + 10.0f,
                dragging ? theme.buttonDown : hovered || focused ? theme.buttonHover : theme.button);

        if (focused) {
            text.outline(x - 3.0f, y - 2.0f, width + 6.0f, height + 4.0f, theme.focus, theme.border);
        }
    }

    private void slideTo(float localX) {
        float share = width > 0.0f ? localX / width : 0.0f;

        value(minimum + (maximum - minimum) * Math.min(Math.max(share, 0.0f), 1.0f));
    }
}
