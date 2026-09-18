package com.example.ui;

public final class Radio extends Widget {
    public String caption;
    public RadioGroup group;
    public int value;

    public Radio(String caption, RadioGroup group, int value) {
        this.caption = caption;
        this.group = group;
        this.value = value;
        this.height = 22.0f;

        group.add(this);
    }

    public boolean selected() {
        return group.selected == value;
    }

    @Override
    public void onRelease(Gui gui) {
        if (hovered) {
            group.select(value);
        }
    }

    @Override
    public void draw(Text text, Theme theme) {
        float box = height - 8.0f;
        float bx = x;
        float by = y + 4.0f;

        float[] edge = hovered ? theme.fieldFocus : theme.frameBorder;

        text.rect(bx, by, box, box, theme.field[0], theme.field[1], theme.field[2], theme.field[3]);
        text.rect(bx, by, box, theme.border, edge[0], edge[1], edge[2], edge[3]);
        text.rect(bx, by + box - theme.border, box, theme.border, edge[0], edge[1], edge[2], edge[3]);
        text.rect(bx, by, theme.border, box, edge[0], edge[1], edge[2], edge[3]);
        text.rect(bx + box - theme.border, by, theme.border, box, edge[0], edge[1], edge[2], edge[3]);

        if (selected()) {
            float inset = 3.0f;
            text.rect(bx + inset, by + inset, box - inset * 2.0f, box - inset * 2.0f,
                    theme.mark[0], theme.mark[1], theme.mark[2], theme.mark[3]);
        }

        float[] color = enabled ? theme.text : theme.textOff;
        text.draw(caption, bx + box + theme.padding,
                y + (height - text.height(theme.scale)) * 0.5f, theme.scale,
                color[0], color[1], color[2], color[3]);
    }
}
