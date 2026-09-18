package com.example.ui;

public final class Slider extends Widget {
    public interface Change {
        void changed(float value);
    }

    public String caption;
    public float minimum;
    public float maximum = 1.0f;
    public float step;
    public String format = "%.2f";

    private float value;
    private boolean dragging;
    private Change change;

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

    public Slider format(String format) {
        this.format = format;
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

    public float fraction() {
        return maximum > minimum ? (value - minimum) / (maximum - minimum) : 0.0f;
    }

    @Override
    public void onClick(Gui gui) {
        dragging = true;
        slideTo(gui.mouseX() - x);
    }

    @Override
    public void update(Gui gui, float mouseX, float mouseY) {
        super.update(gui, mouseX, mouseY);

        if (dragging) {
            slideTo(mouseX - x);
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

        text.draw(caption, x, y, scale,
                theme.text[0], theme.text[1], theme.text[2], theme.text[3]);

        String shown = String.format(format, value);
        text.draw(shown, x + width - text.width(shown, scale), y, scale,
                theme.mark[0], theme.mark[1], theme.mark[2], theme.mark[3]);

        text.rect(x, trackY, width, trackHeight,
                theme.field[0], theme.field[1], theme.field[2], theme.field[3]);
        text.rect(x, trackY, width * fraction(), trackHeight,
                theme.mark[0], theme.mark[1], theme.mark[2], theme.mark[3]);

        float knob = 10.0f;
        float[] face = dragging ? theme.buttonDown : hovered ? theme.buttonHover : theme.button;

        text.rect(x + width * fraction() - knob * 0.5f, trackY - 5.0f, knob, trackHeight + 10.0f,
                face[0], face[1], face[2], face[3]);
    }

    private void slideTo(float localX) {
        value(minimum + (maximum - minimum) * Math.min(Math.max(localX / width, 0.0f), 1.0f));
    }
}
