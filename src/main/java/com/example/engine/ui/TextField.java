package com.example.engine.ui;

public class TextField extends Widget {
    public StringBuilder value = new StringBuilder();
    public String placeholder = "";
    public int maxLength = 64;
    public boolean focused;

    public TextField text(String start) {
        value.setLength(0);
        value.append(start);
        return this;
    }

    public String text() {
        return value.toString();
    }

    public TextField placeholder(String placeholder) {
        this.placeholder = placeholder;
        return this;
    }

    @Override
    public void onClick(Gui gui) {
        gui.focus(this);
    }

    public void onCharacter(char character) {
        if (focused && value.length() < maxLength && FontAtlas.CHARS.indexOf(character) >= 0) {
            value.append(character);
        }
    }

    public void onBackspace() {
        if (focused && value.length() > 0) {
            value.setLength(value.length() - 1);
        }
    }

    @Override
    public void draw(Text text, Theme theme) {
        fill(text, theme.field);
        border(text, focused ? theme.fieldFocus : theme.frameBorder, theme.border);

        float scale = theme.scale;
        float tx = x + theme.padding;
        float ty = middle(text, scale);
        float room = width - theme.padding * 2.0f;

        boolean empty = value.length() == 0;
        String shown = empty ? placeholder : value.toString();

        while (shown.length() > 1 && text.width(shown, scale) > room) {
            shown = shown.substring(1);
        }

        text.draw(shown, tx, ty, scale, empty ? theme.textOff : theme.text);

        if (focused && System.currentTimeMillis() / 500 % 2 == 0) {
            float caret = empty ? tx : tx + text.width(shown, scale);
            text.rect(caret, ty, 2.0f, text.height(scale), theme.text);
        }
    }
}
