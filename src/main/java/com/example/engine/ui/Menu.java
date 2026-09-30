package com.example.engine.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

public final class Menu extends Widget {
    public interface Action {
        void run();
    }

    private static final class Item {
        final String key;
        final String hint;
        final Action action;
        final BooleanSupplier enabled;
        final BooleanSupplier checked;
        String caption;

        Item(String key, String caption, String hint, Action action, BooleanSupplier enabled, BooleanSupplier checked) {
            this.key = key;
            this.caption = caption;
            this.hint = hint;
            this.action = action;
            this.enabled = enabled;
            this.checked = checked;
        }

        boolean separator() {
            return action == null && caption.isEmpty();
        }

        boolean usable() {
            return action != null && (enabled == null || enabled.getAsBoolean());
        }
    }

    private final List<Item> items = new ArrayList<>();
    private boolean open;
    private int highlighted = -1;
    private float listWidth;

    public Menu(String caption) {
        this.caption = caption;
    }

    public Menu item(String key, Action action) {
        return item(key, "", action, null);
    }

    public Menu item(String key, String hint, Action action) {
        return item(key, hint, action, null);
    }

    public Menu item(String key, String hint, Action action, BooleanSupplier enabled) {
        items.add(new Item(key, Language.text(key), hint, action, enabled, null));
        return this;
    }

    public Menu text(String caption, Action action) {
        items.add(new Item(null, caption, "", action, null, null));
        return this;
    }

    public Menu toggle(String key, String hint, BooleanSupplier checked, Action action) {
        items.add(new Item(key, Language.text(key), hint, action, null, checked));
        return this;
    }

    public Menu separator() {
        items.add(new Item(null, "", "", null, null, null));
        return this;
    }

    public Menu clearItems() {
        items.clear();
        return this;
    }

    public int items() {
        return items.size();
    }

    public boolean open() {
        return open;
    }

    public void close() {
        open = false;
        highlighted = -1;
    }

    @Override
    public void translate() {
        super.translate();

        for (Item item : items) {
            if (item.key != null) {
                item.caption = Language.text(item.key);
            }
        }
    }

    @Override
    public boolean focusable() {
        return true;
    }

    @Override
    protected float naturalWidth(Text text, Theme theme) {
        return text.width(caption, theme.scale) + theme.padding * 2.0f;
    }

    @Override
    protected float naturalHeight(Text text, Theme theme) {
        return buttonHeight(text, theme);
    }

    @Override
    public boolean contains(float px, float py) {
        if (px >= x && px <= x + width && py >= y && py <= y + height) {
            return true;
        }
        return open && px >= x && px <= x + Math.max(listWidth, width) && py >= y + height && py <= y + height + listHeight();
    }

    @Override
    public void update(Gui gui, float mouseX, float mouseY) {
        super.update(gui, mouseX, mouseY);

        if (open) {
            int row = rowAt(mouseX, mouseY);

            if (row >= 0 || mouseY < y + height) {
                highlighted = row;
            }
        }
    }

    @Override
    public void onClick(Gui gui) {
        if (!open) {
            open = true;
            highlighted = -1;
            gui.popup(this);
            return;
        }

        int row = highlighted;
        close();
        gui.popup(null);

        if (row >= 0 && items.get(row).usable()) {
            items.get(row).action.run();
        }
    }

    @Override
    public void activate(Gui gui) {
        onClick(gui);
    }

    @Override
    public boolean adjust(Gui gui, int direction) {
        if (!open || items.isEmpty()) {
            return false;
        }

        int next = highlighted;

        for (int i = 0; i < items.size(); i++) {
            next = next < 0 ? (direction > 0 ? 0 : items.size() - 1) : (next + direction + items.size()) % items.size();

            if (items.get(next).usable()) {
                break;
            }
        }
        highlighted = next;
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
        fill(text, open || hovered || focused ? theme.buttonHover : theme.title);

        if (open) {
            text.rect(x, y + height - 3.0f, width, 3.0f, theme.accent);
        }
        label(text, theme, caption, theme.text);
    }

    @Override
    public void drawOver(Text text, Theme theme) {
        if (!open) {
            return;
        }

        float scale = theme.scale;
        float widest = width;
        float indent = 0.0f;

        for (Item item : items) {
            if (item.checked != null) {
                indent = text.height(scale) * 0.9f;
            }
        }

        for (Item item : items) {
            float hint = item.hint.isEmpty() ? 0.0f : text.width(item.hint, scale) + theme.padding * 2.0f;
            widest = Math.max(widest, text.width(item.caption, scale) + hint + indent + theme.padding * 4.0f);
        }
        listWidth = widest;

        float top = y + height;
        text.noClip(true);
        text.rect(x - 1.0f, top - 1.0f, listWidth + 2.0f, listHeight() + 2.0f, theme.frameBorder);
        float rowY = top;

        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            float rowHeight = rowHeight(item);

            if (item.separator()) {
                text.rect(x, rowY, listWidth, rowHeight, theme.field);
                text.rect(x + theme.padding, rowY + rowHeight * 0.5f, listWidth - theme.padding * 2.0f, 1.0f, theme.frameBorder);
                rowY += rowHeight;
                continue;
            }

            boolean usable = item.usable();
            text.rect(x, rowY, listWidth, rowHeight, i == highlighted && usable ? theme.buttonHover : theme.field);
            float ty = rowY + (rowHeight - text.height(scale)) * 0.5f;

            if (item.checked != null) {
                float box = indent * 0.6f;
                float bx = x + theme.padding * 1.2f;
                float by = rowY + (rowHeight - box) * 0.5f;
                text.rect(bx, by, box, box, theme.frameBorder);

                if (item.checked.getAsBoolean()) {
                    text.rect(bx + 2.0f, by + 2.0f, box - 4.0f, box - 4.0f, theme.accent);
                }
            }
            text.draw(item.caption, x + theme.padding * 1.5f + indent, ty, scale, usable ? theme.text : theme.textOff);

            if (!item.hint.isEmpty()) {
                float hintWidth = text.width(item.hint, scale);
                text.draw(item.hint, x + listWidth - theme.padding - hintWidth, ty, scale, theme.textOff);
            }
            rowY += rowHeight;
        }
        text.noClip(false);
    }

    private float rowHeight(Item item) {
        return item.separator() ? 9.0f : height;
    }

    private float listHeight() {
        float total = 0.0f;

        for (Item item : items) {
            total += rowHeight(item);
        }
        return total;
    }

    private int rowAt(float px, float py) {
        if (px < x || px > x + Math.max(listWidth, width) || py < y + height) {
            return -1;
        }

        float rowY = y + height;

        for (int i = 0; i < items.size(); i++) {
            float rowHeight = rowHeight(items.get(i));

            if (py >= rowY && py < rowY + rowHeight) {
                return items.get(i).separator() ? -1 : i;
            }
            rowY += rowHeight;
        }
        return -1;
    }
}
