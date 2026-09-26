package com.example.engine.cinema;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import com.example.engine.audio.Audio;
import com.example.engine.audio.Bus;
import com.example.engine.audio.Sound;
import com.example.engine.math.Vertex;
import com.example.engine.model.Actor;
import com.example.engine.render.Camera;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.ui.Language;
import com.example.engine.ui.Text;

public final class Cutscene {
    private final Sequence sequence;
    private final Scene scene;
    private final Camera camera;
    private final Audio audio;
    private final Map<String, Sound> sounds = new HashMap<>();
    private final float[] sample = new float[7];
    private final Vertex savedPosition;
    private final float savedYaw;
    private final float savedPitch;
    private final float savedView;
    private static final float[] SHADOW = { 0.0f, 0.0f, 0.0f, 0.85f };
    private static final float[] WHITE = { 1.0f, 1.0f, 1.0f, 1.0f };

    private final float[] black = { 0.0f, 0.0f, 0.0f, 1.0f };
    private Consumer<String> events = name -> {
    };
    private float time;
    private boolean started;
    private boolean done;
    private boolean moveCamera = true;

    public Cutscene(Sequence sequence, Scene scene, Camera camera, Audio audio) {
        this.sequence = sequence;
        this.scene = scene;
        this.camera = camera;
        this.audio = audio;
        this.savedPosition = camera.position.copy();
        this.savedYaw = camera.yaw();
        this.savedPitch = camera.pitch();
        this.savedView = camera.fieldOfView;
    }

    public Cutscene onEvent(Consumer<String> listener) {
        events = listener;
        return this;
    }

    public Cutscene camera(boolean on) {
        moveCamera = on;
        return this;
    }

    public Sequence sequence() {
        return sequence;
    }

    public float time() {
        return time;
    }

    public boolean finished() {
        return done;
    }

    public String subtitle() {
        String text = sequence.subtitle(time);

        if (text == null) {
            return null;
        }
        return text.startsWith("@") ? Language.text(text.substring(1)) : text;
    }

    public float fade() {
        return sequence.fade(time);
    }

    public float bars() {
        float in = Math.min(time / 0.6f, 1.0f);
        float out = Math.min(Math.max((sequence.length - time) / 0.6f, 0.0f), 1.0f);
        return Math.min(in, out);
    }

    public void draw(Text text, float width, float height, float scale) {
        float bar = height * 0.11f * bars();
        text.rect(0.0f, 0.0f, width, bar, SHADOW);
        text.rect(0.0f, height - bar, width, bar, SHADOW);

        String line = subtitle();

        if (line != null && !line.isEmpty()) {
            float size = scale * 1.1f;
            String shown = text.fit(line, width * 0.9f, size);
            float wide = text.width(shown, size);
            float tall = text.height(size);
            float left = (width - wide) * 0.5f;
            float top = height - Math.max(bar, height * 0.06f) - tall - 16.0f;

            text.rect(left - 14.0f, top - 6.0f, wide + 28.0f, tall + 12.0f, SHADOW);
            text.draw(shown, left, top, size, WHITE);
        }

        float dark = fade();

        if (dark > 0.0f) {
            black[3] = Math.min(dark, 1.0f);
            text.rect(0.0f, 0.0f, width, height, black);
        }
    }

    public void update(float dt) {
        if (done) {
            return;
        }

        float before = started ? time : -1.0f;
        started = true;
        time = Math.min(time + Math.max(dt, 0.0f), sequence.length);
        fire(before, time, true);
        apply(time);

        if (time >= sequence.length) {
            done = true;
        }
    }

    public void seek(float wanted) {
        time = Math.max(0.0f, Math.min(wanted, sequence.length));
        started = true;

        for (Sequence.Cue cue : sequence.cues()) {
            if (cue.kind == Sequence.Kind.ANIMATE && cue.time <= time) {
                Actor actor = Actor.find(scene, cue.target);

                if (actor != null && actor.model.animations().contains(cue.text)) {
                    actor.play(cue.text, !cue.once, 0.0f);
                    actor.update(time - cue.time);
                }
            }
        }
        apply(time);
    }

    public void skip() {
        if (done) {
            return;
        }

        float before = started ? time : -1.0f;
        time = sequence.length;
        started = true;
        fire(before, time, false);
        apply(time);
        done = true;
    }

    public void restore() {
        camera.position = savedPosition.copy();
        camera.look(savedYaw, savedPitch);
        camera.fieldOfView = savedView;
    }

    private void fire(float from, float to, boolean withSound) {
        for (Sequence.Cue cue : sequence.cues()) {
            if (cue.time <= from || cue.time > to) {
                continue;
            }

            switch (cue.kind) {
                case ANIMATE -> {
                    Actor actor = Actor.find(scene, cue.target);

                    if (actor != null) {
                        actor.play(cue.text, !cue.once, 0.25f);
                    }
                }
                case SOUND -> {
                    if (withSound && audio != null) {
                        Sound sound = sounds.computeIfAbsent(cue.text, audio::load);
                        audio.play(sound, Bus.SPEECH, cue.values.length > 0 ? cue.values[0] : 1.0f);
                    }
                }
                case EVENT -> events.accept(cue.text);
                default -> {
                }
            }
        }
    }

    private boolean turns(String target) {
        for (Sequence.Cue cue : sequence.cues()) {
            if (cue.kind == Sequence.Kind.MOVE && cue.target.equals(target) && cue.values.length >= 6) {
                return true;
            }
        }
        return false;
    }

    private void apply(float at) {
        if (moveCamera && sequence.camera(at, sample)) {
            camera.position = new Vertex(sample[0], sample[1], sample[2]);
            Vertex look = new Vertex(sample[3] - sample[0], sample[4] - sample[1], sample[5] - sample[2]);

            if (look.lengthSquared() > 1e-8f) {
                look = look.normalize();
                camera.look((float) Math.toDegrees(Math.atan2(look.z, look.x)),
                        (float) Math.toDegrees(Math.asin(Math.max(-1.0f, Math.min(1.0f, look.y)))));
            }
            camera.fieldOfView = sample[6];
        }

        for (String target : sequence.targets(Sequence.Kind.MOVE)) {
            if (!sequence.move(target, at, sample)) {
                continue;
            }

            Node node = scene.find(target);
            Actor actor = node == null ? Actor.find(scene, target) : null;

            boolean turns = turns(target);

            if (node != null) {
                node.position(sample[0], sample[1], sample[2]);

                if (turns) {
                    node.rotation(sample[3], sample[4], sample[5]);
                }
            } else if (actor != null) {
                actor.position(sample[0], sample[1], sample[2]);

                if (turns) {
                    actor.rotation(sample[3], sample[4], sample[5]);
                }
            }
        }
    }
}
