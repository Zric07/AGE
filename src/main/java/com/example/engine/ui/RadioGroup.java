package com.example.engine.ui;

public class RadioGroup {
    public interface Change {
        void selected(int value);
    }

    public int selected;

    private Change change;

    public RadioGroup onChange(Change change) {
        this.change = change;
        return this;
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
