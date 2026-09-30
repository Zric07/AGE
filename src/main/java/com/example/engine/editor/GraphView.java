package com.example.engine.editor;

import java.util.List;

import com.example.engine.model.AnimationGraph;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Text;
import com.example.engine.ui.Theme;
import com.example.engine.ui.Widget;

final class GraphView extends Widget {
    static final float NODE_W = 170.0f;
    static final float NODE_H = 48.0f;
    static final float ANY_X = 20.0f;
    static final float ANY_Y = 20.0f;
    private static final float GRID = 10.0f;
    private static final float[] DOT = { 1.0f, 1.0f, 1.0f, 0.06f };
    private static final float[] LINE = { 0.62f, 0.66f, 0.74f, 0.9f };
    private static final float[] ACTIVE = { 0.35f, 0.9f, 0.45f, 1.0f };
    private static final float[] FADING = { 1.0f, 0.7f, 0.25f, 1.0f };
    private static final float[] ANY_FILL = { 0.20f, 0.16f, 0.26f, 1.0f };
    private static final float[] RUBBER = { 1.0f, 1.0f, 1.0f, 0.8f };

    interface Listener {
        void selected(Object item);

        void changing();

        void changed();
    }

    private final Listener listener;
    private AnimationGraph.Layer layer;
    private Object selected;
    private float panX = 40.0f;
    private float panY = 20.0f;
    private float zoom = 1.0f;
    private float mouseX;
    private float mouseY;
    private boolean linking;
    private boolean dragging;
    private boolean panning;
    private boolean moved;
    private boolean announced;
    private String linkFrom;
    private AnimationGraph.State dragged;
    private float grabX;
    private float grabY;
    private float grabPanX;
    private float grabPanY;
    private String current;
    private String previous;
    private float blend = 1.0f;
    boolean linkKey;
    private boolean fitPending = true;
    private boolean autoFit = true;
    private float fittedWidth;
    private float fittedHeight;

    GraphView(Listener listener) {
        this.listener = listener;
    }

    void layer(AnimationGraph.Layer wanted) {
        if (wanted != layer) {
            fitPending = true;
            autoFit = true;
        }
        layer = wanted;
    }

    void fit() {
        fitPending = true;
        autoFit = true;
    }

    private void fitNow() {
        fitPending = false;
        fittedWidth = width;
        fittedHeight = height;

        if (layer == null || width < 50.0f || height < 50.0f) {
            return;
        }

        float left = ANY_X;
        float top = ANY_Y;
        float right = ANY_X + NODE_W;
        float bottom = ANY_Y + NODE_H;

        for (AnimationGraph.State state : layer.states) {
            left = Math.min(left, state.x);
            top = Math.min(top, state.y - 20.0f);
            right = Math.max(right, state.x + NODE_W);
            bottom = Math.max(bottom, state.y + NODE_H);
        }

        float spanX = right - left + 60.0f;
        float spanY = bottom - top + 60.0f;
        zoom = Math.max(0.4f, Math.min(1.0f, Math.min(width / spanX, height / spanY)));
        panX = (width - (right - left) * zoom) * 0.5f - left * zoom;
        panY = (height - (bottom - top) * zoom) * 0.5f - top * zoom;
    }

    void select(Object item) {
        selected = item;
    }

    Object selection() {
        return selected;
    }

    void live(String now, String before, float amount) {
        current = now;
        previous = before;
        blend = amount;
    }

    void zoomAt(float amount) {
        autoFit = false;
        float old = zoom;
        zoom = Math.max(0.4f, Math.min(2.0f, zoom * amount));
        float localX = mouseX - x;
        float localY = mouseY - y;
        panX = localX - (localX - panX) * zoom / old;
        panY = localY - (localY - panY) * zoom / old;
    }

    boolean contains(float px) {
        return px >= x && px <= x + width;
    }

    float[] centre() {
        return new float[] { (width * 0.5f - panX) / zoom, (height * 0.5f - panY) / zoom };
    }

    @Override
    protected float naturalWidth(Text text, Theme theme) {
        return 400.0f;
    }

    @Override
    protected float naturalHeight(Text text, Theme theme) {
        return 300.0f;
    }

    @Override
    public boolean focusable() {
        return false;
    }

    @Override
    public void update(Gui gui, float mx, float my) {
        super.update(gui, mx, my);
        mouseX = mx;
        mouseY = my;

        if (dragging && dragged != null) {
            float nx = grabX + (mx - grabPanX) / zoom;
            float ny = grabY + (my - grabPanY) / zoom;
            nx = Math.round(nx / GRID) * GRID;
            ny = Math.round(ny / GRID) * GRID;

            if (nx != dragged.x || ny != dragged.y) {
                if (!announced) {
                    listener.changing();
                    announced = true;
                }
                dragged.x = nx;
                dragged.y = ny;
                moved = true;
            }
        }
        if (panning) {
            panX = grabX + (mx - grabPanX);
            panY = grabY + (my - grabPanY);
        }
    }

    @Override
    public void onClick(Gui gui) {
        if (layer == null) {
            return;
        }

        String hit = nodeAt(mouseX, mouseY);

        if (hit != null) {
            AnimationGraph.State state = layer.state(hit);

            if (linkKey || state == null) {
                linking = true;
                linkFrom = hit;
                return;
            }

            selected = state;
            listener.selected(state);
            dragging = true;
            dragged = state;
            moved = false;
            announced = false;
            grabX = state.x;
            grabY = state.y;
            grabPanX = mouseX;
            grabPanY = mouseY;
            return;
        }

        AnimationGraph.Link link = linkAt(mouseX, mouseY);

        if (link != null) {
            selected = link;
            listener.selected(link);
            return;
        }

        selected = null;
        listener.selected(null);
        panning = true;
        autoFit = false;
        grabX = panX;
        grabY = panY;
        grabPanX = mouseX;
        grabPanY = mouseY;
    }

    @Override
    public void onRelease(Gui gui) {
        if (linking) {
            String target = nodeAt(mouseX, mouseY);

            if (target != null && !target.equals(linkFrom) && !target.equals(AnimationGraph.ANY) && !exists(linkFrom, target)) {
                listener.changing();
                AnimationGraph.Link link = new AnimationGraph.Link(linkFrom, target);
                layer.links.add(link);
                selected = link;
                listener.selected(link);
                listener.changed();
            }
        }
        if (dragging && moved) {
            listener.changed();
        }

        linking = false;
        dragging = false;
        panning = false;
        dragged = null;
    }

    @Override
    public void draw(Text text, Theme theme) {
        if (fitPending || autoFit && (Math.abs(width - fittedWidth) > 1.0f || Math.abs(height - fittedHeight) > 1.0f)) {
            fitNow();
        }
        text.rect(x, y, width, height, theme.field);
        text.clip(x, y, width, height);
        float step = 40.0f * zoom;
        float startX = x + ((panX % step) + step) % step;
        float startY = y + ((panY % step) + step) % step;

        for (float gx = startX; gx < x + width; gx += step) {
            for (float gy = startY; gy < y + height; gy += step) {
                text.rect(gx - 1.0f, gy - 1.0f, 2.0f, 2.0f, DOT);
            }
        }

        if (layer != null) {
            for (AnimationGraph.Link link : layer.links) {
                drawLink(text, theme, link);
            }

            drawNode(text, theme, AnimationGraph.ANY, ANY_X, ANY_Y, null);

            for (int i = 0; i < layer.states.size(); i++) {
                AnimationGraph.State state = layer.states.get(i);
                drawNode(text, theme, state.name, state.x, state.y, state);

                if (i == 0) {
                    float sx = screenX(state.x);
                    float sy = screenY(state.y);
                    text.draw("Start", sx, sy - text.height(theme.scale * 0.7f) - 2.0f, theme.scale * 0.7f, ACTIVE);
                }
            }

            if (linking) {
                float[] from = centreOf(linkFrom);

                if (from != null) {
                    text.line(from[0], from[1], mouseX, mouseY, 2.0f, RUBBER);
                }
            }
        }
        text.unclip();
    }

    private void drawNode(Text text, Theme theme, String name, float gx, float gy, AnimationGraph.State state) {
        float sx = screenX(gx);
        float sy = screenY(gy);
        float w = NODE_W * zoom;
        float h = NODE_H * zoom;
        boolean any = state == null;
        text.rect(sx, sy, w, h, any ? ANY_FILL : theme.button);

        if (name.equals(current)) {
            text.rect(sx, sy + h - 5.0f * zoom, w * blend, 5.0f * zoom, ACTIVE);
            text.outline(sx - 2.0f, sy - 2.0f, w + 4.0f, h + 4.0f, ACTIVE, 2.0f);
        } else if (name.equals(previous)) {
            text.rect(sx, sy + h - 5.0f * zoom, w * (1.0f - blend), 5.0f * zoom, FADING);
            text.outline(sx - 2.0f, sy - 2.0f, w + 4.0f, h + 4.0f, FADING, 2.0f);
        }
        if (state != null && state == selected) {
            text.outline(sx - 5.0f, sy - 5.0f, w + 10.0f, h + 10.0f, theme.accent, 2.0f);
        } else {
            text.outline(sx, sy, w, h, theme.frameBorder, 1.0f);
        }

        float scale = theme.scale * Math.max(zoom, 0.6f);
        String title = any ? "Überall" : name;
        text.draw(text.fit(title, w - 12.0f, scale), sx + 8.0f, sy + 5.0f * zoom, scale, theme.text);

        if (state != null && zoom > 0.55f) {
            String kind = describe(state);
            float small = scale * 0.8f;
            text.draw(text.fit(kind, w - 12.0f, small), sx + 8.0f, sy + h - text.height(small) - 7.0f * zoom, small,
                    theme.textOff);
        }
    }

    private static String describe(AnimationGraph.State state) {
        return switch (state.kind) {
            case "line" -> "Linie: " + state.parameterX;
            case "plane" -> "Fläche: " + state.parameterX + " / " + state.parameterY;
            case "matching" -> "Motion Matching";
            default -> state.clip.isEmpty() ? "Ruhehaltung" : "Clip: " + state.clip;
        };
    }

    private void drawLink(Text text, Theme theme, AnimationGraph.Link link) {
        float[] a = centreOf(link.from);
        float[] b = centreOf(link.to);

        if (a == null || b == null) {
            return;
        }

        float dx = b[0] - a[0];
        float dy = b[1] - a[1];
        float length = (float) Math.sqrt(dx * dx + dy * dy);

        if (length < 1.0f) {
            return;
        }

        float nx = -dy / length;
        float ny = dx / length;
        float shift = exists(link.to, link.from) ? 7.0f * zoom : 0.0f;
        float ax = a[0] + nx * shift;
        float ay = a[1] + ny * shift;
        float bx = b[0] + nx * shift;
        float by = b[1] + ny * shift;
        boolean firing = link.to.equals(current) && (link.from.equals(previous) || link.from.equals(AnimationGraph.ANY))
                && blend < 1.0f;
        float[] color = link == selected ? theme.accent : firing ? ACTIVE : LINE;
        text.line(ax, ay, bx, by, link == selected ? 3.0f : 2.0f, color);

        float mx = (ax + bx) * 0.5f;
        float my = (ay + by) * 0.5f;
        float ux = dx / length;
        float uy = dy / length;
        float size = 9.0f * zoom;
        text.line(mx + ux * size, my + uy * size, mx - ux * size + nx * size * 0.8f, my - uy * size + ny * size * 0.8f, 2.0f, color);
        text.line(mx + ux * size, my + uy * size, mx - ux * size - nx * size * 0.8f, my - uy * size - ny * size * 0.8f, 2.0f, color);

        if (!link.conditions.isEmpty() || !link.trigger.isEmpty() || link.exit >= 0.0f) {
            text.rect(mx - 3.0f, my - 3.0f, 6.0f, 6.0f, color);
        }
    }

    private float screenX(float gx) {
        return x + panX + gx * zoom;
    }

    private float screenY(float gy) {
        return y + panY + gy * zoom;
    }

    private float[] centreOf(String name) {
        if (name.equals(AnimationGraph.ANY)) {
            return new float[] { screenX(ANY_X + NODE_W * 0.5f), screenY(ANY_Y + NODE_H * 0.5f) };
        }

        AnimationGraph.State state = layer.state(name);
        return state == null ? null : new float[] { screenX(state.x + NODE_W * 0.5f), screenY(state.y + NODE_H * 0.5f) };
    }

    private String nodeAt(float px, float py) {
        List<AnimationGraph.State> states = layer.states;

        for (int i = states.size() - 1; i >= 0; i--) {
            AnimationGraph.State state = states.get(i);

            if (inside(px, py, state.x, state.y)) {
                return state.name;
            }
        }
        return inside(px, py, ANY_X, ANY_Y) ? AnimationGraph.ANY : null;
    }

    private boolean inside(float px, float py, float gx, float gy) {
        float sx = screenX(gx);
        float sy = screenY(gy);
        return px >= sx && py >= sy && px <= sx + NODE_W * zoom && py <= sy + NODE_H * zoom;
    }

    private AnimationGraph.Link linkAt(float px, float py) {
        AnimationGraph.Link best = null;
        float nearest = 8.0f;

        for (AnimationGraph.Link link : layer.links) {
            float[] a = centreOf(link.from);
            float[] b = centreOf(link.to);

            if (a == null || b == null) {
                continue;
            }

            float dx = b[0] - a[0];
            float dy = b[1] - a[1];
            float length = (float) Math.sqrt(dx * dx + dy * dy);
            float shift = exists(link.to, link.from) ? 7.0f * zoom : 0.0f;
            float ox = length > 0.0f ? -dy / length * shift : 0.0f;
            float oy = length > 0.0f ? dx / length * shift : 0.0f;
            float d = segment(px, py, a[0] + ox, a[1] + oy, b[0] + ox, b[1] + oy);

            if (d < nearest) {
                nearest = d;
                best = link;
            }
        }
        return best;
    }

    private boolean exists(String from, String to) {
        for (AnimationGraph.Link link : layer.links) {
            if (link.from.equals(from) && link.to.equals(to)) {
                return true;
            }
        }
        return false;
    }

    private static float segment(float px, float py, float ax, float ay, float bx, float by) {
        float dx = bx - ax;
        float dy = by - ay;
        float length = dx * dx + dy * dy;
        float t = length < 1e-6f ? 0.0f : Math.max(0.0f, Math.min(1.0f, ((px - ax) * dx + (py - ay) * dy) / length));
        return (float) Math.hypot(px - ax - dx * t, py - ay - dy * t);
    }
}
