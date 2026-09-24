package com.example.engine.ui;

import java.util.ArrayList;
import java.util.List;

public final class Dropdown extends Widget {
    public interface Change {
        void selected(int index, String option);
    }

    private final List<String> options = new ArrayList<>();
    private final List<String> keys = new ArrayList<>();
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
        keys.add(null);
        return this;
    }

    public Dropdown addKey(String key) {
        options.add(Language.text(key));
        keys.add(key);
        return this;
    }

    public Dropdown clearOptions() {
        options.clear();
        keys.clear();
        selected = 0;
        return this;
    }

    public Dropdown onChange(Change change) {
        this.change = change;
        return this;
    }

    public int selected() {
        return selected;
    }

    public int count() {
        return options.size();
    }

    public String value() {
        return options.isEmpty() ? "" : options.get(selected);
    }

    public Dropdown choose(int index) {
        if (index >= 0 && index < options.size()) {
            selected = index;
        }
        return this;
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

    public void close() {
        open = false;
        highlighted = -1;
    }

    public float openHeight() {
        return open ? height + options.size() * height : height;
    }

    public void highlight(int direction) {
        int start = highlighted < 0 ? selected : highlighted;
        highlighted = Math.min(Math.max(start + direction, 0), options.size() - 1);
    }

    @Override
    public void translate() {
        super.translate();

        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i) != null) {
                options.set(i, Language.text(keys.get(i)));
            }
        }
    }

    @Override
    public boolean focusable() {
        return true;
    }

    @Override
    protected float naturalWidth(Text text, Theme theme) {
        float widest = 0.0f;

        for (String option : options) {
            widest = Math.max(widest, text.width(option, theme.scale));
        }
        return text.width(caption + ": ", theme.scale) + widest + theme.padding * 4.0f;
    }

    @Override
    protected float naturalHeight(Text text, Theme theme) {
        return buttonHeight(text, theme);
    }

    @Override
    public boolean contains(float px, float py) {
        return px >= x && px <= x + width && py >= y && py <= y + openHeight();
    }

    @Override
    public void update(Gui gui, float mouseX, float mouseY) {
        super.update(gui, mouseX, mouseY);

        if (open && contains(mouseX, mouseY)) {
            highlighted = rowAt(mouseY - y);
        }
    }

    @Override
    public void onClick(Gui gui) {
        if (!open) {
            open = true;
            highlighted = selected;
            gui.popup(this);
            return;
        }

        if (highlighted >= 0) {
            select(highlighted);
        }
        close();
        gui.popup(null);
    }

    @Override
    public void activate(Gui gui) {
        onClick(gui);
    }

    @Override
    public boolean adjust(Gui gui, int direction) {
        if (open) {
            highlight(direction);
        } else if (!options.isEmpty()) {
            select((selected + direction + options.size()) % options.size());
        }
        return true;
    }

    @Override
    public boolean cancel(Gui gui) {
        if (open) {
            close();
            gui.popup(null);
            return true;
        }
        return false;
    }

    @Override
    public void draw(Text text, Theme theme) {
        float scale = theme.scale;

        text.rect(x, y, width, height, hovered || focused ? theme.buttonHover : theme.button);
        text.outline(x, y, width, height, focused ? theme.focus : theme.frameBorder, theme.border);

        String head = caption.isEmpty() ? "" : caption + ": ";
        float arrow = text.width("v", scale);

        text.draw(head, x + theme.padding, middle(text, scale), scale, theme.textOff);
        text.draw(text.fit(value(), width - theme.padding * 3.0f - text.width(head, scale) - arrow, scale),
                x + theme.padding + text.width(head, scale), middle(text, scale), scale, theme.text);
        text.draw("v", x + width - theme.padding - arrow, middle(text, scale), scale, open ? theme.mark : theme.textOff);
    }

    @Override
    public void drawOver(Text text, Theme theme) {
        if (!open) {
            return;
        }

        float scale = theme.scale;
        text.noClip(true);
        text.rect(x - 1.0f, y + height - 1.0f, width + 2.0f, options.size() * height + 2.0f, theme.frameBorder);

        for (int i = 0; i < options.size(); i++) {
            float rowY = y + height + i * height;
            float[] row = i == highlighted ? theme.buttonHover : i == selected ? theme.title : theme.field;

            text.rect(x, rowY, width, height, row);

            if (i == selected) {
                text.rect(x, rowY, 3.0f, height, theme.accent);
            }
            text.draw(options.get(i), x + theme.padding, rowY + (height - text.height(scale)) * 0.5f, scale, theme.text);
        }
        text.noClip(false);
    }

    private int rowAt(float localY) {
        if (localY < height) {
            return -1;
        }

        int row = (int) ((localY - height) / height);
        return row >= 0 && row < options.size() ? row : -1;
    }
}
