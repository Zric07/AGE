package com.example.engine.ui;

import java.util.Locale;

public final class ValueField extends TextField {
    public interface Commit {
        void value(float value);
    }

    private Commit commit;
    private boolean wasTyping;
    private float shown;

    public ValueField(float value) {
        show(value);
        maxLength = 16;
    }

    public ValueField onCommit(Commit commit) {
        this.commit = commit;
        return this;
    }

    public ValueField show(float value) {
        if (!typing) {
            shown = value;
            text(format(value));
        }
        return this;
    }

    public float value() {
        return shown;
    }

    @Override
    public void onCharacter(char character) {
        if (Character.isDigit(character) || character == '.' || character == ',' || character == '-' || character == '+') {
            super.onCharacter(character);
        }
    }

    @Override
    public void update(Gui gui, float mouseX, float mouseY) {
        super.update(gui, mouseX, mouseY);

        if (wasTyping && !typing) {
            finish();
        }
        wasTyping = typing;
    }

    @Override
    protected float naturalWidth(Text text, Theme theme) {
        return 70.0f;
    }

    private void finish() {
        try {
            float value = Float.parseFloat(text().trim().replace(',', '.'));

            if (Float.isFinite(value)) {
                shown = value;

                if (commit != null) {
                    commit.value(value);
                }
            }
        } catch (NumberFormatException broken) {
            text(format(shown));
            return;
        }
        text(format(shown));
    }

    public static String format(float value) {
        String text = String.format(Locale.ROOT, "%.3f", value);

        while (text.endsWith("0") && !text.endsWith(".0")) {
            text = text.substring(0, text.length() - 1);
        }
        return text.equals("-0.0") ? "0.0" : text;
    }
}
