package com.example.ui;

public class Checkbox extends Widget {
    public interface Change {
        void changed(boolean checked);
    }

    public String caption;
    public boolean checked;

    private Change change;

    public Checkbox(String caption) {
        this.caption = caption;
        this.height = 28.0f;
    }

    public Checkbox checked(boolean checked) {
        this.checked = checked;
        return this;
    }

    public Checkbox onChange(Change change) {
        this.change = change;
        return this;
    }

    @Override
    public void onRelease(Gui gui) {
        if (!hovered) {
            return;
        }

        checked = !checked;

        if (change != null) {
            change.changed(checked);
        }
    }

    @Override
    public void draw(Text text, Theme theme) {
        float box = height - 6.0f;
        float bx = x;
        float by = y + 3.0f;

        text.rect(bx, by, box, box, theme.field[0], theme.field[1], theme.field[2], theme.field[3]);

        float[] edge = hovered ? theme.fieldFocus : theme.frameBorder;
        text.rect(bx, by, box, theme.border, edge[0], edge[1], edge[2], edge[3]);
        text.rect(bx, by + box - theme.border, box, theme.border, edge[0], edge[1], edge[2], edge[3]);
        text.rect(bx, by, theme.border, box, edge[0], edge[1], edge[2], edge[3]);
        text.rect(bx + box - theme.border, by, theme.border, box, edge[0], edge[1], edge[2], edge[3]);

        if (checked) {
            float inset = 4.0f;
            text.rect(bx + inset, by + inset, box - inset * 2.0f, box - inset * 2.0f,
                    theme.mark[0], theme.mark[1], theme.mark[2], theme.mark[3]);
        }

        float[] color = enabled ? theme.text : theme.textOff;
        text.draw(caption, bx + box + theme.padding,
                y + (height - text.height(theme.scale)) * 0.5f, theme.scale,
                color[0], color[1], color[2], color[3]);
    }
}
