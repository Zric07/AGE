package com.example;

import java.util.List;
import java.util.Locale;

import com.example.engine.Game;
import com.example.engine.GraphicsSettings;
import com.example.engine.Key;
import com.example.engine.Options;
import com.example.engine.ui.Button;
import com.example.engine.ui.Checkbox;
import com.example.engine.ui.Controls;
import com.example.engine.ui.Dropdown;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Gamepad;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Input;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.Slider;
import com.example.engine.ui.Tabs;
import com.example.engine.ui.Text;
import com.example.engine.ui.Widget;
import com.example.engine.world.Settings;

import static com.example.Check.*;

public class SystemsTest {
    public static void run() {
        gamepad();
        belegung();
        umbelegen();
        sprachen();
        grafik();
        einstellungen();
        spalten();
        raster();
        scrollen();
        schnitt();
        fokus();
        auswahl();
        reiter();
        skalierung();
        optionen();
        tempo();
        Language.use(Language.FALLBACK);
    }

    static final class Probe extends Game {
        Probe() {
            super("Probe", 1280, 720);
            input = Input.detached();
            controls = new Controls(input, gamepad).standard();
            Language.onChange(gui::translate);
        }

        @Override
        protected void start() {
        }

        Gui gui() {
            return gui;
        }

        Options build() {
            options = new Options(this);
            return options;
        }

        GraphicsSettings graphics() {
            return graphics;
        }

        Input input() {
            return input;
        }

        Controls controls() {
            return controls;
        }
    }

    static void gamepad() {
        Gamepad pad = new Gamepad();
        boolean[] buttons = new boolean[Gamepad.BUTTONS];
        float[] axes = { 0.1f, -0.1f, 1.0f, 0.0f, -1.0f, 1.0f };

        pad.apply(axes, buttons);
        check("Gamepad: kleine Auslenkung liegt in der Totzone", pad.axis(Gamepad.LEFT_X) == 0.0f
                && pad.axis(Gamepad.LEFT_Y) == 0.0f, "");
        check("Gamepad: volle Auslenkung ergibt 1", near(pad.axis(Gamepad.RIGHT_X), 1.0f, 0.001f), pad.axis(Gamepad.RIGHT_X) + "");
        check("Gamepad: Schulterschalter von 0 bis 1", pad.axis(Gamepad.LEFT_TRIGGER) == 0.0f
                && near(pad.axis(Gamepad.RIGHT_TRIGGER), 1.0f), "");

        axes[0] = 0.5f;
        pad.apply(axes, buttons);
        float half = pad.axis(Gamepad.LEFT_X);

        buttons[Gamepad.A] = true;
        pad.apply(axes, buttons);
        boolean first = pad.pressed(Gamepad.A);
        pad.apply(axes, buttons);
        boolean second = pad.pressed(Gamepad.A);
        buttons[Gamepad.A] = false;
        pad.apply(axes, buttons);

        check("Gamepad: sanfte Kurve in der Mitte", half > 0.2f && half < 0.5f, String.format(Locale.ROOT, "%.2f", half));
        check("Gamepad: Knopf meldet den Druck einmal", first && !second && pad.released(Gamepad.A), "");
        check("Gamepad: Namen", Gamepad.buttonName(Gamepad.A).equals("A")
                && Gamepad.axisName(Gamepad.LEFT_Y, -1).equals("Linker Stick hoch"), Gamepad.axisName(Gamepad.LEFT_Y, -1));
    }

    static void belegung() {
        Input input = Input.detached();
        Gamepad pad = new Gamepad();
        Controls controls = new Controls(input, pad).standard();

        input.key(Key.W, true);
        controls.update();
        boolean first = controls.pressed("vor");
        controls.update();
        boolean held = controls.down("vor") && !controls.pressed("vor");
        input.key(Key.W, false);

        float[] axes = { -0.7f, 0.0f, 0.0f, 0.0f, -1.0f, 1.0f };
        pad.apply(axes, new boolean[Gamepad.BUTTONS]);
        controls.update();

        check("Steuerung: Taste loest Aktion aus", first && held, "");
        check("Steuerung: Stick bewegt analog", controls.value("links") > 0.3f && controls.value("links") < 1.0f
                && controls.axis("links", "rechts") < 0.0f, String.format(Locale.ROOT, "%.2f", controls.value("links")));
        check("Steuerung: Abzug loest Angriff aus", controls.down("angriff"), "");
        check("Steuerung: Gamepad gilt als benutzt", controls.padUsed(), "");

        input.button(Input.MOUSE_RIGHT, true);
        controls.update();
        check("Steuerung: Maustaste zielt", controls.down("zielen"), "");
        check("Steuerung: Beschreibung", controls.describe("springen", false).equals("Leertaste")
                && controls.describe("springen", true).equals("A"), controls.describe("springen", false));
    }

    static void umbelegen() {
        Input input = Input.detached();
        Gamepad pad = new Gamepad();
        Controls controls = new Controls(input, pad).standard();
        String[] seen = { "" };

        controls.listen("springen", false, (action, binding) -> seen[0] = binding.toString());
        input.key(Key.J, true);
        controls.update();
        boolean quiet = !controls.down("springen");
        input.endFrame();
        input.key(Key.J, false);
        controls.update();
        input.key(Key.J, true);
        controls.update();
        input.endFrame();
        boolean works = controls.down("springen");

        Controls.Action jump = controls.action("springen");
        String saved = controls.write(jump);
        controls.reset();
        boolean back = controls.describe("springen", false).equals("Leertaste");
        controls.read(jump, saved);

        controls.listen("benutzen", true, null);
        pad.apply(new float[] { 0, 0, 0, 0, -1, -1 }, pressedOnly(Gamepad.Y));
        controls.update();

        check("Umbelegen: neue Taste wird uebernommen", seen[0].equals("J") && works, seen[0]);
        check("Umbelegen: nach dem Druck erst loslassen", quiet, "");
        check("Umbelegen: speichern und laden", saved.contains("taste:" + Key.J) && back
                && controls.describe("springen", false).equals("J"), saved);
        check("Umbelegen: Gamepad-Knopf", controls.describe("benutzen", true).equals("Y"), controls.describe("benutzen", true));
    }

    static boolean[] pressedOnly(int button) {
        boolean[] all = new boolean[Gamepad.BUTTONS];
        all[button] = true;
        return all;
    }

    static void sprachen() {
        Language.bundle("nacht");
        Language.bundle("arena");
        Language.bundle("sammler");

        Language german = Language.load("de");
        Language english = Language.load("en");
        int[] calls = { 0 };
        Language.onChange(() -> calls[0]++);

        Label label = new Label("");
        label.key("optionen.titel");
        String before = label.caption;
        Language.use("en");
        label.translate();
        String after = label.caption;
        Language.use("de");

        List<String[]> list = Language.available();

        check("Sprachen: Deutsch und Englisch vorhanden", list.size() >= 2 && list.get(0)[0].equals("de"), list.size() + "");
        check("Sprachen: Englisch ist vollstaendig", english.missing().isEmpty(), english.missing().toString());
        check("Sprachen: Text mit Werten", english.format("nacht.versuch", 2, 3).equals("Attempt 2 of 3")
                && german.format("nacht.versuch", 2, 3).equals("Versuch 2 von 3"), "");
        check("Sprachen: unbekannter Schluessel bleibt sichtbar", german.get("gibt.es.nicht").equals("gibt.es.nicht"), "");
        check("Sprachen: Umschalten uebersetzt Beschriftungen", before.equals("Optionen") && after.equals("Options")
                && calls[0] >= 2, before + " -> " + after);
        check("Sprachen: Schrift kennt alle Zeichen", allKnown(german) && allKnown(english), "");
    }

    static boolean allKnown(Language language) {
        String[] probes = { "optionen.hinweis", "anzeige.oberflaeche", "nacht.titel", "nacht.laedt", "steuerung.warte" };

        for (String key : probes) {
            for (char c : language.get(key).toCharArray()) {
                if (!com.example.engine.ui.FontAtlas.known(c)) {
                    System.out.println("    fehlt: " + c);
                    return false;
                }
            }
        }
        return true;
    }

    static void grafik() {
        GraphicsSettings low = new GraphicsSettings().preset(GraphicsSettings.Quality.LOW);
        GraphicsSettings ultra = new GraphicsSettings().preset(GraphicsSettings.Quality.ULTRA);
        GraphicsSettings custom = ultra.copy();
        custom.grass = 0.3f;

        check("Grafik: Stufen werden erkannt", low.quality() == GraphicsSettings.Quality.LOW
                && ultra.quality() == GraphicsSettings.Quality.ULTRA && new GraphicsSettings().quality() == GraphicsSettings.Quality.HIGH, "");
        check("Grafik: eigene Werte heissen Eigene", custom.quality() == GraphicsSettings.Quality.CUSTOM, "");
        check("Grafik: Niedrig spart", low.renderScale < 1.0f && low.shadowSize < ultra.shadowSize
                && !low.ambientOcclusion && low.smoothing == GraphicsSettings.Smoothing.NONE, "");
    }

    static void einstellungen() {
        GraphicsSettings graphics = new GraphicsSettings().preset(GraphicsSettings.Quality.LOW);
        Settings settings = new Settings();
        String[] name = { "de" };

        graphics.fpsLimit = 144;
        graphics.mode = com.example.engine.ui.Window.Mode.BORDERLESS;
        graphics.register(settings);
        settings.text("sprache", () -> name[0], v -> name[0] = v);
        String text = settings.write().replace("sprache de", "sprache en");

        GraphicsSettings loaded = new GraphicsSettings();
        Settings other = new Settings();
        loaded.register(other);
        other.text("sprache", () -> name[0], v -> name[0] = v);
        int applied = other.read(text);

        check("Einstellungen: Grafik wird gespeichert", loaded.quality() == GraphicsSettings.Quality.LOW
                && loaded.fpsLimit == 144 && loaded.mode == com.example.engine.ui.Window.Mode.BORDERLESS, applied + " Werte");
        check("Einstellungen: Textwerte", name[0].equals("en"), name[0]);
    }

    static Gui laid(Frame frame, int width, int height) {
        Gui gui = new Gui();
        gui.add(frame);
        gui.screen(width, height);
        return gui;
    }

    static void spalten() {
        Frame frame = new Frame("").bare();
        frame.at(0, 0);
        frame.size(600, 400);

        Panel row = frame.stack(Panel.row());
        Button a = row.add(new Button("Eins"));
        Button b = row.add(new Button("Zwei").grow(1.0f));
        Button c = row.add(new Button("Drei"));
        Panel centred = frame.stack(Panel.row());
        centred.justify = Widget.Align.CENTER;
        Button middle = centred.add(new Button("Mitte"));
        Label lines = frame.stack(new Label("eins\nzwei\ndrei"));

        laid(frame, 1280, 720);

        check("Aufbau: Reihe nebeneinander", a.y == b.y && a.x + a.width < b.x && b.x + b.width < c.x, "");
        check("Aufbau: Wachsen fuellt die Reihe", near(c.x + c.width, row.x + row.width, 0.5f), c.x + c.width + " / " + (row.x + row.width));
        check("Aufbau: zentriert", near(middle.x + middle.width * 0.5f, centred.x + centred.width * 0.5f, 0.5f), "");
        check("Aufbau: mehrzeilige Beschriftung", lines.height > 2.5f * a.height * 0.5f, lines.height + "");
    }

    static void raster() {
        Frame frame = new Frame("").bare();
        frame.at(0, 0);
        frame.size(500, 400);

        Panel grid = frame.stack(Panel.grid(2));
        Label[] labels = new Label[3];
        Slider[] sliders = new Slider[3];

        for (int i = 0; i < 3; i++) {
            labels[i] = grid.add(new Label("Eintrag " + i));
            sliders[i] = grid.add(new Slider("", 0, 1));
        }

        laid(frame, 1280, 720);

        check("Aufbau: Raster in Spalten", labels[0].x == labels[2].x && sliders[0].x == sliders[1].x
                && sliders[0].x > labels[0].x + labels[0].width - 1.0f, "");
        check("Aufbau: Raster in Zeilen", labels[1].y > labels[0].y && near(labels[1].y, sliders[1].y, 0.01f), "");
    }

    static void scrollen() {
        Frame frame = new Frame("").bare();
        frame.at(0, 0);
        frame.size(300, 300);

        Panel list = frame.stack(new Panel().scrolling());
        list.prefHeight = 150.0f;
        Button[] items = new Button[12];

        for (int i = 0; i < items.length; i++) {
            items[i] = list.add(new Button("Punkt " + i));
        }

        Gui gui = laid(frame, 1280, 720);

        check("Scrollen: Liste hat Ueberhang", list.overflow() > 100.0f, list.overflow() + "");

        gui.focusOn(items[11]);
        gui.screen(1280, 720);
        float[] at = gui.absolute(items[11]);

        check("Scrollen: Fokus rollt ins Bild", list.scroll > 0.0f && at[1] + at[3] <= list.y + list.height + 0.5f,
                list.scroll + "");

        gui.update(list.x + 10, list.y + 10, false);
        Widget hit = frame.pick(list.x + 10, list.y + 10);
        check("Scrollen: Treffer beachtet den Versatz", hit != items[0] && hit instanceof Button, hit == null ? "nichts" : ((Button) hit).caption);
    }

    static void schnitt() {
        Text text = Text.measuring();
        text.begin(1000, 1000);
        text.clip(0, 0, 100, 100);
        text.rect(10, 10, 20, 20, new float[4]);
        text.rect(200, 200, 20, 20, new float[4]);
        text.rect(90, 90, 20, 20, new float[4]);
        text.unclip();

        String cut = text.fit("Ein sehr langer Text, der nicht passt", 120.0f, 0.56f);

        check("Zeichnen: Rechtecke ausserhalb fallen weg", text.quads() == 2, text.quads() + " Rechtecke");
        check("Zeichnen: zu langer Text wird gekuerzt", cut.endsWith("…") && text.width(cut, 0.56f) <= 120.0f, cut);
    }

    static void fokus() {
        Frame frame = new Frame("").bare();
        frame.at(0, 0);
        frame.size(500, 400);
        int[] pressed = { 0 };

        Panel grid = frame.stack(Panel.grid(2));
        Button a = grid.add(new Button("A"));
        Button b = grid.add(new Button("B").onPress(() -> pressed[0]++));
        Button c = grid.add(new Button("C"));
        Slider slider = grid.add(new Slider("", 0, 10).step(1));

        Gui gui = laid(frame, 1280, 720);
        gui.navigate(0, 0);
        Widget start = gui.focused();
        gui.navigate(1, 0);
        Widget right = gui.focused();
        gui.activate();
        gui.navigate(0, 1);
        Widget down = gui.focused();
        gui.adjust(1);
        gui.adjust(1);
        gui.navigate(-1, 0);

        check("Fokus: beginnt oben links", start == a && gui.showsFocus(), "");
        check("Fokus: nach rechts und unten", right == b && down == slider, "");
        check("Fokus: bestaetigen drueckt den Knopf", pressed[0] == 1, "");
        check("Fokus: links und rechts stellen Regler", slider.value() == 2.0f, slider.value() + "");
        check("Fokus: nach links zum Nachbarn", gui.focused() == c, "");
    }

    static void auswahl() {
        Frame frame = new Frame("").bare();
        frame.at(0, 0);
        frame.size(400, 400);

        Dropdown list = frame.stack(new Dropdown("Stufe").add("Eins").add("Zwei").add("Drei"));
        Checkbox box = frame.stack(new Checkbox("An"));
        Gui gui = laid(frame, 1280, 720);

        gui.focusOn(list);
        gui.activate();
        boolean opened = list.open() && gui.popup() == list;
        gui.vertical(1);
        gui.vertical(1);
        gui.activate();
        boolean chosen = list.selected() == 2 && !list.open();

        gui.activate();
        gui.cancel();
        boolean closed = !list.open() && gui.popup() == null;

        gui.adjust(-1);
        int stepped = list.selected();
        gui.focusOn(box);
        gui.activate();

        float[] at = gui.absolute(list);
        gui.update(at[0] + 5, at[1] + 5, true);
        gui.update(at[0] + 5, at[1] + 5, false);
        gui.update(at[0] + 5, at[1] + at[3] * 1.5f, true);
        gui.update(at[0] + 5, at[1] + at[3] * 1.5f, false);

        check("Auswahl: oeffnet mit Bestaetigen", opened, "");
        check("Auswahl: Pfeile waehlen, Bestaetigen uebernimmt", chosen, list.selected() + "");
        check("Auswahl: Zurueck schliesst", closed, "");
        check("Auswahl: links blaettert", stepped == 1, stepped + "");
        check("Auswahl: Haken per Bestaetigen", box.checked, "");
        check("Auswahl: Maus waehlt aus der offenen Liste", list.selected() == 0 && !list.open(), list.selected() + "");
    }

    static void reiter() {
        Frame frame = new Frame("").bare();
        frame.at(0, 0);
        frame.size(500, 400);

        Tabs tabs = frame.stack(new Tabs());
        Button first = tabs.page("optionen.grafik").add(new Button("Eins"));
        Button second = tabs.page("optionen.ton").add(new Button("Zwei"));
        Gui gui = laid(frame, 1280, 720);

        boolean start = first.visible && tabs.current().visible && !second.parent().visible;
        gui.cycleTabs(1);
        gui.screen(1280, 720);
        boolean moved = tabs.selected() == 1 && second.parent().visible && !first.parent().visible;
        gui.cycleTabs(1);

        check("Reiter: erste Seite sichtbar", start, "");
        check("Reiter: blaettern wechselt die Seite", moved && tabs.selected() == 0, "");
        check("Reiter: Beschriftung aus der Sprache", tabs.tab(0).caption.equals("Grafik"), tabs.tab(0).caption);
    }

    static void skalierung() {
        Frame frame = new Frame("");
        frame.fullscreen = true;
        Gui gui = laid(frame, 3840, 2160);
        float big = gui.scale();
        float wide = frame.width;
        gui.userScale = 1.5f;
        gui.screen(1280, 720);

        check("Oberflaeche: 4K wird doppelt so gross", near(big, 2.0f) && near(wide, 1920.0f, 1.0f),
                big + " / " + wide);
        check("Oberflaeche: eigener Faktor", near(gui.scale(), 1.5f) && near(frame.width, 1280.0f / 1.5f, 1.0f), gui.scale() + "");
    }

    static void optionen() {
        Probe game = new Probe();
        Options options = game.build();
        Gui gui = game.gui();

        options.open();
        gui.screen(1280, 720);
        options.update();
        gui.screen(1280, 720);

        boolean open = options.isOpen() && options.tabs().count() == 5;
        gui.focusOn(options.tabs().tab(0));
        gui.navigate(0, 1);
        Widget below = gui.focused();
        gui.navigate(0, 1);
        Widget next = gui.focused();
        options.pending().preset(GraphicsSettings.Quality.LOW);
        options.refresh();
        boolean low = options.pending().quality() == GraphicsSettings.Quality.LOW
                && game.graphics().quality() == GraphicsSettings.Quality.HIGH;

        Language.use("en");
        gui.screen(1280, 720);
        String tab = options.tabs().tab(0).caption;
        Language.use("de");

        options.close();

        check("Optionen: Seite mit fuenf Reitern", open, options.tabs().count() + "");
        check("Optionen: Vorschau aendert erst beim Uebernehmen", low, "");
        check("Optionen: vom Reiter nach unten in die erste Zeile", below instanceof Dropdown && next instanceof Slider,
                below.getClass().getSimpleName() + ", " + next.getClass().getSimpleName());
        check("Optionen: Sprache wechselt sofort", tab.equals("Graphics"), tab);
        check("Optionen: schliessen", !options.isOpen(), "");
    }

    static void tempo() {
        Probe game = new Probe();
        Options options = game.build();
        Gui gui = game.gui();

        options.open();

        for (int i = 0; i < 50; i++) {
            gui.screen(1920, 1080);
            gui.update(500, 400, false);
        }

        long began = System.nanoTime();

        for (int i = 0; i < 200; i++) {
            gui.screen(1920, 1080);
            gui.update(500 + i, 400, false);
        }

        float each = (System.nanoTime() - began) / 200.0f / 1_000_000.0f;
        check("Oberflaeche: Optionsseite aufbauen unter 0,5 ms", each < 0.5f, String.format(Locale.ROOT, "%.3f ms", each));
    }
}
