package com.example.engine.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Panel extends Widget {
    public enum Direction { COLUMN, ROW, GRID }

    public Direction direction = Direction.COLUMN;
    public int columns = 2;
    public float padding;
    public float spacing = 8.0f;
    public Align cross = Align.FILL;
    public Align justify = Align.START;
    public float maxWidth;
    public float[] background;
    public float[] outline;
    public boolean scrollable;
    public boolean clip;
    public boolean uniform;
    public float scroll;

    Frame frame;

    protected final List<Widget> children = new ArrayList<>();
    private float contentWidth;
    private float contentHeight;
    private float[] columnWidth = new float[0];
    private float[] rowHeight = new float[0];

    public Panel() {
        width = 0.0f;
        height = 0.0f;
    }

    public static Panel column() {
        return new Panel();
    }

    public static Panel row() {
        Panel made = new Panel();
        made.direction = Direction.ROW;
        made.cross = Align.CENTER;
        return made;
    }

    public static Panel grid(int columns) {
        Panel made = new Panel();
        made.direction = Direction.GRID;
        made.columns = Math.max(1, columns);
        return made;
    }

    public static Panel even(int columns) {
        Panel made = grid(columns);
        made.uniform = true;
        return made;
    }

    public Panel padding(float padding) {
        this.padding = padding;
        return this;
    }

    public Panel spacing(float spacing) {
        this.spacing = spacing;
        return this;
    }

    public Panel cross(Align cross) {
        this.cross = cross;
        return this;
    }

    public Panel justify(Align justify) {
        this.justify = justify;
        return this;
    }

    public Panel background(float[] color) {
        this.background = color;
        return this;
    }

    public Panel outline(float[] color) {
        this.outline = color;
        return this;
    }

    public Panel scrolling() {
        this.scrollable = true;
        return this;
    }

    public <T extends Widget> T add(T child) {
        if (child.parent != null) {
            child.parent.children.remove(child);
        }
        child.parent = this;
        children.add(child);
        return child;
    }

    public Spacer gap(float pixels) {
        return add(new Spacer(pixels));
    }

    public void remove(Widget child) {
        if (children.remove(child)) {
            child.parent = null;
        }
    }

    public void clear() {
        for (Widget child : children) {
            child.parent = null;
        }
        children.clear();
        scroll = 0.0f;
    }

    public List<Widget> children() {
        return children;
    }

    public Frame frame() {
        Panel top = this;

        while (top.parent != null) {
            top = top.parent;
        }
        return top.frame;
    }

    public float contentHeight() {
        return contentHeight;
    }

    public float contentWidth() {
        return contentWidth;
    }

    public float overflow() {
        return Math.max(0.0f, contentHeight - height);
    }

    public void scrollBy(float amount) {
        scroll = Math.min(Math.max(scroll + amount, 0.0f), overflow());
    }

    public void reveal(Widget child) {
        if (scrollable) {
            float top = y + padding;
            float bottom = y + height - padding;

            if (child.y - scroll < top) {
                scroll = child.y - top;
            } else if (child.y + child.height - scroll > bottom) {
                scroll = child.y + child.height - bottom;
            }
            scroll = Math.min(Math.max(scroll, 0.0f), overflow());
        }
        if (parent != null) {
            parent.reveal(this);
        }
    }

    @Override
    public void translate() {
        super.translate();

        for (Widget child : children) {
            child.translate();
        }
    }

    @Override
    public void measure(Text text, Theme theme) {
        int count = 0;
        float along = 0.0f;
        float across = 0.0f;

        for (Widget child : children) {
            if (child.visible) {
                child.measure(text, theme);
                count++;
            }
        }

        if (direction == Direction.GRID) {
            measureGrid();
            for (float w : columnWidth) {
                along += w;
            }
            for (float h : rowHeight) {
                across += h;
            }
            along += spacing * Math.max(columnWidth.length - 1, 0);
            across += spacing * Math.max(rowHeight.length - 1, 0);
            contentWidth = along + padding * 2.0f;
            contentHeight = across + padding * 2.0f;
        } else {
            boolean column = direction == Direction.COLUMN;

            for (Widget child : children) {
                if (child.visible) {
                    along += column ? child.measuredHeight : child.measuredWidth;
                    across = Math.max(across, column ? child.measuredWidth : child.measuredHeight);
                }
            }
            along += spacing * Math.max(count - 1, 0);
            contentWidth = (column ? across : along) + padding * 2.0f;
            contentHeight = (column ? along : across) + padding * 2.0f;
        }

        float w = prefWidth > 0.0f ? prefWidth : contentWidth;

        if (maxWidth > 0.0f) {
            w = Math.min(w, maxWidth);
        }
        measuredWidth = Math.max(w, minWidth);
        measuredHeight = prefHeight > 0.0f ? prefHeight : contentHeight;
    }

    private void measureGrid() {
        int cols = Math.max(columns, 1);
        int visible = 0;

        for (Widget child : children) {
            if (child.visible) {
                visible++;
            }
        }

        int rows = (visible + cols - 1) / cols;

        if (columnWidth.length != cols) {
            columnWidth = new float[cols];
        }
        if (rowHeight.length != rows) {
            rowHeight = new float[rows];
        }
        Arrays.fill(columnWidth, 0.0f);
        Arrays.fill(rowHeight, 0.0f);

        int i = 0;

        for (Widget child : children) {
            if (!child.visible) {
                continue;
            }
            columnWidth[i % cols] = Math.max(columnWidth[i % cols], child.measuredWidth);
            rowHeight[i / cols] = Math.max(rowHeight[i / cols], child.measuredHeight);
            i++;
        }
    }

    @Override
    public void arrange(float x, float y, float width, float height) {
        super.arrange(x, y, width, height);

        float ix = x + padding;
        float iy = y + padding;
        float bar = scrollable && contentHeight > height + 0.5f ? 12.0f : 0.0f;
        float iw = Math.max(width - padding * 2.0f - bar, 0.0f);
        float ih = Math.max(height - padding * 2.0f, 0.0f);

        if (direction == Direction.GRID) {
            arrangeGrid(ix, iy, iw);
            return;
        }

        boolean column = direction == Direction.COLUMN;
        float used = 0.0f;
        float shares = 0.0f;
        int count = 0;

        for (Widget child : children) {
            if (child.visible) {
                used += column ? child.measuredHeight : child.measuredWidth;
                shares += child.grow;
                count++;
            }
        }
        used += spacing * Math.max(count - 1, 0);

        float room = column ? ih : iw;
        float extra = scrollable && column ? 0.0f : Math.max(room - used, 0.0f);
        float cursor = column ? iy : ix;

        if (shares <= 0.0f) {
            cursor += justify == Align.CENTER ? extra * 0.5f : justify == Align.END ? extra : 0.0f;
        }

        for (Widget child : children) {
            if (!child.visible) {
                child.hide();
                continue;
            }

            float main = (column ? child.measuredHeight : child.measuredWidth)
                    + (shares > 0.0f ? extra * child.grow / shares : 0.0f);
            Align how = child.align != null ? child.align : cross;
            float space = column ? iw : ih;
            float want = column ? child.measuredWidth : child.measuredHeight;
            float size = how == Align.FILL ? space : Math.min(want, space);
            float offset = how == Align.CENTER ? (space - size) * 0.5f : how == Align.END ? space - size : 0.0f;

            if (column) {
                child.arrange(ix + offset, cursor, size, main);
            } else {
                child.arrange(cursor, iy + offset, main, size);
            }
            cursor += main + spacing;
        }

        if (column) {
            contentHeight = used + padding * 2.0f;
        }
    }

    private void arrangeGrid(float ix, float iy, float iw) {
        int cols = columnWidth.length;
        float total = spacing * Math.max(cols - 1, 0);

        for (float w : columnWidth) {
            total += w;
        }

        float extra = cross == Align.FILL ? Math.max(iw - total, 0.0f) / Math.max(cols, 1) : 0.0f;

        if (uniform) {
            float even = (iw - spacing * Math.max(cols - 1, 0)) / Math.max(cols, 1);

            for (int c = 0; c < cols; c++) {
                columnWidth[c] = even;
            }
            extra = 0.0f;
        }
        int i = 0;
        float rowY = iy;
        float cellX = ix;

        for (Widget child : children) {
            if (!child.visible) {
                child.hide();
                continue;
            }

            int col = i % cols;
            int row = i / cols;

            if (col == 0) {
                cellX = ix;

                if (row > 0) {
                    rowY += rowHeight[row - 1] + spacing;
                }
            }

            float cellWidth = columnWidth[col] + extra;
            Align how = child.align != null ? child.align : cross;
            float w = how == Align.FILL ? cellWidth : Math.min(child.measuredWidth, cellWidth);
            float offset = how == Align.CENTER ? (cellWidth - w) * 0.5f : how == Align.END ? cellWidth - w : 0.0f;

            child.arrange(cellX + offset, rowY, w, rowHeight[row]);
            cellX += cellWidth + spacing;
            i++;
        }
    }

    @Override
    public Widget pick(float px, float py) {
        if (!visible || !contains(px, py)) {
            return null;
        }

        for (int i = children.size() - 1; i >= 0; i--) {
            Widget hit = children.get(i).pick(px, py + scroll);

            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    @Override
    public void collect(List<Widget> into) {
        if (!visible) {
            return;
        }
        for (Widget child : children) {
            child.collect(into);
        }
    }

    @Override
    public void update(Gui gui, float mouseX, float mouseY) {
        hovered = contains(mouseX, mouseY);
        boolean inside = hovered || !(scrollable || clip);

        for (Widget child : children) {
            if (child.visible) {
                child.update(gui, inside ? mouseX : -1e6f, inside ? mouseY + scroll : -1e6f);
            }
        }
    }

    @Override
    public void draw(Text text, Theme theme) {
        if (background != null) {
            fill(text, background);
        }
        if (outline != null) {
            border(text, outline, theme.border);
        }

        boolean clipping = scrollable || clip;

        if (clipping) {
            text.clip(x, y, width, height);
        }

        float ox = text.offsetX();
        float oy = text.offsetY();
        text.offset(ox, oy - scroll);

        for (Widget child : children) {
            if (!child.visible) {
                continue;
            }
            if (clipping && (child.y + child.height - scroll < y || child.y - scroll > y + height)) {
                child.hide();
                continue;
            }
            child.paint(text, theme);
        }

        text.offset(ox, oy);

        if (clipping) {
            text.unclip();
        }

        if (scrollable && overflow() > 0.5f) {
            float bar = Math.max(24.0f, height * height / contentHeight);
            float at = y + (height - bar) * (scroll / overflow());

            text.rect(x + width - 5.0f, y, 5.0f, height, theme.field);
            text.rect(x + width - 5.0f, at, 5.0f, bar, theme.frameBorder);
        }
    }

    @Override
    public void drawOver(Text text, Theme theme) {
        float ox = text.offsetX();
        float oy = text.offsetY();
        text.offset(ox, oy - scroll);

        for (Widget child : children) {
            if (child.visible && child.shownIn(text)) {
                child.drawOver(text, theme);
            }
        }
        text.offset(ox, oy);
    }
}
