package com.example.engine.editor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import com.example.engine.Game;
import com.example.engine.assets.Resources;
import com.example.engine.cinema.Cutscene;
import com.example.engine.cinema.Sequence;
import com.example.engine.math.Vertex;
import com.example.engine.model.Model;
import com.example.engine.render.Camera;
import com.example.engine.ui.Button;
import com.example.engine.ui.Checkbox;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.TextField;
import com.example.engine.world.WorldSyntax;

final class TimelinePanel implements TimelineView.Listener {
    private final Editor editor;
    private final Gui gui;
    private final Frame frame;
    private final TextField name;
    private final TextField when;
    private final TextField content;
    private final Button play;
    private final Checkbox view;
    private final Label info;
    private final TimelineView timeline;
    private Sequence sequence;
    private Sequence.Cue picked;
    private Cutscene preview;
    private float time;
    private boolean running;
    private boolean changed;
    private boolean steered;

    TimelinePanel(Editor editor, Gui gui) {
        this.editor = editor;
        this.gui = gui;
        frame = gui.add(new Frame(""));
        frame.key("editor.zeitleiste");
        frame.draggable = false;
        frame.scrollable = true;
        frame.visible = false;

        Panel top = frame.stack(Panel.row());
        name = top.add(new TextField().text("szene"));
        name.maxLength = 40;
        name.prefWidth = 150.0f;
        top.add(new Button("").onPress(this::load)).key("editor.zl.laden");
        top.add(new Button("").onPress(this::save)).key("editor.zl.speichern");
        play = top.add(new Button("").onPress(this::toggle));
        top.add(new Button("").onPress(() -> seek(0.0f))).key("editor.zl.anfang");
        view = top.add(new Checkbox("").onChange(this::view));
        view.key("editor.zl.kamerasicht");
        info = top.add(new Label(""));

        Panel keys = frame.stack(Panel.row());
        keys.add(new Button("").onPress(this::cameraKey)).key("editor.zl.kamera");
        keys.add(new Button("").onPress(this::objectKey)).key("editor.zl.objekt");
        keys.add(new Button("").onPress(this::animationKey)).key("editor.zl.animation");
        keys.add(new Button("").onPress(() -> textKey(Sequence.Kind.SUBTITLE))).key("editor.zl.untertitel");
        keys.add(new Button("").onPress(() -> textKey(Sequence.Kind.SOUND))).key("editor.zl.ton");
        keys.add(new Button("").onPress(() -> textKey(Sequence.Kind.EVENT))).key("editor.zl.ereignis");
        keys.add(new Button("").onPress(this::fadeKey)).key("editor.zl.blende");

        Panel edit = frame.stack(Panel.row());
        when = edit.add(new TextField());
        when.prefWidth = 90.0f;
        when.placeholder(Language.text("editor.zl.zeit"));
        content = edit.add(new TextField());
        content.prefWidth = 360.0f;
        content.maxLength = 200;
        content.placeholder(Language.text("editor.zl.inhalt"));
        edit.add(new Button("").onPress(this::applyCue)).key("editor.uebernehmen");
        edit.add(new Button("").onPress(this::removeCue)).key("editor.loeschen");

        timeline = frame.stack(new TimelineView(this));
        sequence = new Sequence("szene");
    }

    boolean visible() {
        return frame.visible;
    }

    void visible(boolean on) {
        frame.visible = on;

        if (!on) {
            stopPreview();
        }
    }

    Frame frame() {
        return frame;
    }

    void open(String wanted) {
        name.text(wanted);
        load();
        visible(true);
    }

    void refresh(float dt) {
        if (!frame.visible) {
            return;
        }

        if (running) {
            time += dt;

            if (time >= sequence.length) {
                time = sequence.length;
                running = false;
            }
            showAt(time);
        }

        play.caption = Language.text(running ? "editor.zl.pause" : "editor.zl.abspielen");
        info.caption = String.format(Locale.ROOT, "%s%s  %.2f / %.2f s", name.text().trim(), changed ? " *" : "", time,
                sequence.length);
        timeline.show(sequence, time, picked);
    }

    void close() {
        stopPreview();
    }

    @Override
    public void seek(float wanted) {
        time = Math.max(0.0f, Math.min(wanted, sequence.length));
        showAt(time);
    }

    @Override
    public void picked(Sequence.Cue cue) {
        picked = cue;
        when.text(String.format(Locale.ROOT, "%.2f", cue.time));
        content.text(describe(cue));
    }

    @Override
    public void moved(Sequence.Cue cue) {
        changed = true;
        when.text(String.format(Locale.ROOT, "%.2f", cue.time));
        showAt(time);
    }

    private void showAt(float at) {
        if (preview == null && (view.checked || running)) {
            preview = new Cutscene(sequence, editor.scene(), editor.camera(), null);
        }
        if (preview != null) {
            preview.camera(view.checked);
            steered |= view.checked;
            preview.seek(at);
            editor.preview(view.checked ? preview : null);
        }
    }

    private void stopPreview() {
        running = false;

        if (preview != null) {
            if (steered) {
                preview.restore();
            }
            steered = false;
            preview = null;
            editor.preview(null);
            editor.rebuildNow();
        }
    }

    private void view(boolean on) {
        if (on) {
            showAt(time);
        } else {
            stopPreview();
        }
    }

    private void toggle() {
        if (!running && time >= sequence.length) {
            time = 0.0f;
        }
        running = !running;

        if (running) {
            showAt(time);
        }
    }

    private void load() {
        String wanted = name.text().trim();

        if (wanted.isEmpty()) {
            return;
        }

        stopPreview();

        try {
            sequence = Sequence.load(wanted);
            editor.message(Language.text("editor.zl.geladen", wanted));
        } catch (IllegalArgumentException missing) {
            sequence = new Sequence(wanted);
            editor.message(Language.text("editor.zl.neu", wanted));
        }

        picked = null;
        time = 0.0f;
        changed = false;
    }

    private void save() {
        String wanted = name.text().trim().replaceAll("[^A-Za-z0-9_\\-]", "_");

        if (wanted.isEmpty()) {
            return;
        }

        Sequence copy = Sequence.parse(wanted, sequence.text());
        Path file = Resources.target(Sequence.path(wanted));

        if (file == null) {
            file = Game.dataFolder().resolve("sequenzen").resolve(wanted + ".seq");
        }

        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, "# Zwischensequenz " + wanted + "\n" + copy.text(), StandardCharsets.UTF_8);
            changed = false;
            editor.message(Language.text("editor.gespeichert", file.getFileName()));
        } catch (IOException failure) {
            editor.message(Language.text("editor.nicht.gespeichert", failure.getMessage()));
        }
    }

    private void cameraKey() {
        Camera camera = editor.camera();
        Vertex look = camera.position.add(camera.forward().mul(10.0f));
        Sequence.Cue cue = new Sequence.Cue(Sequence.Kind.CAMERA, time);
        cue.values = new float[] { camera.position.x, camera.position.y, camera.position.z, look.x, look.y, look.z,
                camera.fieldOfView };
        replace(cue);
    }

    private void objectKey() {
        WorldDocument doc = editor.document();
        int added = 0;

        for (WorldDocument.Entry entry : editor.selected()) {
            String target = targetName(doc, entry);
            Vertex at = doc.position(entry);

            if (target == null || at == null) {
                continue;
            }

            Vertex turn = doc.rotation(entry);
            Sequence.Cue cue = new Sequence.Cue(Sequence.Kind.MOVE, time);
            cue.target = target;
            cue.values = new float[] { at.x, at.y, at.z, turn.x, turn.y, turn.z };
            replace(cue);
            added++;
        }

        if (added == 0) {
            editor.message(Language.text("editor.zl.ohne.namen"));
        }
    }

    private void animationKey() {
        WorldDocument doc = editor.document();
        WorldDocument.Entry entry = editor.selection();

        if (entry == null || !entry.keyword.equals("model") || targetName(doc, entry) == null) {
            editor.message(Language.text("editor.zl.ohne.modell"));
            return;
        }

        String[] word = WorldSyntax.words(doc.line(entry.line));
        String animation = content.text().trim();

        if (animation.isEmpty()) {
            try {
                List<String> all = Model.load(word[1]).animations();
                animation = all.isEmpty() ? "" : all.get(0);
            } catch (IllegalArgumentException broken) {
                animation = "";
            }
        }
        if (animation.isEmpty()) {
            editor.message(Language.text("editor.zl.ohne.animation"));
            return;
        }

        Sequence.Cue cue = new Sequence.Cue(Sequence.Kind.ANIMATE, time);
        cue.target = targetName(doc, entry);
        cue.text = animation.split("\\s+")[0];
        add(cue);
    }

    private void textKey(Sequence.Kind kind) {
        String text = content.text().trim();

        if (text.isEmpty()) {
            editor.message(Language.text("editor.zl.text.fehlt"));
            return;
        }

        Sequence.Cue cue = new Sequence.Cue(kind, time);

        if (kind == Sequence.Kind.SUBTITLE) {
            cue.length = 2.5f;
            cue.text = text;
        } else {
            cue.text = text.split("\\s+")[0];
        }
        add(cue);
    }

    private void fadeKey() {
        Sequence.Cue cue = new Sequence.Cue(Sequence.Kind.FADE, time);
        cue.length = 1.0f;
        cue.text = sequence.fade(time) > 0.5f ? "in" : "out";
        add(cue);
    }

    private void applyCue() {
        if (picked == null) {
            return;
        }

        try {
            picked.time = Math.max(0.0f, Float.parseFloat(when.text().trim().replace(',', '.')));
        } catch (NumberFormatException broken) {
            editor.message(Language.text("editor.zl.zeit.falsch"));
            return;
        }

        String text = content.text().trim();

        switch (picked.kind) {
            case SUBTITLE -> picked.text = text;
            case ANIMATE, SOUND, EVENT -> picked.text = text.isEmpty() ? picked.text : text.split("\\s+")[0];
            case FADE -> picked.text = text.equals("in") ? "in" : "out";
            default -> {
            }
        }

        sequence.sort();
        sequence.length = Math.max(sequence.length, picked.end());
        changed = true;
        showAt(time);
    }

    private void removeCue() {
        if (picked != null) {
            sequence.remove(picked);
            picked = null;
            changed = true;
            showAt(time);
        }
    }

    private void replace(Sequence.Cue cue) {
        for (Sequence.Cue old : List.copyOf(sequence.cues())) {
            if (old.kind == cue.kind && old.target.equals(cue.target) && Math.abs(old.time - cue.time) < 0.01f) {
                sequence.remove(old);
            }
        }
        add(cue);
    }

    private void add(Sequence.Cue cue) {
        sequence.add(cue);
        picked(cue);
        changed = true;
        showAt(time);
    }

    private static String describe(Sequence.Cue cue) {
        return switch (cue.kind) {
            case CAMERA, MOVE -> cue.lane();
            case FADE -> cue.text;
            default -> cue.text;
        };
    }

    private static String targetName(WorldDocument doc, WorldDocument.Entry entry) {
        String[] word = WorldSyntax.words(doc.line(entry.line));

        return switch (entry.keyword) {
            case "object" -> word.length > 6 ? word[6] : null;
            case "model" -> word.length > 5 ? word[5] : null;
            default -> null;
        };
    }
}
