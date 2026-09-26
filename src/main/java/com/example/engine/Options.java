package com.example.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.example.engine.audio.Bus;
import com.example.engine.ui.Button;
import com.example.engine.ui.Checkbox;
import com.example.engine.ui.Controls;
import com.example.engine.ui.Dropdown;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.Slider;
import com.example.engine.ui.Tabs;
import com.example.engine.ui.Widget;
import com.example.engine.ui.Window;

public final class Options {
    public static final String PAGE = "optionen";

    private static final float[] DETAILS = { 2.0f, 1.5f, 1.0f, 0.5f };
    private static final int[] TEXTURES = { 256, 512, 1024, 2048 };

    private final Game game;
    private final GraphicsSettings pending;
    private final List<Window.VideoMode> modes = new ArrayList<>();
    private final List<String[]> languages = Language.available();
    private final List<Button[]> bindings = new ArrayList<>();
    private final List<String> bound = new ArrayList<>();

    private final Frame frame;
    private final Tabs tabs;
    private final List<Panel> pages = new ArrayList<>();
    private boolean quiet;

    private Dropdown preset;
    private Slider scale;
    private Dropdown shadows;
    private Slider cascades;
    private Slider lamps;
    private Dropdown smoothing;
    private Checkbox occlusion;
    private Checkbox reflections;
    private Checkbox shafts;
    private Checkbox blur;
    private Slider view;
    private Dropdown detail;
    private Slider grass;
    private Dropdown textures;
    private Checkbox scatter;
    private Dropdown target;
    private Dropdown curve;
    private Slider crisp;

    private Dropdown mode;
    private Dropdown resolution;
    private Checkbox vsync;
    private Dropdown limit;
    private Slider interfaceSize;
    private Slider fieldOfView;

    private Slider sensitivity;
    private Checkbox invert;
    private Slider padLook;
    private Label padState;
    private Label hint;

    private final List<Slider> volumes = new ArrayList<>();
    private Dropdown language;

    public Options(Game game) {
        this.game = game;
        this.pending = game.graphics.copy();

        if (game.window != null) {
            modes.addAll(game.window.modes());
        }

        frame = game.menus.page(PAGE).column(820.0f, 0.5f);

        Label title = frame.stack(new Label("").centred(true).size(1.5f));
        title.key("optionen.titel");
        frame.gap(6.0f);

        tabs = frame.stack(new Tabs());
        graphicsPage(page("optionen.grafik"));
        displayPage(page("optionen.anzeige"));
        controlsPage(page("optionen.steuerung"));
        soundPage(page("optionen.ton"));
        languagePage(page("optionen.sprache"));

        frame.gap(4.0f);
        hint = frame.stack(new Label("").centred(true).tint(game.gui.theme.textOff));
        hint.key("optionen.hinweis");

        Panel buttons = frame.stack(Panel.row());
        buttons.justify = Widget.Align.CENTER;
        buttons.spacing = 12.0f;
        wide(buttons.add(new Button("").onPress(this::defaults)), "optionen.standard");
        wide(buttons.add(new Button("").onPress(this::accept)), "optionen.uebernehmen");
        wide(buttons.add(new Button("").onPress(this::close)), "optionen.zurueck");

        Language.onChange(this::refresh);
        refresh();
    }

    public boolean isOpen() {
        return PAGE.equals(game.menus.current());
    }

    public void open() {
        pending.copyFrom(game.graphics);
        refresh();
        tabs.select(0);
        game.menus.show(PAGE);

        if (game.controls.padUsed()) {
            game.gui.focusOn(tabs.tab(0));
            game.gui.navigate(0, 0);
        }
    }

    public void close() {
        game.controls.stopListening();
        refreshBindings();

        if (game.menus.canGoBack()) {
            game.menus.back();
        } else {
            game.menus.close();
        }
        game.saveSettings();
    }

    public void accept() {
        game.graphics.copyFrom(pending);
        game.applyGraphics();
        game.saveSettings();
        refresh();
    }

    public void update() {
        if (!isOpen()) {
            return;
        }

        float room = Math.max(game.gui.screenHeight() - 290.0f, 180.0f);

        for (Panel page : pages) {
            page.prefHeight = room;
        }

        padState.caption = game.gamepad.connected()
                ? Language.text("steuerung.pad.da", game.gamepad.name())
                : Language.text("steuerung.pad.fehlt");
    }

    public GraphicsSettings pending() {
        return pending;
    }

    public Tabs tabs() {
        return tabs;
    }

    private Panel page(String key) {
        Panel page = tabs.page(key);
        page.scrollable = true;
        page.padding = 6.0f;
        pages.add(page);

        Panel grid = page.add(Panel.grid(2));
        grid.spacing = 10.0f;
        return grid;
    }

    private static void wide(Button button, String key) {
        button.key(key);
        button.minWidth = 180.0f;
    }

    private <T extends Widget> T row(Panel grid, String key, T control) {
        Label label = grid.add(new Label(""));
        label.key(key);
        grid.add(control);
        control.minWidth = 300.0f;
        return control;
    }

    private Dropdown choices(String... keys) {
        Dropdown made = new Dropdown("");

        for (String key : keys) {
            made.addKey(key);
        }
        return made;
    }

    private Slider percent(float low, float high, float step) {
        Slider made = new Slider("", low, high).step(step);
        made.shown(v -> Language.text("wert.prozent", Math.round(v)));
        return made;
    }

    private void graphicsPage(Panel grid) {
        preset = row(grid, "grafik.voreinstellung", choices("qualitaet.low", "qualitaet.medium", "qualitaet.high",
                "qualitaet.ultra", "qualitaet.custom"));
        preset.onChange((i, name) -> {
            if (!quiet && i < 4) {
                pending.preset(GraphicsSettings.Quality.values()[i]);
                refresh();
            }
        });

        scale = row(grid, "grafik.aufloesung", percent(50, 100, 5));
        scale.onChange(v -> change(() -> pending.renderScale = v / 100.0f));

        shadows = row(grid, "grafik.schatten", choices("qualitaet.low", "qualitaet.high", "qualitaet.ultra"));
        shadows.onChange((i, name) -> change(() -> pending.shadowSize = GraphicsSettings.SHADOW_SIZES[i]));

        cascades = row(grid, "grafik.stufen", new Slider("", 1, 4).step(1));
        cascades.format = "%.0f";
        cascades.onChange(v -> change(() -> pending.cascades = Math.round(v)));

        lamps = row(grid, "grafik.lampenschatten", new Slider("", 0, 4).step(1));
        lamps.format = "%.0f";
        lamps.onChange(v -> change(() -> pending.pointShadows = Math.round(v)));

        smoothing = row(grid, "grafik.kanten", choices("kanten.none", "kanten.msaa", "kanten.taa"));
        smoothing.onChange((i, name) -> change(() -> pending.smoothing = GraphicsSettings.Smoothing.values()[i]));

        occlusion = row(grid, "grafik.verdeckung", new Checkbox(""));
        occlusion.onChange(on -> change(() -> pending.ambientOcclusion = on));

        reflections = row(grid, "grafik.spiegelung", new Checkbox(""));
        reflections.onChange(on -> change(() -> pending.reflections = on));

        shafts = row(grid, "grafik.lichtstrahlen", new Checkbox(""));
        shafts.onChange(on -> change(() -> pending.volumetrics = on));

        blur = row(grid, "grafik.bewegung", new Checkbox(""));
        blur.onChange(on -> change(() -> pending.motionBlur = on));

        view = row(grid, "grafik.sichtweite", percent(50, 150, 5));
        view.onChange(v -> change(() -> pending.viewDistance = v / 100.0f));

        detail = row(grid, "grafik.detail", choices("qualitaet.low", "qualitaet.medium", "qualitaet.high",
                "qualitaet.ultra"));
        detail.onChange((i, name) -> change(() -> pending.detail = DETAILS[i]));

        grass = row(grid, "grafik.gras", percent(0, 150, 5));
        grass.onChange(v -> change(() -> pending.grass = v / 100.0f));

        textures = row(grid, "grafik.texturen", new Dropdown(""));

        for (int megabytes : TEXTURES) {
            textures.add(megabytes + " MB");
        }
        textures.onChange((i, name) -> change(() -> pending.textureBudget = TEXTURES[i]));

        scatter = row(grid, "grafik.streulicht", new Checkbox(""));
        scatter.onChange(on -> change(() -> pending.globalIllumination = on));

        target = row(grid, "grafik.ziel", new Dropdown(""));
        target.onChange((i, name) -> change(() -> pending.frameTarget = GraphicsSettings.FRAME_TARGETS[i]));

        curve = row(grid, "grafik.tonwerte", choices("tonwerte.film", "tonwerte.agx"));
        curve.onChange((i, name) -> change(() -> pending.toneMapping = i));

        crisp = row(grid, "grafik.schaerfe", percent(0, 100, 5));
        crisp.onChange(v -> change(() -> pending.sharpen = v / 100.0f));
    }

    private void displayPage(Panel grid) {
        mode = row(grid, "anzeige.modus", choices("modus.window", "modus.borderless", "modus.fullscreen"));
        mode.onChange((i, name) -> change(() -> pending.mode = Window.Mode.values()[i]));

        resolution = row(grid, "anzeige.aufloesung", new Dropdown(""));
        resolution.onChange((i, name) -> change(() -> {
            if (i < modes.size()) {
                Window.VideoMode chosen = modes.get(i);
                pending.width = chosen.width;
                pending.height = chosen.height;
                pending.refresh = chosen.refresh;
            }
        }));

        vsync = row(grid, "anzeige.vsync", new Checkbox(""));
        vsync.onChange(on -> change(() -> pending.vsync = on));

        limit = row(grid, "anzeige.grenze", new Dropdown(""));
        limit.onChange((i, name) -> change(() -> pending.fpsLimit = GraphicsSettings.FPS_LIMITS[i]));

        interfaceSize = row(grid, "anzeige.oberflaeche", percent(75, 200, 5));
        interfaceSize.onChange(v -> change(() -> pending.uiScale = v / 100.0f));

        fieldOfView = row(grid, "anzeige.sichtfeld", new Slider("", 60, 110).step(1));
        fieldOfView.shown(v -> Math.round(v) + "°");
        fieldOfView.onChange(v -> {
            if (!quiet) {
                game.camera.fieldOfView = v;
            }
        });
    }

    private void controlsPage(Panel grid) {
        sensitivity = row(grid, "steuerung.maus", new Slider("", 0.02f, 0.40f).step(0.01f));
        sensitivity.onChange(v -> {
            if (!quiet) {
                game.camera.sensitivity = v;
            }
        });

        invert = row(grid, "steuerung.umkehren", new Checkbox(""));
        invert.onChange(on -> game.invertLook = on);

        padLook = row(grid, "steuerung.pad", new Slider("", 300, 1800).step(50));
        padLook.format = "%.0f";
        padLook.onChange(v -> {
            if (!quiet) {
                game.padLook = v;
            }
        });

        Panel page = grid.parent();
        padState = page.add(new Label("").tint(game.gui.theme.textOff));
        page.gap(4.0f);

        Panel table = page.add(Panel.grid(3));
        table.spacing = 8.0f;
        head(table, "steuerung.aktion");
        head(table, "steuerung.tastatur");
        head(table, "steuerung.gamepad");

        for (Controls.Action action : game.controls.actions()) {
            if (action.name.startsWith("menue_") || action.name.startsWith("reiter_")) {
                continue;
            }

            Label name = table.add(new Label(""));
            name.key("aktion." + action.name);

            Button keys = table.add(new Button("").onPress(() -> listen(action.name, false)));
            Button pad = table.add(new Button("").onPress(() -> listen(action.name, true)));

            keys.minWidth = 200.0f;
            pad.minWidth = 200.0f;
            bindings.add(new Button[] { keys, pad });
            bound.add(action.name);
        }

        page.gap(6.0f);
        Button reset = page.add(new Button("").onPress(() -> {
            game.controls.reset();
            refreshBindings();
        }));
        reset.key("steuerung.zuruecksetzen");
        reset.align = Widget.Align.START;
    }

    private void head(Panel table, String key) {
        Label label = table.add(new Label("").tint(game.gui.theme.textOff));
        label.key(key);
    }

    private void listen(String action, boolean pad) {
        int index = bound.indexOf(action);

        bindings.get(index)[pad ? 1 : 0].caption = Language.text("steuerung.warte");
        game.controls.listen(action, pad, (a, b) -> refreshBindings());
    }

    private void soundPage(Panel grid) {
        Slider master = row(grid, "ton.gesamt", percent(0, 100, 5));
        master.onChange(v -> {
            if (!quiet) {
                game.audio.master(v / 100.0f);
            }
        });
        volumes.add(master);

        for (Bus bus : Bus.values()) {
            Slider slider = row(grid, "ton." + bus.name().toLowerCase(Locale.ROOT), percent(0, 100, 5));
            slider.onChange(v -> {
                if (!quiet) {
                    game.audio.volume(bus, v / 100.0f);
                }
            });
            volumes.add(slider);
        }
    }

    private void languagePage(Panel grid) {
        language = row(grid, "sprache.wahl", new Dropdown(""));

        for (String[] entry : languages) {
            language.add(entry[1]);
        }
        language.onChange((i, name) -> {
            if (!quiet) {
                game.language = languages.get(i)[0];
                Language.use(game.language);
                game.saveSettings();
            }
        });

        Label note = grid.parent().add(new Label("").tint(game.gui.theme.textOff));
        note.key("sprache.hinweis");
    }

    private void defaults() {
        pending.preset(GraphicsSettings.Quality.HIGH);
        pending.vsync = true;
        pending.fpsLimit = 0;
        pending.uiScale = 1.0f;
        refresh();
    }

    private void change(Runnable edit) {
        if (quiet) {
            return;
        }
        edit.run();
        quiet = true;
        preset.choose(pending.quality().ordinal());
        quiet = false;
    }

    public void refresh() {
        quiet = true;

        preset.choose(pending.quality().ordinal());
        scale.value(pending.renderScale * 100.0f);
        shadows.choose(pending.shadowSize <= 1024 ? 0 : pending.shadowSize <= 2048 ? 1 : 2);
        cascades.value(pending.cascades);
        lamps.value(pending.pointShadows);
        smoothing.choose(pending.smoothing.ordinal());
        occlusion.checked(pending.ambientOcclusion);
        reflections.checked(pending.reflections);
        shafts.checked(pending.volumetrics);
        blur.checked(pending.motionBlur);
        view.value(pending.viewDistance * 100.0f);
        detail.choose(nearest(DETAILS, pending.detail));
        grass.value(pending.grass * 100.0f);
        textures.choose(nearest(TEXTURES, pending.textureBudget));
        scatter.checked(pending.globalIllumination);
        target.clearOptions();

        for (int fps : GraphicsSettings.FRAME_TARGETS) {
            target.add(fps == 0 ? Language.text("ziel.aus") : Language.text("ziel.wert", fps));
        }
        target.choose(nearest(GraphicsSettings.FRAME_TARGETS, pending.frameTarget));
        curve.choose(pending.toneMapping);
        crisp.value(pending.sharpen * 100.0f);

        mode.choose(pending.mode.ordinal());
        resolution.clearOptions();

        int chosen = 0;

        for (int i = 0; i < modes.size(); i++) {
            Window.VideoMode one = modes.get(i);
            resolution.add(one.toString());

            if (one.width == pending.width && one.height == pending.height
                    && (one.refresh == pending.refresh || chosen == 0)) {
                chosen = i;
            }
        }
        if (modes.isEmpty()) {
            resolution.add(pending.width + " x " + pending.height);
        }
        resolution.choose(chosen);

        vsync.checked(pending.vsync);
        limit.clearOptions();

        for (int fps : GraphicsSettings.FPS_LIMITS) {
            limit.add(fps == 0 ? Language.text("grenze.aus") : Language.text("grenze.wert", fps));
        }
        limit.choose(nearest(GraphicsSettings.FPS_LIMITS, pending.fpsLimit));
        interfaceSize.value(pending.uiScale * 100.0f);
        fieldOfView.value(game.camera.fieldOfView);

        sensitivity.value(game.camera.sensitivity);
        invert.checked(game.invertLook);
        padLook.value(game.padLook);

        volumes.get(0).value(game.audio.master() * 100.0f);

        for (int i = 0; i < Bus.values().length; i++) {
            volumes.get(i + 1).value(game.audio.volume(Bus.values()[i]) * 100.0f);
        }

        for (int i = 0; i < languages.size(); i++) {
            if (languages.get(i)[0].equals(Language.current().code)) {
                language.choose(i);
            }
        }

        refreshBindings();
        quiet = false;
    }

    private void refreshBindings() {
        for (int i = 0; i < bound.size(); i++) {
            bindings.get(i)[0].caption = game.controls.describe(bound.get(i), false);
            bindings.get(i)[1].caption = game.controls.describe(bound.get(i), true);
        }
    }

    private static int nearest(float[] values, float wanted) {
        int best = 0;

        for (int i = 1; i < values.length; i++) {
            if (Math.abs(values[i] - wanted) < Math.abs(values[best] - wanted)) {
                best = i;
            }
        }
        return best;
    }

    private static int nearest(int[] values, int wanted) {
        int best = 0;

        for (int i = 1; i < values.length; i++) {
            if (Math.abs(values[i] - wanted) < Math.abs(values[best] - wanted)) {
                best = i;
            }
        }
        return best;
    }
}
