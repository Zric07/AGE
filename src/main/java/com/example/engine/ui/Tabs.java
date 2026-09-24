package com.example.engine.ui;

import java.util.ArrayList;
import java.util.List;

public final class Tabs extends Panel {
    public interface Change {
        void selected(int index);
    }

    private final Panel header = Panel.row();
    private final List<Panel> pages = new ArrayList<>();
    private final List<Button> buttons = new ArrayList<>();
    private int selected;
    private Change change;

    public Tabs() {
        spacing = 14.0f;
        header.spacing = 4.0f;
        header.cross = Align.FILL;
        add(header);
    }

    public Panel page(String key) {
        int index = pages.size();
        Button button = header.add(new Button("").onPress(() -> select(index)));

        button.key(key);
        Panel page = add(new Panel());

        button.grow = 1.0f;
        button.prefWidth = 1.0f;
        page.grow = 1.0f;
        page.visible = index == selected;
        button.selected = index == selected;
        buttons.add(button);
        pages.add(page);
        return page;
    }

    public Tabs onChange(Change change) {
        this.change = change;
        return this;
    }

    public int selected() {
        return selected;
    }

    public int count() {
        return pages.size();
    }

    public Panel current() {
        return pages.isEmpty() ? null : pages.get(selected);
    }

    public Button tab(int index) {
        return buttons.get(index);
    }

    public void select(int index) {
        if (index < 0 || index >= pages.size()) {
            return;
        }

        selected = index;

        for (int i = 0; i < pages.size(); i++) {
            pages.get(i).visible = i == index;
            buttons.get(i).selected = i == index;
        }
        if (change != null) {
            change.selected(index);
        }
    }

    public void next(int direction) {
        if (!pages.isEmpty()) {
            select((selected + direction + pages.size()) % pages.size());
        }
    }
}
