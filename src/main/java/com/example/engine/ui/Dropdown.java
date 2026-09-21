package com.example.engine.ui;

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
        this.height = 32.0f;
    }

    public Dropdown add(String option) {
        options.add(option);
        return this;
    }

    public Dropdown onChange(Change change) {
        this.change = change;
        return this;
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

        text.rect(x, y, width, height, hovered ? theme.buttonHover : theme.button);
        border(text, theme.frameBorder, theme.border);
        text.draw(caption + ": " + value(), x + theme.padding, middle(text, scale), scale, theme.text);

        if (!open) {
            return;
        }

        for (int i = 0; i < options.size(); i++) {
            float rowY = y + height + i * height;
            float[] row = i == highlighted ? theme.buttonHover
                    : i == selected ? theme.buttonDown : theme.field;

            text.rect(x, rowY, width, height, row);
            text.draw(options.get(i), x + theme.padding, rowY + (height - text.height(scale)) * 0.5f,
                    scale, theme.text);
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
