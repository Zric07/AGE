package com.example.engine.ui;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.render.Shader;

public class Gui {
    public final Theme theme = new Theme();

    private final Text text = new Text();
    private final List<Frame> frames = new ArrayList<>();

    private Widget pressed;
    private Frame dragged;
    private TextField focused;

    private boolean wasDown;
    private float mouseX;
    private float mouseY;

    public void init(Shader shader) {
        text.init(shader);
    }

    public Frame add(Frame frame) {
        frames.add(frame);
        return frame;
    }

    public void focus(TextField field) {
        if (focused != null) {
            focused.focused = false;
        }

        focused = field;

        if (field != null) {
            field.focused = true;
        }
    }

    public boolean wantsMouse(float mouseX, float mouseY) {
        for (Frame frame : frames) {
            if (frame.visible && frame.contains(mouseX, mouseY)) {
                return true;
            }
        }
        return false;
    }

    public void scroll(float amount) {
        for (int i = frames.size() - 1; i >= 0; i--) {
            Frame frame = frames.get(i);

            if (frame.visible && frame.scrollable && frame.contains(mouseX, mouseY)) {
                frame.scrollBy(-amount * 24.0f);
                return;
            }
        }
    }

    public void screen(int width, int height) {
        for (Frame frame : frames) {
            if (frame.fullscreen) {
                frame.at(0.0f, 0.0f);
                frame.width = width;
                frame.height = height;
            } else if (frame.anchorX >= 0.0f) {
                frame.at((width - frame.width) * frame.anchorX,
                        (height - frame.height) * frame.anchorY);
            }

            frame.layout();
        }
    }

    public void update(float mouseX, float mouseY, boolean mouseDown) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;

        for (Frame frame : frames) {
            if (frame.visible) {
                frame.update(this, mouseX, mouseY);
            }
        }

        if (dragged != null) {
            dragged.drag(mouseX, mouseY);
        }

        if (mouseDown && !wasDown) {
            press(mouseX, mouseY);
        } else if (!mouseDown && wasDown) {
            release();
        }

        wasDown = mouseDown;
    }

    public void type(char character) {
        if (focused != null) {
            focused.onCharacter(character);
        }
    }

    public void backspace() {
        if (focused != null) {
            focused.onBackspace();
        }
    }

    public void draw(int screenWidth, int screenHeight) {
        text.begin(screenWidth, screenHeight);

        for (Frame frame : frames) {
            if (frame.visible) {
                frame.draw(text, theme);
            }
        }

        text.end();
    }

    public void destroy() {
        text.destroy();
    }

    private void press(float mouseX, float mouseY) {
        for (int i = frames.size() - 1; i >= 0; i--) {
            Frame frame = frames.get(i);

            if (!frame.visible || !frame.contains(mouseX, mouseY)) {
                continue;
            }

            Widget child = frame.pick(mouseX, mouseY);

            if (child != null) {
                if (!(child instanceof TextField)) {
                    focus(null);
                }

                pressed = child;
                child.onClick(this);
                return;
            }

            if (frame.startDrag(mouseX, mouseY)) {
                dragged = frame;
                break;
            }

            if (frame.opaque()) {
                break;
            }
        }

        focus(null);
    }

    private void release() {
        if (pressed != null) {
            pressed.onRelease(this);
            pressed = null;
        }

        if (dragged != null) {
            dragged.endDrag();
            dragged = null;
        }
    }
}
