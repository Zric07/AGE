package com.example.ui;

public class TextField extends Widget {
    public StringBuilder value = new StringBuilder();
    public String placeholder = "";
    public int maxLength = 64;
    public boolean focused;

    private float blink;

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
        focused = true;
        gui.focus(this);
    }

    @Override
    public void onCharacter(char character) {
        if (focused && character >= ' ' && value.length() < maxLength
                && FontAtlas.CHARS.indexOf(character) >= 0) {
            value.append(character);
        }
    }

    @Override
    public void onBackspace() {
        if (focused && value.length() > 0) {
            value.setLength(value.length() - 1);
        }
    }

    @Override
    public void update(Gui gui, float mouseX, float mouseY) {
        super.update(gui, mouseX, mouseY);
        blink += 0.016f;
    }

    @Override
    public void draw(Text text, Theme theme) {
        fill(text, theme.field);
        border(text, focused ? theme.fieldFocus : theme.frameBorder, theme.border);

        float scale = theme.scale;
        float ty = y + (height - text.height(scale)) * 0.5f;
        float tx = x + theme.padding;

        boolean empty = value.length() == 0;
        String shown = empty ? placeholder : value.toString();
        float[] color = empty ? theme.textOff : theme.text;

        float room = width - theme.padding * 2.0f;

        while (shown.length() > 1 && text.width(shown, scale) > room) {
            shown = shown.substring(1);
        }

        text.draw(shown, tx, ty, scale, color[0], color[1], color[2], color[3]);

        if (focused && ((int) (blink * 2.0f)) % 2 == 0) {
            float caret = tx + text.width(shown, scale);
            text.rect(caret, ty, 2.0f, text.height(scale),
                    theme.text[0], theme.text[1], theme.text[2], theme.text[3]);
        }
    }
}
