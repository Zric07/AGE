package com.example.engine.ui;

public final class Splitter extends Widget {
    public interface Move {
        void moved(float mouseX, float mouseY);
    }

    private final boolean across;
    private boolean dragging;
    private Move move;

    public Splitter(boolean across) {
        this.across = across;
        this.width = across ? 6.0f : 60.0f;
        this.height = across ? 60.0f : 6.0f;
    }

    public Splitter onMove(Move move) {
        this.move = move;
        return this;
    }

    public boolean dragging() {
        return dragging;
    }

    @Override
    public Pointer pointer() {
        return across ? Pointer.ACROSS : Pointer.UPDOWN;
    }

    @Override
    public void onClick(Gui gui) {
        dragging = true;
    }

    @Override
    public void onRelease(Gui gui) {
        dragging = false;
    }

    @Override
    public void update(Gui gui, float mouseX, float mouseY) {
        super.update(gui, mouseX, mouseY);

        if (dragging && move != null) {
            move.moved(gui.mouseX(), gui.mouseY());
        }
    }

    @Override
    public void draw(Text text, Theme theme) {
        float[] colour = dragging ? theme.accent : hovered ? theme.buttonHover : null;

        if (colour == null) {
            return;
        }
        if (across) {
            text.rect(x + width * 0.5f - 1.0f, y, 2.0f, height, colour);
        } else {
            text.rect(x, y + height * 0.5f - 1.0f, width, 2.0f, colour);
        }
    }
}
