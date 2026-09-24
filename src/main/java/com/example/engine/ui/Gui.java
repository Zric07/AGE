package com.example.engine.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.example.engine.render.Shader;

public class Gui {
    public final Theme theme = new Theme();
    public float userScale = 1.0f;
    private final List<Consumer<Text>> painters = new ArrayList<>();

    private Text text;
    private final List<Frame> frames = new ArrayList<>();
    private final List<Widget> candidates = new ArrayList<>();

    private Widget pressed;
    private Frame dragged;
    private TextField typing;
    private Widget focus;
    private Widget popup;
    private boolean showFocus;

    private boolean wasDown;
    private float mouseX;
    private float mouseY;
    private float scale = 1.0f;
    private float screenWidth = 1280.0f;
    private float screenHeight = 720.0f;

    public void paintUnder(Consumer<Text> painter) {
        painters.add(painter);
    }

    public void init(Shader shader) {
        text = new Text();
        text.init(shader);
    }

    public Text text() {
        if (text == null) {
            text = Text.measuring();
        }
        return text;
    }

    public Frame add(Frame frame) {
        frames.add(frame);
        return frame;
    }

    public void remove(Frame frame) {
        frames.remove(frame);
    }

    public List<Frame> frames() {
        return frames;
    }

    public float scale() {
        return scale;
    }

    public float screenWidth() {
        return screenWidth;
    }

    public float screenHeight() {
        return screenHeight;
    }

    public void focus(TextField field) {
        if (typing != null) {
            typing.typing = false;
        }

        typing = field;

        if (field != null) {
            field.typing = true;
            focusOn(field);
        }
    }

    public TextField typing() {
        return typing;
    }

    public void popup(Widget widget) {
        popup = widget;
    }

    public Widget popup() {
        return popup;
    }

    public Widget focused() {
        return focus;
    }

    public boolean showsFocus() {
        return showFocus;
    }

    public void focusOn(Widget widget) {
        if (focus != null) {
            focus.focused = false;
        }

        focus = widget;

        if (widget != null) {
            widget.focused = true;

            if (widget.parent != null) {
                widget.parent.reveal(widget);
            }
        }
    }

    public boolean overUi() {
        return popup != null || dragged != null || wantsMouse(mouseX, mouseY);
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

            if (!frame.visible || !frame.contains(mouseX, mouseY)) {
                continue;
            }

            Widget hit = frame.pick(mouseX, mouseY);
            Panel panel = hit != null ? hit.parent : null;

            while (panel != null && !panel.scrollable) {
                panel = panel.parent;
            }

            if (panel == null && frame.scrollable) {
                panel = frame.body;
            }

            if (panel != null) {
                panel.scrollBy(-amount * 24.0f);
                frame.scroll = frame.body.scroll;
                return;
            }
        }
    }

    public void screen(int width, int height) {
        scale = Math.max(userScale * Math.max(1.0f, height / 1080.0f), 0.5f);
        screenWidth = width / scale;
        screenHeight = height / scale;
        text().density(scale);

        for (Frame frame : frames) {
            if (frame.fullscreen) {
                frame.at(0.0f, 0.0f);
                frame.width = screenWidth;
                frame.height = screenHeight;
            }

            frame.layout(text(), theme);

            if (!frame.fullscreen && frame.anchorX >= 0.0f) {
                frame.at((screenWidth - frame.width) * frame.anchorX, (screenHeight - frame.height) * frame.anchorY);
            }
        }
    }

    public void update(float pixelX, float pixelY, boolean mouseDown) {
        float x = pixelX / scale;
        float y = pixelY / scale;

        if (Math.abs(x - mouseX) + Math.abs(y - mouseY) > 2.0f) {
            showFocus = false;
        }

        mouseX = x;
        mouseY = y;

        for (Frame frame : frames) {
            if (frame.visible) {
                frame.update(this, mouseX, mouseY);
            }
        }

        if (popup != null) {
            float[] local = local(popup, mouseX, mouseY);

            if (local == null || !popup.visible) {
                closePopup();
            } else {
                popup.update(this, local[0], local[1]);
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
        if (typing != null) {
            typing.onCharacter(character);
        }
    }

    public void backspace() {
        if (typing != null) {
            typing.onBackspace();
        }
    }

    public List<Widget> focusables() {
        candidates.clear();

        for (int i = frames.size() - 1; i >= 0; i--) {
            Frame frame = frames.get(i);

            if (!frame.visible) {
                continue;
            }
            frame.collect(candidates);

            if (frame.fullscreen && frame.opaque()) {
                break;
            }
        }
        return candidates;
    }

    public boolean ensureFocus() {
        List<Widget> all = focusables();

        if (focus != null && all.contains(focus)) {
            return true;
        }

        Widget first = null;
        float[] best = null;

        for (Widget candidate : all) {
            float[] at = absolute(candidate);

            if (at != null && (best == null || at[1] < best[1] - 1.0f || Math.abs(at[1] - best[1]) <= 1.0f && at[0] < best[0])) {
                best = at;
                first = candidate;
            }
        }

        focusOn(first);
        return first != null;
    }

    public void navigate(int dx, int dy) {
        showFocus = true;

        if (!ensureFocus() || dx == 0 && dy == 0) {
            return;
        }

        float[] from = absolute(focus);
        Widget best = null;
        float bestAlong = Float.MAX_VALUE;
        float bestAcross = Float.MAX_VALUE;

        for (Widget candidate : candidates) {
            float[] to = candidate == focus || from == null ? null : absolute(candidate);

            if (to == null) {
                continue;
            }

            float along = dx != 0
                    ? (dx > 0 ? to[0] - (from[0] + from[2]) : from[0] - (to[0] + to[2]))
                    : (dy > 0 ? to[1] - (from[1] + from[3]) : from[1] - (to[1] + to[3]));
            float centre = dx != 0
                    ? (to[0] + to[2] * 0.5f - from[0] - from[2] * 0.5f) * dx
                    : (to[1] + to[3] * 0.5f - from[1] - from[3] * 0.5f) * dy;

            if (centre <= 1.0f || along < -Math.min(from[dx != 0 ? 2 : 3], to[dx != 0 ? 2 : 3]) * 0.5f) {
                continue;
            }

            along = Math.max(along, 0.0f);

            float across = dx != 0
                    ? Math.max(0.0f, Math.max(to[1] - (from[1] + from[3]), from[1] - (to[1] + to[3])))
                    : Math.max(0.0f, Math.max(to[0] - (from[0] + from[2]), from[0] - (to[0] + to[2])));
            float slack = 8.0f;

            if (along < bestAlong - slack || along <= bestAlong + slack && across < bestAcross) {
                bestAlong = Math.min(bestAlong, along);
                bestAcross = across;
                best = candidate;
            }
        }

        if (best != null) {
            focusOn(best);
        }
    }

    public void activate() {
        showFocus = true;

        if (popup != null) {
            popup.activate(this);
        } else if (ensureFocus()) {
            focus.activate(this);
        }
    }

    public void adjust(int direction) {
        showFocus = true;

        if (popup != null) {
            popup.adjust(this, direction);
        } else if (ensureFocus() && !focus.adjust(this, direction)) {
            navigate(direction, 0);
        }
    }

    public void vertical(int direction) {
        showFocus = true;

        if (popup != null) {
            popup.adjust(this, direction);
        } else {
            navigate(0, direction);
        }
    }

    public boolean cancel() {
        if (popup != null) {
            return popup.cancel(this);
        }
        return typing != null && typing.cancel(this);
    }

    public boolean cycleTabs(int direction) {
        Tabs tabs = null;

        for (Panel p = focus != null ? focus.parent : null; p != null && tabs == null; p = p.parent) {
            if (p instanceof Tabs) {
                tabs = (Tabs) p;
            }
        }

        for (int i = frames.size() - 1; i >= 0 && tabs == null; i--) {
            if (frames.get(i).visible) {
                tabs = findTabs(frames.get(i).body);
            }
        }

        if (tabs == null) {
            return false;
        }

        tabs.next(direction);

        if (showFocus) {
            focusOn(tabs.tab(tabs.selected()));
        }
        return true;
    }

    public void translate() {
        for (Frame frame : frames) {
            frame.translate();
        }
    }

    public float[] absolute(Widget widget) {
        float ax = widget.x;
        float ay = widget.y;
        Frame owner = null;

        for (Panel p = widget.parent; p != null; p = p.parent) {
            ay -= p.scroll;

            if (p.parent == null) {
                owner = p.frame;
            }
        }

        if (owner == null) {
            for (Frame frame : frames) {
                if (frame.children().contains(widget)) {
                    owner = frame;
                }
            }
        }

        return owner == null ? null : new float[] { owner.x + ax, owner.y + ay, widget.width, widget.height };
    }

    public void draw(int pixelWidth, int pixelHeight) {
        Text t = text();

        t.density(scale);
        t.begin(Math.max(1, Math.round(pixelWidth / scale)), Math.max(1, Math.round(pixelHeight / scale)));

        for (int i = 0; i < painters.size(); i++) {
            painters.get(i).accept(t);
        }

        for (Frame frame : frames) {
            if (frame.visible) {
                frame.paint(t, theme);
            }
        }

        for (Frame frame : frames) {
            if (frame.visible) {
                frame.drawOver(t, theme);
            }
        }

        if (showFocus && focus != null && focus.shownIn(t) && popup == null) {
            t.outline(focus.screenX() - 3.0f, focus.screenY() - 3.0f, focus.width + 6.0f, focus.height + 6.0f,
                    theme.focus, 2.0f);
        }

        t.end();
    }

    public void destroy() {
        if (text != null) {
            text.destroy();
        }
    }

    private Tabs findTabs(Panel panel) {
        if (!panel.visible) {
            return null;
        }
        if (panel instanceof Tabs) {
            return (Tabs) panel;
        }
        for (Widget child : panel.children()) {
            if (child instanceof Panel) {
                Tabs found = findTabs((Panel) child);

                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private float[] local(Widget widget, float px, float py) {
        float[] at = absolute(widget);

        if (at == null) {
            return null;
        }
        return new float[] { px - at[0] + widget.x, py - at[1] + widget.y };
    }

    private void closePopup() {
        if (popup != null) {
            popup.cancel(this);
        }
        popup = null;
    }

    private void press(float mouseX, float mouseY) {
        if (popup != null) {
            float[] local = local(popup, mouseX, mouseY);

            if (local != null && popup.contains(local[0], local[1])) {
                pressed = popup;
                popup.onClick(this);
                return;
            }
            closePopup();
        }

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

                if (child.focusable()) {
                    focusOn(child);
                }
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
