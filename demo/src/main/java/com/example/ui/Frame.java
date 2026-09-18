package com.example.ui;

import java.util.ArrayList;
import java.util.List;

public final class Frame extends Widget {
    private static final float TITLE_HEIGHT = 36.0f;

    public String title;
    public boolean draggable = true;
    public boolean fullscreen;
    public boolean centred;
    public boolean bare;
    public boolean centredContent;
    public float column;
    public float columnAnchor = 0.5f;
    public float anchorX = -1.0f;
    public float anchorY = -1.0f;
    public float[] colour;

    private final List<Widget> children = new ArrayList<>();
    private final List<Widget> stacked = new ArrayList<>();
    private final List<Float> stackedY = new ArrayList<>();

    private float laidOutWidth = -1.0f;
    private float laidOutHeight = -1.0f;

    public float scroll;
    public boolean scrollable;

    private float nextY;
    private boolean dragging;
    private float grabX;
    private float grabY;

    public Frame(String title) {
        this.title = title;
        this.width = 260.0f;
        this.height = 200.0f;
        this.nextY = TITLE_HEIGHT + 12.0f;
    }

    public Frame bare() {
        bare = true;
        draggable = false;
        nextY = 12.0f;
        return this;
    }

    public Frame colour(float r, float g, float b, float a) {
        colour = new float[] { r, g, b, a };
        return this;
    }

    public Frame column(float width) {
        return column(width, 0.5f);
    }

    public Frame column(float width, float anchor) {
        column = width;
        columnAnchor = anchor;
        centredContent = true;
        laidOutWidth = -1.0f;
        return this;
    }

    public Frame anchor(float x, float y) {
        anchorX = x;
        anchorY = y;
        return this;
    }

    public void layout() {
        if (width == laidOutWidth && height == laidOutHeight) {
            return;
        }

        laidOutWidth = width;
        laidOutHeight = height;

        float inner = column > 0.0f ? Math.min(column, width - 28.0f) : width - 28.0f;
        float left = (width - inner) * columnAnchor;
        float top = titleHeight() + 12.0f;
        float shift = centredContent
                ? Math.max((height - (nextY - top)) * 0.5f - top, 0.0f)
                : 0.0f;

        for (int i = 0; i < stacked.size(); i++) {
            Widget child = stacked.get(i);

            child.x = left;
            child.width = inner;
            child.y = stackedY.get(i) + shift;
        }
    }

    public float titleHeight() {
        return bare ? 0.0f : TITLE_HEIGHT;
    }

    public <T extends Widget> T add(T child) {
        children.add(child);
        return child;
    }

    public <T extends Widget> T stack(T child) {
        child.x = 14.0f;
        child.y = nextY;
        child.width = width - 28.0f;

        stacked.add(child);
        stackedY.add(nextY);

        nextY += child.height + 9.0f;
        children.add(child);
        laidOutWidth = -1.0f;

        return child;
    }

    public void gap(float pixels) {
        nextY += pixels;
    }

    public float contentHeight() {
        return nextY + 4.0f;
    }

    public Frame fitHeight() {
        height = contentHeight();
        return this;
    }

    public List<Widget> children() {
        return children;
    }

    public Widget pick(float mouseX, float mouseY) {
        if (!visible || !contains(mouseX, mouseY)) {
            return null;
        }

        for (int i = children.size() - 1; i >= 0; i--) {
            Widget child = children.get(i);

            if (child.visible && child.enabled && child.contains(mouseX - x, mouseY - y + scroll)) {
                return child;
            }
        }

        return null;
    }

    public List<Widget> focusable() {
        List<Widget> found = new ArrayList<>();

        for (Widget child : children) {
            if (child.visible && child.enabled && child instanceof TextField) {
                found.add(child);
            }
        }
        return found;
    }

    public float overflow() {
        return Math.max(0.0f, contentHeight() - height);
    }

    public void scrollBy(float amount) {
        scroll = Math.min(Math.max(scroll + amount, 0.0f), overflow());
    }

    public boolean startDrag(float mouseX, float mouseY) {
        if (!draggable || titleHeight() == 0.0f) {
            return false;
        }

        boolean onTitle = mouseX >= x && mouseX <= x + width
                && mouseY >= y && mouseY <= y + titleHeight();

        if (onTitle) {
            dragging = true;
            grabX = mouseX - x;
            grabY = mouseY - y;
        }

        return dragging;
    }

    public void drag(float mouseX, float mouseY) {
        if (dragging) {
            x = mouseX - grabX;
            y = mouseY - grabY;
        }
    }

    public void endDrag() {
        dragging = false;
    }

    @Override
    public void update(Gui gui, float mouseX, float mouseY) {
        super.update(gui, mouseX, mouseY);

        for (Widget child : children) {
            if (child.visible) {
                child.update(gui, mouseX - x, mouseY - y + scroll);
            }
        }
    }

    @Override
    public void draw(Text text, Theme theme) {
        fill(text, colour != null ? colour : theme.frame);

        if (colour == null) {
            border(text, theme.frameBorder, theme.border);
        }

        if (titleHeight() > 0.0f) {
            text.rect(x, y, width, titleHeight(),
                    theme.title[0], theme.title[1], theme.title[2], theme.title[3]);
            text.draw(title, x + 14.0f,
                    y + (titleHeight() - text.height(theme.titleScale)) * 0.5f, theme.titleScale,
                    theme.text[0], theme.text[1], theme.text[2], theme.text[3]);
        }

        if (scrollable && overflow() > 0.0f) {
            float barHeight = Math.max(20.0f, height * height / contentHeight());
            float barY = y + (height - barHeight) * (scroll / overflow());

            text.rect(x + width - 6.0f, y, 6.0f, height,
                    theme.field[0], theme.field[1], theme.field[2], theme.field[3]);
            text.rect(x + width - 6.0f, barY, 6.0f, barHeight,
                    theme.frameBorder[0], theme.frameBorder[1], theme.frameBorder[2], theme.frameBorder[3]);
        }

        for (Widget child : children) {
            if (!child.visible) {
                continue;
            }

            float childX = child.x;
            float childY = child.y;

            child.x += x;
            child.y += y - scroll;

            if (child.y + child.height > y + titleHeight() && child.y < y + height) {
                child.draw(text, theme);
            }
            child.x = childX;
            child.y = childY;
        }
    }
}
