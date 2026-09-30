package com.example.engine.ui;

import java.util.ArrayList;
import java.util.List;

public class Box extends Widget {
    public static final int START = 0;
    public static final int END = 1;
    public static final int CENTER = 2;
    public static final int STRETCH = 3;
    public static final int SCALE = 4;

    public float[] fill;
    public float[] edge;
    public float edgeWidth = 1.0f;
    public boolean clip;
    public boolean fillsFrame;
    public float designWidth;
    public float designHeight;

    private static final class Slot {
        final Widget widget;
        float x;
        float y;
        float w;
        float h;
        int horizontal;
        int vertical;

        Slot(Widget widget) {
            this.widget = widget;
        }
    }

    private final List<Slot> slots = new ArrayList<>();

    public Box() {
        width = 0.0f;
        height = 0.0f;
    }

    public <T extends Widget> T place(T child, float x, float y, float w, float h) {
        return place(child, x, y, w, h, START, START);
    }

    public <T extends Widget> T place(T child, float x, float y, float w, float h, int horizontal, int vertical) {
        Slot slot = slot(child);

        if (slot == null) {
            slot = new Slot(child);
            slots.add(slot);
        }
        slot.x = x;
        slot.y = y;
        slot.w = w;
        slot.h = h;
        slot.horizontal = horizontal;
        slot.vertical = vertical;
        return child;
    }

    public void remove(Widget child) {
        slots.removeIf(slot -> slot.widget == child);
    }

    public void clear() {
        slots.clear();
    }

    public List<Widget> children() {
        List<Widget> all = new ArrayList<>();

        for (Slot slot : slots) {
            all.add(slot.widget);
        }
        return all;
    }

    private Slot slot(Widget child) {
        for (Slot slot : slots) {
            if (slot.widget == child) {
                return slot;
            }
        }
        return null;
    }

    @Override
    public void translate() {
        super.translate();

        for (Slot slot : slots) {
            slot.widget.translate();
        }
    }

    @Override
    public void measure(Text text, Theme theme) {
        for (Slot slot : slots) {
            if (slot.widget.visible) {
                slot.widget.measure(text, theme);
            }
        }
        measuredWidth = designWidth > 0.0f ? designWidth : width;
        measuredHeight = designHeight > 0.0f ? designHeight : height;
    }

    @Override
    public void arrange(float x, float y, float width, float height) {
        super.arrange(x, y, width, height);
        float baseWidth = designWidth > 0.0f ? designWidth : width;
        float baseHeight = designHeight > 0.0f ? designHeight : height;

        for (Slot slot : slots) {
            float[] across = span(slot.horizontal, slot.x, slot.w, baseWidth, width);
            float[] down = span(slot.vertical, slot.y, slot.h, baseHeight, height);
            slot.widget.arrange(x + across[0], y + down[0], Math.max(across[1], 0.0f), Math.max(down[1], 0.0f));
        }
    }

    public static float[] span(int anchor, float start, float size, float design, float actual) {
        return switch (anchor) {
            case END -> new float[] { actual - (design - start), size };
            case CENTER -> new float[] { start + (actual - design) * 0.5f, size };
            case STRETCH -> new float[] { start, size + actual - design };
            case SCALE -> {
                float f = design > 0.0f ? actual / design : 1.0f;
                yield new float[] { start * f, size * f };
            }
            default -> new float[] { start, size };
        };
    }

    @Override
    public Widget pick(float px, float py) {
        if (!visible) {
            return null;
        }
        if (clip && !contains(px, py)) {
            return null;
        }

        for (int i = slots.size() - 1; i >= 0; i--) {
            Widget hit = slots.get(i).widget.pick(px, py);

            if (hit != null) {
                return hit;
            }
        }
        return fill != null && fill[3] > 0.01f && enabled && contains(px, py) ? this : null;
    }

    @Override
    public void collect(List<Widget> into) {
        if (!visible) {
            return;
        }
        for (Slot slot : slots) {
            slot.widget.collect(into);
        }
    }

    @Override
    public void update(Gui gui, float mouseX, float mouseY) {
        hovered = contains(mouseX, mouseY);

        for (Slot slot : slots) {
            if (slot.widget.visible) {
                slot.widget.update(gui, mouseX, mouseY);
            }
        }
    }

    @Override
    public void draw(Text text, Theme theme) {
        if (fill != null && fill[3] > 0.0f) {
            fill(text, fill);
        }
        if (edge != null && edgeWidth > 0.0f) {
            border(text, edge, edgeWidth);
        }
        if (clip) {
            text.clip(x, y, width, height);
        }

        for (Slot slot : slots) {
            if (slot.widget.visible) {
                slot.widget.paint(text, theme);
            } else {
                slot.widget.hide();
            }
        }

        if (clip) {
            text.unclip();
        }
    }

    @Override
    public void drawOver(Text text, Theme theme) {
        for (Slot slot : slots) {
            if (slot.widget.visible && slot.widget.shownIn(text)) {
                slot.widget.drawOver(text, theme);
            }
        }
    }
}
