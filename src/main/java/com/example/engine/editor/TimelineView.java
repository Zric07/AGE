package com.example.engine.editor;

import java.util.List;
import java.util.Locale;

import com.example.engine.cinema.Sequence;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Text;
import com.example.engine.ui.Theme;
import com.example.engine.ui.Widget;

final class TimelineView extends Widget {
    private static final float RULER = 20.0f;
    private static final float LANE = 22.0f;
    private static final float LABELS = 150.0f;
    private static final float[] HEAD = { 1.0f, 0.35f, 0.3f, 1.0f };
    private static final float[] TICK = { 1.0f, 1.0f, 1.0f, 0.25f };
    private static final float[] STRIPE = { 1.0f, 1.0f, 1.0f, 0.04f };
    private static final float[][] COLORS = {
            { 0.45f, 0.75f, 1.0f, 1.0f }, { 0.55f, 0.95f, 0.55f, 1.0f }, { 1.0f, 0.8f, 0.35f, 1.0f },
            { 0.9f, 0.55f, 1.0f, 1.0f }, { 1.0f, 1.0f, 1.0f, 1.0f }, { 1.0f, 0.5f, 0.45f, 1.0f },
            { 0.6f, 0.6f, 0.6f, 1.0f } };
    private static final float[] PICKED = { 1.0f, 0.95f, 0.3f, 1.0f };

    interface Listener {
        void seek(float time);

        void picked(Sequence.Cue cue);

        void moved(Sequence.Cue cue);
    }

    private final Listener listener;
    private Sequence sequence;
    private Sequence.Cue picked;
    private Sequence.Cue dragged;
    private float time;
    private float mouseX;
    private float mouseY;
    private boolean scrubbing;

    TimelineView(Listener listener) {
        this.listener = listener;
    }

    void show(Sequence sequence, float time, Sequence.Cue picked) {
        this.sequence = sequence;
        this.time = time;
        this.picked = picked;
    }

    @Override
    protected float naturalWidth(Text text, Theme theme) {
        return 600.0f;
    }

    @Override
    protected float naturalHeight(Text text, Theme theme) {
        int lanes = sequence == null ? 1 : Math.max(sequence.lanes().size(), 1);
        return RULER + lanes * LANE + 6.0f;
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

        if (sequence == null) {
            return;
        }
        if (scrubbing) {
            listener.seek(timeAt(mx));
        }
        if (dragged != null) {
            dragged.time = Math.round(timeAt(mx) * 20.0f) / 20.0f;
            sequence.sort();
            listener.moved(dragged);
        }
    }

    @Override
    public void onClick(Gui gui) {
        if (sequence == null) {
            return;
        }

        Sequence.Cue hit = cueAt(mouseX, mouseY);

        if (hit != null) {
            dragged = hit;
            listener.picked(hit);
        } else if (mouseX > x + LABELS) {
            scrubbing = true;
            listener.seek(timeAt(mouseX));
        }
    }

    @Override
    public void onRelease(Gui gui) {
        scrubbing = false;
        dragged = null;
    }

    @Override
    public void draw(Text text, Theme theme) {
        text.rect(x, y, width, height, theme.field);

        if (sequence == null) {
            return;
        }

        float scale = theme.scale * 0.75f;
        float left = x + LABELS;
        float room = width - LABELS - 8.0f;
        float length = Math.max(sequence.length, 1.0f);
        float step = length > 60.0f ? 10.0f : length > 20.0f ? 5.0f : 1.0f;

        for (float t = 0.0f; t <= length + 0.001f; t += step) {
            float px = left + t / length * room;
            text.rect(px, y, 1.0f, height, TICK);
            text.draw(String.format(Locale.ROOT, "%.0f", t), px + 3.0f, y + 2.0f, scale, theme.textOff);
        }

        List<String> lanes = sequence.lanes();

        for (int i = 0; i < lanes.size(); i++) {
            float top = y + RULER + i * LANE;

            if (i % 2 == 0) {
                text.rect(x, top, width, LANE, STRIPE);
            }
            text.draw(text.fit(lanes.get(i), LABELS - 8.0f, scale), x + 6.0f, top + 4.0f, scale, theme.text);
        }

        for (Sequence.Cue cue : sequence.cues()) {
            int lane = lanes.indexOf(cue.lane());
            float top = y + RULER + lane * LANE;
            float px = left + cue.time / length * room;
            float[] color = cue == picked ? PICKED : COLORS[cue.kind.ordinal() % COLORS.length];

            if (cue.length > 0.0f) {
                float wide = Math.max(cue.length / length * room, 4.0f);
                text.rect(px, top + 5.0f, wide, LANE - 10.0f, color);

                if (!cue.text.isEmpty()) {
                    text.draw(text.fit(cue.text, wide - 4.0f, scale * 0.9f), px + 3.0f, top + 5.0f, scale * 0.9f, theme.backdrop);
                }
            } else {
                text.rect(px - 4.0f, top + 5.0f, 8.0f, LANE - 10.0f, color);
            }
        }

        float head = left + Math.min(time, length) / length * room;
        text.rect(head - 1.0f, y, 2.0f, height, HEAD);
        String label = String.format(Locale.ROOT, "%.2f s", time);
        text.draw(label, x + 6.0f, y + 2.0f, scale, HEAD);
    }

    private float timeAt(float px) {
        float room = width - LABELS - 8.0f;
        float length = Math.max(sequence.length, 1.0f);
        return Math.max(0.0f, Math.min((px - x - LABELS) / Math.max(room, 1.0f) * length, length));
    }

    private Sequence.Cue cueAt(float px, float py) {
        List<String> lanes = sequence.lanes();
        int lane = (int) Math.floor((py - y - RULER) / LANE);

        if (lane < 0 || lane >= lanes.size() || px < x + LABELS) {
            return null;
        }

        float room = width - LABELS - 8.0f;
        float length = Math.max(sequence.length, 1.0f);
        Sequence.Cue best = null;
        float nearest = 7.0f;

        for (Sequence.Cue cue : sequence.cues()) {
            if (!cue.lane().equals(lanes.get(lane))) {
                continue;
            }

            float start = x + LABELS + cue.time / length * room;
            float end = start + cue.length / length * room;
            float distance = px >= start && px <= end ? 0.0f : Math.min(Math.abs(px - start), Math.abs(px - end));

            if (distance < nearest) {
                nearest = distance;
                best = cue;
            }
        }
        return best;
    }
}
