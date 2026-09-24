package com.example.engine.ui;

public final class Spacer extends Widget {
    public Spacer(float pixels) {
        width = pixels;
        height = pixels;
    }

    @Override
    public void measure(Text text, Theme theme) {
        measuredWidth = parent != null && parent.direction == Panel.Direction.ROW ? width : 0.0f;
        measuredHeight = parent != null && parent.direction == Panel.Direction.ROW ? 0.0f : height;

        if (grow > 0.0f) {
            measuredWidth = 0.0f;
            measuredHeight = 0.0f;
        }
    }

    @Override
    public void arrange(float x, float y, float width, float height) {
        this.x = x;
        this.y = y;
    }

    @Override
    public Widget pick(float px, float py) {
        return null;
    }

    @Override
    public void draw(Text text, Theme theme) {
    }
}
