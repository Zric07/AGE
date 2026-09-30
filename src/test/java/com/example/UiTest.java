package com.example;

import com.example.engine.ui.Button;
import com.example.engine.ui.Checkbox;
import com.example.engine.ui.Dropdown;
import com.example.engine.ui.Menu;
import com.example.engine.ui.ValueField;
import com.example.engine.ui.FontAtlas;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Label;
import com.example.engine.ui.Menus;
import com.example.engine.ui.Radio;
import com.example.engine.ui.RadioGroup;
import com.example.engine.ui.Slider;
import com.example.engine.ui.Splitter;
import com.example.engine.ui.Pointer;
import com.example.engine.ui.Theme;
import com.example.engine.ui.Text;
import com.example.engine.ui.TextField;

import static com.example.Check.*;

public class UiTest {
    public static void run() {
        panel();
        spalte();
        slider();
        dropdown();
        scrolling();
        layout();
        menus();
        menueLeiste();
        werteFeld();
        hinweis();
        trenner();
        aussehen();
    }

    static void trenner() {
        float[] seen = { -1.0f };
        Gui gui = new Gui();
        Frame grip = gui.add(new Frame("").bare());
        grip.at(100, 50);
        grip.size(10, 300);
        Splitter splitter = grip.add(new Splitter(true).onMove((mx, my) -> seen[0] = mx));
        splitter.at(0, 0);
        splitter.size(10, 300);

        gui.update(105, 120, false);
        check("Trenner: zeigt Pfeile zum Ziehen", gui.pointer() == Pointer.ACROSS, gui.pointer() + "");
        gui.update(105, 120, true);
        gui.update(180, 125, true);
        check("Trenner: meldet die Mausposition beim Ziehen", splitter.dragging() && seen[0] == 180.0f, seen[0] + "");
        gui.update(180, 125, false);
        check("Trenner: loslassen beendet das Ziehen", !splitter.dragging(), "");
        gui.update(400, 400, false);
        check("Zeiger: sonst normaler Pfeil", gui.pointer() == Pointer.ARROW, gui.pointer() + "");

        Frame form = gui.add(new Frame("").bare());
        form.at(0, 400);
        form.size(300, 60);
        TextField field = form.stack(new TextField());
        gui.screen(1280, 720);
        gui.update(field.x + 10, 400 + field.y + 5, false);
        check("Zeiger: Textfeld zeigt Schreibstrich", gui.pointer() == Pointer.TEXT, gui.pointer() + "");
    }

    static void aussehen() {
        Gui gui = new Gui();
        Frame bar = gui.add(new Frame("").bare());
        bar.inset(4.0f, 3.0f);
        bar.at(0, 0);
        bar.size(400, 44);
        Button button = bar.stack(new Button("Datei"));
        gui.screen(1080, 1080);
        check("Rahmen: schmaler Rand laesst Knoepfe in die Leiste passen",
              button.y >= 3.0f && button.y + button.height <= 44.0f, button.y + " + " + button.height);

        Theme studio = new Theme().studio();
        check("Aussehen: Studio ist dunkel und hat eine Auswahlfarbe", studio.frame[0] < 0.2f && studio.buttonOn != null
              && studio.text[0] > 0.8f, "");
        check("Aussehen: Standard bleibt wie bisher", new Theme().buttonOn == null, "");
    }

    static void menueLeiste() {
        int[] ran = { 0 };
        boolean[] allowed = { false };
        Menu menu = new Menu("Datei").item("editor.menue.speichern", "Strg+S", () -> ran[0]++)
                .separator().item("editor.menue.beenden", "", () -> ran[0] += 10, () -> allowed[0]);
        menu.size(80, 30);

        Gui gui = new Gui();
        Frame f = gui.add(new Frame("").bare());
        f.at(0, 0);
        f.size(400, 40);
        f.add(menu);
        menu.at(0, 0);

        gui.update(10, 10, true);
        gui.update(10, 10, false);
        check("Menue: Klick oeffnet", menu.open(), "");
        gui.update(10, 30 + 15, true);
        gui.update(10, 30 + 15, false);
        check("Menue: Eintrag fuehrt aus und schliesst", ran[0] == 1 && !menu.open(), ran[0] + "");

        gui.update(10, 10, true);
        gui.update(10, 10, false);
        gui.update(10, 30 + 30 + 9 + 15, true);
        gui.update(10, 30 + 30 + 9 + 15, false);
        check("Menue: gesperrter Eintrag tut nichts", ran[0] == 1, ran[0] + "");
        allowed[0] = true;
        gui.update(10, 10, true);
        gui.update(10, 10, false);
        gui.update(10, 30 + 30 + 9 + 15, true);
        gui.update(10, 30 + 30 + 9 + 15, false);
        check("Menue: freigegebener Eintrag laeuft", ran[0] == 11, ran[0] + "");
    }

    static void werteFeld() {
        float[] got = { Float.NaN };
        ValueField field = new ValueField(1.5f).onCommit(v -> got[0] = v);
        Gui gui = new Gui();
        Frame f = gui.add(new Frame("").bare());
        f.at(0, 0);
        f.size(200, 40);
        f.add(field);
        field.at(0, 0);
        field.size(100, 30);

        check("Zahlenfeld: zeigt Wert", field.text().equals("1.5"), field.text());
        gui.update(10, 10, true);
        gui.update(10, 10, false);
        field.text("");
        for (char c : "2,25x".toCharArray()) {
            gui.type(c);
        }
        gui.activate();
        gui.update(10, 10, false);
        check("Zahlenfeld: Enter uebernimmt, Komma erlaubt, Buchstaben nicht", got[0] == 2.25f && field.text().equals("2.25"),
                got[0] + " / " + field.text());

        gui.update(10, 10, true);
        gui.update(10, 10, false);
        field.text("-");
        gui.focus(null);
        gui.update(10, 10, false);
        check("Zahlenfeld: Unsinn stellt alten Wert her", got[0] == 2.25f && field.text().equals("2.25"), field.text());
    }

    static void hinweis() {
        Gui gui = new Gui();
        Frame f = gui.add(new Frame("").bare());
        f.at(0, 0);
        f.size(300, 60);
        Button button = f.stack(new Button("Speichern"));
        button.tip("Speichert alles");
        gui.screen(1280, 720);
        gui.update(button.x + 5, button.y + 5, false);
        check("Hinweis: Knopf traegt seinen Hinweis", button.tip.equals("Speichert alles"), button.tip);
    }

    static void panel() {
        Frame panel = new Frame("Test").at(100, 50);
        panel.size(200, 0);

        int[] pressed = {0};
        Button button = panel.stack(new Button("Klick").onPress(() -> pressed[0]++));
        TextField field = panel.stack(new TextField().placeholder("Name"));
        Checkbox box = panel.stack(new Checkbox("An"));
        RadioGroup group = new RadioGroup();
        Radio r0 = panel.stack(new Radio("A", group, 0));
        Radio r1 = panel.stack(new Radio("B", group, 1));
        panel.fitHeight();

        Gui gui = new Gui();
        gui.add(panel);
        gui.screen(1280, 720);

        float bx = 100 + button.x + button.width / 2;
        float by = 50 + button.y + button.height / 2;


        check("Rahmen umschliesst Knopf", panel.contains(bx, by), "");
        check("pick findet den Knopf", panel.pick(bx, by) == button, "");
        check("pick daneben findet nichts", panel.pick(5, 5) == null, "");

        gui.update(bx, by, false);
        gui.update(bx, by, true);
        gui.update(bx, by, false);
        check("Knopf loest einmal aus", pressed[0] == 1, "ausgeloest " + pressed[0] + "x");

        gui.update(bx, by, true);
        gui.update(5, 5, false);
        check("ausserhalb losgelassen zaehlt nicht", pressed[0] == 1, "ausgeloest " + pressed[0] + "x");

        float fx = 100 + field.x + 10;
        float fy = 50 + field.y + field.height / 2;
        gui.update(fx, fy, true);
        gui.update(fx, fy, false);
        check("Textfeld bekommt Fokus", field.typing, "");

        for (char c : "Keks".toCharArray()) gui.type(c);
        check("Tippen landet im Feld", field.value.toString().equals("Keks"), "'" + field.value + "'");
        gui.backspace();
        check("Backspace loescht", field.value.toString().equals("Kek"), "'" + field.value + "'");
        gui.type('\u00e4');
        check("Umlaut wird angenommen", field.value.toString().equals("Kek\u00e4"), "'" + field.value + "'");
        gui.type('\u2603');
        check("unbekanntes Zeichen abgelehnt", field.value.toString().equals("Kek\u00e4"), "'" + field.value + "'");

        float cx = 100 + box.x + 5;
        float cy = 50 + box.y + box.height / 2;
        gui.update(cx, cy, true);
        gui.update(cx, cy, false);
        check("Haken setzt sich", box.checked, "");
        gui.update(cx, cy, true);
        gui.update(cx, cy, false);
        check("Haken geht wieder weg", !box.checked, "");

        int[] changed = {-1};
        group.onChange(v -> changed[0] = v);
        float rx = 100 + r1.x + 5;
        float ry = 50 + r1.y + r1.height / 2;
        gui.update(rx, ry, true);
        gui.update(rx, ry, false);
        check("Auswahlknopf B gewaehlt", r1.selected() && !r0.selected(), "selected=" + group.selected);
        check("Aenderung gemeldet", changed[0] == 1, "gemeldet " + changed[0]);

        check("Rahmen meldet Mausbedarf", gui.wantsMouse(bx, by), "");
        check("daneben kein Mausbedarf", !gui.wantsMouse(5, 5), "");

        panel.startDrag(100 + 20, 50 + 10);
        panel.drag(160, 90);
        check("Rahmen laesst sich ziehen", panel.x == 140 && panel.y == 80,
              String.format("x=%.0f y=%.0f", panel.x, panel.y));
        panel.endDrag();

        String chars = FontAtlas.CHARS;
        boolean twice = false;

        for (int i = 0; i < chars.length(); i++) {
            if (chars.indexOf(chars.charAt(i)) != i) twice = true;
        }

        boolean ascii = true;
        for (char c = 32; c < 127; c++) {
            if (chars.indexOf(c) < 0) ascii = false;
        }

        check("Schrift: kein Zeichen doppelt", !twice, chars.length() + " Zeichen");
        check("Schrift: deckt ASCII 32 bis 126 ab", ascii, "");
        check("Schrift: deutsche Umlaute dabei",
              chars.indexOf('Ä') >= 0 && chars.indexOf('ö') >= 0 && chars.indexOf('ß') >= 0, "");

    }

    static void spalte() {
        Frame screen = new Frame("");

        screen.bare();
        screen.fullscreen = true;
        screen.column(400.0f, 0.30f);

        Button first = screen.stack(new Button("Eins"));
        Button last = screen.stack(new Button("Zwei"));

        Gui gui = new Gui();

        gui.add(screen);
        gui.screen(1280, 720);

        check("Vollbild: Rahmen fuellt den Schirm",
              screen.width == 1280.0f && screen.height == 720.0f,
              screen.width + "x" + screen.height);
        check("Spalte: Breite gesetzt", first.width == 400.0f, first.width + "");
        check("Spalte: links bei 30 Prozent", Math.abs(first.x - (1280 - 400) * 0.30f) < 0.5f,
              first.x + "");
        check("Spalte: senkrecht mittig",
              first.y > 300.0f && last.y + last.height < 420.0f,
              first.y + " bis " + (last.y + last.height));
        check("Spalte: bleibt im Rahmen",
              first.x >= 0.0f && first.x + first.width <= screen.width, "");

        gui.screen(1920, 1080);
        check("Spalte: rueckt bei anderer Groesse mit",
              Math.abs(first.x - (1920 - 400) * 0.30f) < 0.5f, first.x + "");
    }

    static void slider() {
        float[] seen = {-1};
        Slider s = new Slider("Sichtfeld", 40, 110).step(1).onChange(v -> seen[0] = v);
        s.size(200, 30);

        s.value(75);
        check("Regler: Wert gesetzt", near(s.value(), 75), s.value() + "");
        check("Regler: Aenderung gemeldet", near(seen[0], 75), seen[0] + "");
        check("Regler: Anteil stimmt", near(s.fraction(), 0.5f), s.fraction() + "");

        s.value(500);
        check("Regler: obere Grenze", near(s.value(), 110), s.value() + "");
        s.value(-99);
        check("Regler: untere Grenze", near(s.value(), 40), s.value() + "");

        Slider grob = new Slider("Stufen", 0, 1).step(0.25f);
        grob.value(0.6f);
        check("Regler: rastet auf Schritt", near(grob.value(), 0.5f), grob.value() + "");

        Gui gui = new Gui();
        Frame f = gui.add(new Frame("T"));
        f.at(0, 0);
        f.size(220, 200);
        Slider inFrame = f.stack(new Slider("X", 0, 100));
        f.fitHeight();
        gui.screen(1280, 720);

        gui.update(inFrame.x + inFrame.width, inFrame.y + inFrame.height - 4, true);
        check("Regler: Klick rechts setzt Maximum", inFrame.value() > 90, inFrame.value() + "");
        gui.update(0, 0, false);
    }

    static void dropdown() {
        int[] chosen = {-1};
        Dropdown d = new Dropdown("Stufen").add("eine").add("zwei").add("drei")
                .onChange((i, name) -> chosen[0] = i);
        d.size(200, 26);

        check("Liste: zu ist niedrig", near(d.openHeight(), 26), d.openHeight() + "");
        check("Liste: Startwert", d.value().equals("eine"), d.value());

        Gui gui = new Gui();
        Frame f = gui.add(new Frame(""));
        f.at(0, 0);
        f.size(220, 300);
        f.add(d);
        d.at(0, 40);

        gui.update(10, 53, true);
        gui.update(10, 53, false);
        check("Liste: oeffnet", d.open(), "");
        check("Liste: offen ist hoeher", near(d.openHeight(), 26 * 4), d.openHeight() + "");

        gui.update(10, 40 + 26 + 26 + 13, true);
        gui.update(10, 40 + 26 + 26 + 13, false);
        check("Liste: waehlt zweiten Eintrag", d.selected() == 1 && chosen[0] == 1,
              d.selected() + ", gemeldet " + chosen[0]);
        check("Liste: schliesst wieder", !d.open(), "");
    }

    static void scrolling() {
        Gui gui = new Gui();
        Frame f = gui.add(new Frame("Lang"));
        f.at(0, 0);
        f.size(200, 120);
        f.scrollable = true;

        for (int i = 0; i < 10; i++) f.stack(new Label("Zeile " + i));
        gui.screen(1280, 720);

        check("Scrollen: Ueberhang erkannt", f.overflow() > 0, String.format("%.0f px", f.overflow()));

        gui.update(100, 60, false);
        gui.scroll(-3);
        check("Scrollen: bewegt sich", f.scroll > 0, String.format("%.0f", f.scroll));

        gui.scroll(-100);
        check("Scrollen: stoppt am Ende", near(f.scroll, f.overflow()), f.scroll + " / " + f.overflow());

        gui.scroll(100);
        check("Scrollen: stoppt oben", near(f.scroll, 0), f.scroll + "");
    }

    static void layout() {
        Gui gui = new Gui();

        Frame full = gui.add(new Frame("Hintergrund"));
        full.fullscreen = true;

        Frame middle = gui.add(new Frame("Start"));
        middle.centred();
        middle.size(360.0f, 400.0f);

        Frame fixed = gui.add(new Frame("Feste Stelle"));
        fixed.at(24.0f, 24.0f);
        fixed.size(280.0f, 200.0f);

        gui.screen(1280, 720);

        check("Aufbau: Vollbild fuellt das Fenster",
              near(full.width, 1280.0f) && near(full.height, 720.0f) && near(full.x, 0.0f),
              full.width + " x " + full.height);
        check("Aufbau: mittig steht mittig",
              near(middle.x, 460.0f) && near(middle.y, 160.0f), middle.x + " / " + middle.y);
        check("Aufbau: feste Rahmen bleiben stehen",
              near(fixed.x, 24.0f) && near(fixed.y, 24.0f), fixed.x + " / " + fixed.y);

        gui.screen(1920, 1080);

        check("Aufbau: folgt der neuen Groesse",
              near(full.width, 1920.0f) && near(middle.x, 780.0f), middle.x + "");

        Label label = middle.stack(new Label("Text"));
        gui.screen(1920, 1080);
        check("Aufbau: gestapelt passt in den Rahmen",
              near(label.width, middle.width - 28.0f), label.width + "");
    }

    static void menus() {
        Menus menus = new Menus(new Gui());
        Frame start = menus.page("start");
        Frame hilfe = menus.page("hilfe");
        Frame hud = menus.overlay("hud");
        menus.open("hud");

        check("Menues: am Anfang ist keines offen", !menus.isOpen() && hud.visible && !start.visible, "");

        menus.show("start");
        check("Menues: Seite zeigt sich, Anzeige verschwindet", start.visible && !hud.visible, "");

        menus.show("hilfe");
        check("Menues: nur eine Seite zugleich", hilfe.visible && !start.visible, "");

        menus.back();
        check("Menues: zurueck zur vorigen Seite", "start".equals(menus.current()) && start.visible && !hilfe.visible, "");

        menus.back();
        check("Menues: zurueck ohne Vorgaenger schliesst", !menus.isOpen() && hud.visible && !start.visible, "");

        menus.toggle("hud");
        check("Menues: Anzeige laesst sich umschalten", !hud.visible && !menus.isShown("hud"), "");
    }
}
