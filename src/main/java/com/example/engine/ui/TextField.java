package com.example.engine.ui;

public class TextField extends Widget {
    @Override
    public Pointer pointer() {
        return Pointer.TEXT;
    }

    public interface Done {
        void text(String value);
    }

    public StringBuilder value = new StringBuilder();
    public String placeholder = "";
    public String placeholderKey;
    public int maxLength = 64;
    public boolean typing;

    private Done done;
    private boolean wasTyping;

    public TextField text(String start) {
        value.setLength(0);
        value.append(start);
        return this;
    }

    public TextField onDone(Done done) {
        this.done = done;
        return this;
    }

    @Override
    public void update(Gui gui, float mouseX, float mouseY) {
        super.update(gui, mouseX, mouseY);

        if (wasTyping && !typing && done != null) {
            done.text(text());
        }
        wasTyping = typing;
    }

    public String text() {
        return value.toString();
    }

    public TextField placeholder(String placeholder) {
        this.placeholder = placeholder;
        return this;
    }

    public TextField hint(String key) {
        this.placeholderKey = key;
        translate();
        return this;
    }

    @Override
    public void translate() {
        super.translate();

        if (placeholderKey != null) {
            placeholder = Language.text(placeholderKey);
        }
    }

    @Override
    public boolean focusable() {
        return true;
    }

    @Override
    protected float naturalWidth(Text text, Theme theme) {
        return 220.0f;
    }

    @Override
    protected float naturalHeight(Text text, Theme theme) {
        return buttonHeight(text, theme);
    }

    @Override
    public void onClick(Gui gui) {
        gui.focus(this);
    }

    @Override
    public void activate(Gui gui) {
        gui.focus(typing ? null : this);
    }

    @Override
    public boolean cancel(Gui gui) {
        if (typing) {
            gui.focus(null);
            return true;
        }
        return false;
    }

    public void onCharacter(char character) {
        if (typing && value.length() < maxLength && FontAtlas.known(character)) {
            value.append(character);
        }
    }

    public void onBackspace() {
        if (typing && value.length() > 0) {
            value.setLength(value.length() - 1);
        }
    }

    @Override
    public void draw(Text text, Theme theme) {
        fill(text, theme.field);
        border(text, typing ? theme.fieldFocus : focused ? theme.focus : theme.frameBorder, theme.border);

        float scale = theme.scale;
        float tx = x + theme.padding;
        float ty = middle(text, scale);
        float room = width - theme.padding * 2.0f;

        boolean empty = value.length() == 0;
        String shown = empty ? text.fit(placeholder, room, scale) : value.toString();

        while (!empty && shown.length() > 1 && text.width(shown, scale) > room) {
            shown = shown.substring(1);
        }

        text.draw(shown, tx, ty, scale, empty ? theme.textOff : theme.text);

        if (typing && System.currentTimeMillis() / 500 % 2 == 0) {
            float caret = empty ? tx : tx + text.width(shown, scale);
            text.rect(caret, ty, 2.0f, text.height(scale), theme.text);
        }
    }
}
