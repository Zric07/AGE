package com.example.engine.ui;

import java.util.ArrayList;
import java.util.List;

public final class Frame extends Widget {
    private static final float TITLE_HEIGHT = 36.0f;
    private static final float MARGIN = 14.0f;
    private static final float TOP = 12.0f;
    private float sideMargin = MARGIN;
    private float topMargin = TOP;

    public boolean draggable = true;
    public boolean fullscreen;
    public boolean bare;
    public boolean fit;
    public boolean fitWidth;
    public boolean scrollable;
    public float scroll;
    public float column;
    public float columnAnchor = 0.5f;
    public float anchorX = -1.0f;
    public float anchorY = -1.0f;
    public float[] colour;

    public final Panel body = new Panel();

    private final List<Widget> loose = new ArrayList<>();
    private boolean dragging;
    private float grabX;
    private float grabY;

    public Frame(String title) {
        this.caption = title;
        this.width = 260.0f;
        this.height = 200.0f;
        body.frame = this;
        body.spacing = 9.0f;
    }

    public Frame inset(float side, float top) {
        sideMargin = side;
        topMargin = top;
        return this;
    }

    public Frame bare() {
        bare = true;
        draggable = false;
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
        return this;
    }

    public Frame anchor(float x, float y) {
        anchorX = x;
        anchorY = y;
        return this;
    }

    public Frame centred() {
        return anchor(0.5f, 0.5f);
    }

    public Frame fitHeight() {
        fit = true;
        return this;
    }

    public Frame fitContent() {
        fit = true;
        fitWidth = true;
        return this;
    }

    public float titleHeight() {
        return bare ? 0.0f : TITLE_HEIGHT;
    }

    public boolean opaque() {
        return colour == null || colour[3] > 0.01f;
    }

    public <T extends Widget> T add(T child) {
        loose.add(child);
        return child;
    }

    public void clearLoose() {
        loose.clear();
    }

    public <T extends Widget> T stack(T child) {
        return body.add(child);
    }

    public void gap(float pixels) {
        body.gap(pixels);
    }

    public List<Widget> children() {
        List<Widget> all = new ArrayList<>(body.children());
        all.addAll(loose);
        return all;
    }

    public void layout(Text text, Theme theme) {
        float top = titleHeight() + topMargin;

        body.scrollable = scrollable;
        body.measure(text, theme);

        if (fitWidth) {
            width = body.measuredWidth + sideMargin * 2.0f;
        }
        if (fit) {
            height = top + body.measuredHeight + topMargin;
        }

        float inner = Math.max(column > 0.0f ? Math.min(column, width - sideMargin * 2.0f) : width - sideMargin * 2.0f, 0.0f);
        float room = Math.max(height - top - topMargin, 0.0f);
        float tall = scrollable ? room : body.measuredHeight;
        float left = column > 0.0f ? (width - inner) * columnAnchor : sideMargin;
        float shift = column > 0.0f && !scrollable ? Math.max((room - tall) * 0.5f, 0.0f) : 0.0f;

        body.arrange(left, top + shift, inner, tall);
        body.scroll = Math.min(Math.max(body.scroll, 0.0f), body.overflow());
        scroll = body.scroll;

        for (Widget child : loose) {
            child.measure(text, theme);

            if (child instanceof Box box && box.fillsFrame) {
                box.arrange(0.0f, 0.0f, width, height);
            }
        }
    }

    public float contentHeight() {
        return titleHeight() + topMargin * 2.0f + body.contentHeight();
    }

    public float overflow() {
        return body.overflow();
    }

    public void scrollBy(float amount) {
        body.scrollBy(amount);
        scroll = body.scroll;
    }

    @Override
    public void translate() {
        super.translate();
        body.translate();

        for (Widget child : loose) {
            child.translate();
        }
    }

    @Override
    public void collect(List<Widget> into) {
        if (!visible) {
            return;
        }
        body.collect(into);

        for (Widget child : loose) {
            child.collect(into);
        }
    }

    @Override
    public Widget pick(float mouseX, float mouseY) {
        if (!visible || !contains(mouseX, mouseY)) {
            return null;
        }

        float lx = mouseX - x;
        float ly = mouseY - y;

        for (int i = loose.size() - 1; i >= 0; i--) {
            Widget hit = loose.get(i).pick(lx, ly);

            if (hit != null) {
                return hit;
            }
        }
        return body.pick(lx, ly);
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
            anchorX = -1.0f;
            anchorY = -1.0f;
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
        body.update(gui, mouseX - x, mouseY - y);

        for (Widget child : loose) {
            if (child.visible) {
                child.update(gui, mouseX - x, mouseY - y);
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
            text.rect(x, y, width, titleHeight(), theme.title);
            text.draw(text.fit(caption, width - 28.0f, theme.titleScale), x + 14.0f,
                    y + (titleHeight() - text.height(theme.titleScale)) * 0.5f, theme.titleScale, theme.text);
        }

        float ox = text.offsetX();
        float oy = text.offsetY();

        text.clip(x, y + titleHeight(), width, height - titleHeight());
        text.offset(ox + x, oy + y);
        body.paint(text, theme);

        for (Widget child : loose) {
            if (child.visible) {
                child.paint(text, theme);
            }
        }

        text.offset(ox, oy);
        text.unclip();
    }

    @Override
    public void drawOver(Text text, Theme theme) {
        float ox = text.offsetX();
        float oy = text.offsetY();

        text.offset(ox + x, oy + y);
        body.drawOver(text, theme);

        for (Widget child : loose) {
            if (child.visible) {
                child.drawOver(text, theme);
            }
        }
        text.offset(ox, oy);
    }
}
