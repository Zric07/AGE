package com.example.ui;

import java.util.ArrayList;
import java.util.List;

public class RadioGroup {
    public interface Change {
        void selected(int value);
    }

    public int selected;

    private final List<Radio> options = new ArrayList<>();
    private Change change;

    public RadioGroup onChange(Change change) {
        this.change = change;
        return this;
    }

    public void add(Radio option) {
        options.add(option);
    }

    public List<Radio> options() {
        return options;
    }

    public void select(int value) {
        if (selected == value) {
            return;
        }

        selected = value;

        if (change != null) {
            change.selected(value);
        }
    }
}
