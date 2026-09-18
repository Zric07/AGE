package com.example.ui;

import java.util.ArrayList;
import java.util.List;

public final class Dropdown extends Widget {
    public interface Change {
        void selected(int index, String option);
    }

    public String caption;

    private final List<String> options = new ArrayList<>();
    private int selected;
    private boolean open;
    private int highlighted = -1;
    private Change change;

    public Dropdown(String caption) {
        this.caption = caption;
        this.height = 26.0f;
    }

    public Dropdown add(String option) {
        options.add(option);
        return this;
    }

    public Dropdown onChange(Change change) {
        this.change = change;
        return this;
    }

    public List<String> options() {
        return options;
    }

    public int selected() {
        return selected;
    }

    public String value() {
        return options.isEmpty() ? "" : options.get(selected);
    }

    public Dropdown select(int index) {
        if (index < 0 || index >= options.size() || index == selected) {
            return this;
        }

        selected = index;

        if (change != null) {
            change.selected(index, options.get(index));
        }
        return this;
    }

    public boolean open() {
        return open;
    }

    public float openHeight() {
        return open ? height + options.size() * height : height;
    }

    @Override
    public boolean contains(float px, float py) {
        return px >= x && px <= x + width && py >= y && py <= y + openHeight();
    }

    @Override
    public void update(Gui gui, float mouseX, float mouseY) {
        super.update(gui, mouseX, mouseY);
        highlighted = open ? rowAt(mouseY - y) : -1;
    }

    @Override
    public void onClick(Gui gui) {
        if (!open) {
            open = true;
            return;
        }

        if (highlighted >= 0) {
            select(highlighted);
        }
        open = false;
    }

    @Override
    public void draw(Text text, Theme theme) {
        float scale = theme.scale;
        float[] face = hovered ? theme.buttonHover : theme.button;

        text.rect(x, y, width, height, face[0], face[1], face[2], face[3]);
        border(text, theme.frameBorder, theme.border);

        String shown = caption + ": " + value();
        text.draw(shown, x + theme.padding, y + (height - text.height(scale)) * 0.5f, scale,
                theme.text[0], theme.text[1], theme.text[2], theme.text[3]);

        if (!open) {
            return;
        }

        for (int i = 0; i < options.size(); i++) {
            float rowY = y + height + i * height;
            float[] row = i == highlighted ? theme.buttonHover
                    : i == selected ? theme.buttonDown : theme.field;

            text.rect(x, rowY, width, height, row[0], row[1], row[2], row[3]);
            text.draw(options.get(i), x + theme.padding,
                    rowY + (height - text.height(scale)) * 0.5f, scale,
                    theme.text[0], theme.text[1], theme.text[2], theme.text[3]);
        }
    }

    private int rowAt(float localY) {
        if (localY < height) {
            return -1;
        }

        int row = (int) ((localY - height) / height);
        return row >= 0 && row < options.size() ? row : -1;
    }
}
