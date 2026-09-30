package com.example.engine.editor;

import java.util.List;
import java.util.function.Consumer;

import com.example.engine.assets.Resources;
import com.example.engine.ui.Button;
import com.example.engine.ui.Checkbox;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Menu;
import com.example.engine.ui.Panel;
import com.example.engine.ui.Spacer;
import com.example.engine.ui.Splitter;
import com.example.engine.ui.Tabs;
import com.example.engine.ui.TextField;

final class EditorShell {
    static final float MARGIN = 8.0f;
    static final float MENU = 38.0f;
    static final float TOOLS = 40.0f;
    static final float BOTTOM = 72.0f;
    static final float LEFT = 280.0f;
    static final float RIGHT = 380.0f;
    static final float TIMELINE = 330.0f;
    static final float SMALLEST = 190.0f;
    static final float GRIP = 10.0f;

    private static final String[] WORKSPACE_KEYS = { "editor.bereich.welt", "editor.bereich.gelaende",
            "editor.bereich.animation", "editor.bereich.zeitleiste", "editor.bereich.oberflaeche" };

    private final Editor editor;
    private final Gui gui;
    private final Frame menuBar;
    private final Frame toolStrip;
    private final Frame left;
    private final Frame right;
    private final Frame statusBar;
    private final Button[] workspaces = new Button[5];
    private final Button[] tools = new Button[3];
    private final Button snap;
    private final Button play;
    private final Button cameraButton;
    private final Label status;
    private final Label help;
    private final Tabs tabs;
    private final Outline outline;
    private final AssetBrowser files;
    private final Inspector inspector;
    private final TimelinePanel timeline;
    private Frame hint;
    private Label hintText;
    private Frame dialog;
    private Label dialogTitle;
    private TextField dialogField;
    private Panel dialogList;
    private Button dialogOk;
    private Consumer<String> dialogAction;
    private Frame helpFrame;
    private TerrainPanel terrainPanel;
    private boolean sidebars = true;
    private Editor.Workspace shownWorkspace;
    private boolean terrainShown;
    private final Frame[] grips = new Frame[3];
    private final Splitter[] splitters = new Splitter[3];
    float leftWidth = LEFT;
    float rightWidth = RIGHT;
    float lowerHeight = TIMELINE;
    float figureLeft = RIGHT;
    float figureRight = RIGHT;
    float graphHeight;

    EditorShell(Editor editor, Gui gui) {
        this.editor = editor;
        this.gui = gui;

        menuBar = gui.add(new Frame("").bare());
        menuBar.colour(gui.theme.title[0], gui.theme.title[1], gui.theme.title[2], 1.0f);
        menuBar.draggable = false;
        menuBar.inset(6.0f, 3.0f);
        Panel bar = menuBar.stack(Panel.row());
        bar.spacing = 2.0f;
        bar.add(fileMenu());
        bar.add(editMenu());
        bar.add(insertMenu());
        bar.add(viewMenu());
        bar.add(helpMenu());
        Spacer gap = bar.add(new Spacer(20.0f));
        gap.grow = 1.0f;

        for (int i = 0; i < workspaces.length; i++) {
            Editor.Workspace wanted = Editor.Workspace.values()[i];
            workspaces[i] = bar.add(new Button(Language.text(WORKSPACE_KEYS[i])).onPress(() -> editor.workspace(wanted)));
            workspaces[i].tip(Language.text(WORKSPACE_KEYS[i] + ".tipp"));
            workspaces[i].prefWidth = 104.0f;
        }

        Spacer gap2 = bar.add(new Spacer(20.0f));
        gap2.grow = 1.0f;
        cameraButton = bar.add(new Button("").onPress(() -> editor.flying(!editor.flying())));
        cameraButton.tip(Language.text("editor.kamera.tipp"));
        play = bar.add(new Button(Language.text("editor.spielen")).onPress(() -> editor.play(true)));
        play.tip(Language.text("editor.spielen.tipp"));

        toolStrip = gui.add(new Frame("").bare());
        toolStrip.draggable = false;
        toolStrip.inset(8.0f, 5.0f);
        Panel strip = toolStrip.stack(Panel.row());
        strip.spacing = 4.0f;
        String[] toolKeys = { "editor.werkzeug.move", "editor.werkzeug.turn", "editor.werkzeug.size" };
        Editor.Tool[] toolValues = { Editor.Tool.MOVE, Editor.Tool.TURN, Editor.Tool.SIZE };

        for (int i = 0; i < tools.length; i++) {
            Editor.Tool wanted = toolValues[i];
            tools[i] = strip.add(new Button(Language.text(toolKeys[i])).onPress(() -> editor.activeTool(wanted)));
            tools[i].tip(Language.text(toolKeys[i] + ".tipp"));
        }
        strip.add(new Spacer(12.0f));
        snap = strip.add(new Button("").onPress(editor::toggleSnap));
        snap.tip(Language.text("editor.raster.tipp"));
        strip.add(new Button(Language.text("editor.hinsehen")).onPress(editor::focus)).tip(Language.text("editor.hinsehen.tipp"));

        left = gui.add(new Frame(""));
        left.key("editor.inhalt");
        left.draggable = false;
        left.scrollable = true;
        tabs = left.stack(new Tabs());
        outline = new Outline(editor, tabs.page("editor.tab.szene"));
        files = new AssetBrowser(editor, tabs.page("editor.tab.dateien"));

        right = gui.add(new Frame(""));
        right.key("editor.eigenschaften");
        right.draggable = false;
        right.scrollable = true;
        inspector = new Inspector(editor, right.body);

        timeline = new TimelinePanel(editor, gui);

        statusBar = gui.add(new Frame("").bare());
        statusBar.draggable = false;
        statusBar.inset(12.0f, 6.0f);
        statusBar.body.spacing = 2.0f;
        status = statusBar.stack(new Label(""));
        help = statusBar.stack(new Label("").tint(gui.theme.textOff).wrap());

        for (int i = 0; i < grips.length; i++) {
            int which = i;
            grips[i] = gui.add(new Frame("").bare().colour(0.0f, 0.0f, 0.0f, 0.0f));
            grips[i].draggable = false;
            splitters[i] = grips[i].add(new Splitter(i < 2).onMove((mx, my) -> resize(which, mx, my)));
            splitters[i].tip(Language.text(i < 2 ? "editor.trenner.breite" : "editor.trenner.hoehe"));
        }
    }

    private void resize(int which, float mx, float my) {
        float width = gui.screenWidth();
        float height = gui.screenHeight();
        boolean figure = editor.workspace() == Editor.Workspace.ANIMATION;

        if (which == 0) {
            float wanted = clamp(mx - MARGIN * 1.5f, SMALLEST, width * 0.42f);

            if (figure) {
                figureLeft = wanted;
            } else {
                leftWidth = wanted;
            }
        } else if (which == 1) {
            float wanted = clamp(width - mx - MARGIN * 1.5f, SMALLEST, width * 0.45f);

            if (figure) {
                figureRight = wanted;
            } else {
                rightWidth = wanted;
            }
        } else if (figure) {
            graphHeight = clamp(height - BOTTOM - my - MARGIN * 1.5f, 160.0f, height - MENU - BOTTOM - 180.0f);
        } else {
            lowerHeight = clamp(height - BOTTOM - my - MARGIN * 0.5f, 140.0f, height - MENU - BOTTOM - 160.0f);
        }
    }

    private static float clamp(float value, float low, float high) {
        return Math.max(low, Math.min(Math.max(high, low), value));
    }

    boolean resizing() {
        for (Splitter splitter : splitters) {
            if (splitter.dragging()) {
                return true;
            }
        }
        return false;
    }

    private void grip(int which, boolean shown, float x, float y, float w, float h) {
        Frame frame = grips[which];
        frame.visible = shown;
        frame.at(x, y);
        frame.size(w, h);
        splitters[which].at(0.0f, 0.0f);
        splitters[which].size(w, h);
    }

    void finish() {
        hint = gui.add(new Frame("").bare());
        hint.draggable = false;
        hint.colour(0.05f, 0.055f, 0.07f, 0.82f);
        hint.fitContent();
        hintText = hint.stack(new Label(""));

        dialog = gui.add(new Frame(""));
        dialog.draggable = false;
        dialog.anchor(0.5f, 0.3f);
        dialog.visible = false;
        dialogTitle = dialog.stack(new Label(""));
        dialogField = dialog.stack(new TextField());
        dialogField.maxLength = 40;
        dialogList = dialog.stack(Panel.column());
        dialogList.spacing = 4.0f;
        Panel buttons = dialog.stack(Panel.even(2));
        dialogOk = buttons.add(new Button(Language.text("editor.ok")).onPress(this::confirm));
        buttons.add(new Button(Language.text("editor.abbrechen")).onPress(this::closeDialog));

        helpFrame = gui.add(new Frame(""));
        helpFrame.key("editor.hilfe.titel");
        helpFrame.draggable = false;
        helpFrame.scrollable = true;
        helpFrame.anchor(0.5f, 0.5f);
        helpFrame.visible = false;
        fillHelp();
    }

    Outline outline() {
        return outline;
    }

    Inspector inspector() {
        return inspector;
    }

    TimelinePanel timeline() {
        return timeline;
    }

    boolean sidebars() {
        return sidebars;
    }

    void sidebars(boolean on) {
        sidebars = on;
    }

    void openSequence(String name) {
        timeline.open(name);
    }

    void close() {
        timeline.close();
    }

    void rebuilt() {
        outline.rebuilt();
        inspector.rebuilt();
        terrainShown = false;
    }

    void keep() {
        inspector.keep();
    }

    void showFiles() {
        sidebars = true;
        tabs.select(1);
    }

    boolean dialogOpen() {
        return dialog != null && dialog.visible || helpFrame != null && helpFrame.visible;
    }

    void ask(String titleKey, String placeholderKey, Consumer<String> action) {
        dialog.key(titleKey);
        dialogTitle.visible = false;
        dialogField.visible = true;
        dialogField.text("");
        dialogField.placeholder(Language.text(placeholderKey));
        dialogList.clear();
        dialogOk.visible = true;
        dialogAction = action;
        dialog.size(460.0f, 0.0f);
        dialog.fitHeight();
        dialog.visible = true;
        gui.focus(dialogField);
    }

    void choose(String titleKey, List<String> options, Consumer<String> action) {
        dialog.key(titleKey);
        dialogTitle.visible = false;
        dialogField.visible = false;
        dialogList.clear();
        dialogOk.visible = false;

        for (String option : options) {
            dialogList.add(new Button(option).leftAligned().onPress(() -> {
                closeDialog();
                action.accept(option);
            }));
        }
        if (options.isEmpty()) {
            dialogList.add(new Label(Language.text("editor.leer")).tint(gui.theme.textOff));
        }

        dialogAction = null;
        dialog.size(460.0f, 0.0f);
        dialog.fitHeight();
        dialog.visible = true;
    }

    void help(boolean on) {
        helpFrame.visible = on;
    }

    boolean helpShown() {
        return helpFrame.visible;
    }

    boolean cancelDialog() {
        if (dialog.visible) {
            closeDialog();
            return true;
        }
        if (helpFrame.visible) {
            helpFrame.visible = false;
            return true;
        }
        return false;
    }

    boolean asking() {
        return dialog.visible && dialogField.visible;
    }

    void confirm() {
        String text = dialogField.text().trim();
        Consumer<String> action = dialogAction;
        closeDialog();

        if (action != null && !text.isEmpty()) {
            action.accept(text);
        }
    }

    private void closeDialog() {
        dialog.visible = false;
        dialogAction = null;
        gui.focus(null);
    }

    void refresh(float dt) {
        float width = gui.screenWidth();
        float height = gui.screenHeight();
        Editor.Workspace workspace = editor.workspace();
        boolean playing = editor.playing();
        boolean animation = workspace == Editor.Workspace.ANIMATION;
        boolean designing = workspace == Editor.Workspace.UI && !playing;
        boolean sides = sidebars && !playing;
        leftWidth = clamp(leftWidth, SMALLEST, width * 0.42f);
        rightWidth = clamp(rightWidth, SMALLEST, width * 0.45f);
        figureLeft = clamp(figureLeft, SMALLEST, width * 0.42f);
        figureRight = clamp(figureRight, SMALLEST, width * 0.45f);
        lowerHeight = clamp(lowerHeight, 140.0f, height - MENU - BOTTOM - 160.0f);

        menuBar.visible = !playing;
        menuBar.at(0.0f, 0.0f);
        menuBar.size(width, MENU);

        for (int i = 0; i < workspaces.length; i++) {
            workspaces[i].selected = workspace.ordinal() == i;
        }

        cameraButton.caption = Language.text(editor.flying() ? "editor.kamera.aus" : "editor.kamera.an");
        cameraButton.selected = editor.flying();

        float leftShown = sides && !animation ? leftWidth : 0.0f;
        float rightShown = sides && !animation ? rightWidth : 0.0f;
        float top = MENU + MARGIN;
        boolean lowerShown = workspace == Editor.Workspace.TIMELINE && !playing;
        float lower = lowerShown ? lowerHeight + MARGIN : 0.0f;
        float tall = Math.max(height - top - BOTTOM - MARGIN - lower, 120.0f);

        left.visible = sides && !animation && !designing;
        left.at(MARGIN, top);
        left.size(leftWidth, tall);
        right.visible = sides && !animation && !designing;
        right.at(width - rightWidth - MARGIN, top);
        right.size(rightWidth, tall);

        boolean strip = !playing && (workspace == Editor.Workspace.WORLD || workspace == Editor.Workspace.TIMELINE);
        toolStrip.visible = strip;
        toolStrip.at(MARGIN * 2.0f + leftShown, top);
        toolStrip.size(Math.max(width - leftShown - rightShown - MARGIN * 4.0f, 200.0f), TOOLS);

        timeline.visible(lowerShown);
        timeline.frame().at(MARGIN, height - BOTTOM - lowerHeight);
        timeline.frame().size(width - MARGIN * 2.0f, lowerHeight - MARGIN);

        editor.animation().visible(animation && !playing);
        float half = (GRIP - MARGIN) * 0.5f;

        if (animation && !playing) {
            float space = height - top - BOTTOM - MARGIN;
            float graph = graphHeight > 0.0f ? Math.min(graphHeight, space - 180.0f) : Math.max(space * 0.46f, 260.0f);
            editor.animation().layout(MARGIN, top, width - MARGIN * 2.0f, space, figureLeft, figureRight, graph, MARGIN);
            float upper = space - graph - MARGIN;
            grip(0, true, MARGIN + figureLeft - half, top, GRIP, upper);
            grip(1, true, width - MARGIN - figureRight - MARGIN - half, top, GRIP, upper);
            grip(2, true, MARGIN, top + upper - half, width - MARGIN * 2.0f, GRIP);
        } else if (designing) {
            editor.ui().layout(MARGIN, top, width - MARGIN * 2.0f, tall, leftWidth, rightWidth, MARGIN);
            grip(0, true, MARGIN + leftWidth - half, top, GRIP, tall);
            grip(1, true, width - rightWidth - MARGIN * 2.0f - half, top, GRIP, tall);
            grip(2, false, 0.0f, 0.0f, 1.0f, 1.0f);
        } else {
            grip(0, left.visible, MARGIN + leftWidth - half, top, GRIP, tall);
            grip(1, right.visible, width - rightWidth - MARGIN * 2.0f - half, top, GRIP, tall);
            grip(2, lowerShown, MARGIN, height - BOTTOM - lowerHeight - MARGIN - half, width - MARGIN * 2.0f, GRIP);
        }

        statusBar.visible = true;
        statusBar.at(MARGIN, height - BOTTOM);
        statusBar.size(width - MARGIN * 2.0f, BOTTOM - MARGIN);

        for (int i = 0; i < tools.length; i++) {
            tools[i].selected = editor.activeTool().ordinal() == i + 1;
        }
        snap.caption = Language.text(editor.snapping() ? "editor.raster.an" : "editor.raster.aus");
        status.caption = animation ? editor.animation().status() + "   |   " + editor.worldName() : editor.statusText();
        help.caption = Language.text(helpKey(workspace, playing));

        hint.visible = !playing && !designing && (editor.flying() || !sides);
        hintText.caption = Language.text(editor.flying()
                ? (animation ? "editor.modus.figur" : "editor.modus.kamera") : "editor.modus.zeiger");
        hint.at((width - hint.width) * 0.5f, top + (strip ? TOOLS + MARGIN : 0.0f));

        if (dialog.visible) {
            dialog.at((width - dialog.width) * 0.5f, height * 0.25f);
        }
        if (helpFrame.visible) {
            float wide = Math.min(760.0f, width - 80.0f);
            float high = Math.min(620.0f, height - 120.0f);
            helpFrame.size(wide, high);
            helpFrame.at((width - wide) * 0.5f, (height - high) * 0.5f);
        }

        if (playing || animation || designing) {
            timeline.refresh(dt);
            return;
        }

        timeline.refresh(dt);

        if (tabs.selected() == 1) {
            files.refresh(dt);
        } else if (editor.tool() == Editor.Tool.NONE) {
            outline.refresh();
        }

        if (workspace == Editor.Workspace.TERRAIN) {
            if (!terrainShown || shownWorkspace != workspace) {
                right.body.clear();
                right.key("editor.formen.titel");
                terrainPanel = new TerrainPanel(editor, right.body);
                terrainShown = true;
            }
            terrainPanel.refresh();
        } else {
            if (shownWorkspace == Editor.Workspace.TERRAIN || terrainShown) {
                right.key("editor.eigenschaften");
                terrainShown = false;
                inspector.rebuilt();
            }
            inspector.refresh();
        }
        shownWorkspace = workspace;
    }

    private static String helpKey(Editor.Workspace workspace, boolean playing) {
        if (playing) {
            return "editor.leiste.spiel";
        }
        return switch (workspace) {
            case TERRAIN -> "editor.leiste.gelaende";
            case ANIMATION -> "editor.leiste.animation";
            case TIMELINE -> "editor.leiste.zeitleiste";
            case UI -> "editor.leiste.oberflaeche";
            default -> "editor.leiste.welt";
        };
    }

    private Menu fileMenu() {
        Menu menu = new Menu(Language.text("editor.menue.datei"));
        menu.item("editor.menue.neu", "", () -> editor.ask("editor.neu.titel", "editor.neu.name", editor::newWorld));
        menu.item("editor.menue.oeffnen", "", () -> choose("editor.oeffnen.titel", worlds(), editor::openWorld));
        menu.separator();
        menu.item("editor.menue.speichern", "Strg+S", editor::save);
        menu.item("editor.menue.bauteil", "", () -> editor.ask("editor.bauteil", "editor.bauteil.name", editor::savePrefab),
                () -> !editor.selected().isEmpty());
        menu.separator();
        menu.item("editor.menue.beenden", "", editor::quit);
        menu.tip(Language.text("editor.menue.datei.tipp"));
        return menu;
    }

    private Menu editMenu() {
        Menu menu = new Menu(Language.text("editor.menue.bearbeiten"));
        menu.item("editor.menue.rueckgaengig", "Strg+Z", editor::undo, editor::canUndo);
        menu.item("editor.menue.wiederholen", "Strg+Y", editor::redo, editor::canRedo);
        menu.separator();
        menu.item("editor.menue.verdoppeln", "Strg+D", editor::duplicate, () -> !editor.selected().isEmpty());
        menu.item("editor.menue.loeschen", "Entf", editor::remove, () -> !editor.selected().isEmpty()
                || editor.workspace() == Editor.Workspace.ANIMATION);
        menu.separator();
        menu.item("editor.menue.alles", "Strg+A", editor::selectAll);
        menu.item("editor.menue.nichts", "Esc", () -> editor.select(null), () -> !editor.selected().isEmpty());
        menu.tip(Language.text("editor.menue.bearbeiten.tipp"));
        return menu;
    }

    private Menu insertMenu() {
        Menu menu = new Menu(Language.text("editor.menue.einfuegen"));
        menu.item("editor.neu.wuerfel", "", () -> editor.add("wuerfel"));
        menu.item("editor.neu.kugel", "", () -> editor.add("kugel"));
        menu.item("editor.neu.licht", "", () -> editor.add("licht"));
        menu.item("editor.neu.figur", "", () -> editor.add("figur"));
        menu.item("editor.neu.punkt", "", () -> editor.add("punkt"));
        menu.separator();
        menu.item("editor.neu.dateien", "", this::showFiles);
        menu.tip(Language.text("editor.menue.einfuegen.tipp"));
        return menu;
    }

    private Menu viewMenu() {
        Menu menu = new Menu(Language.text("editor.menue.ansicht"));
        menu.toggle("editor.menue.kamera", "Tab", editor::flying, () -> editor.flying(!editor.flying()));
        menu.item("editor.menue.hinsehen", "F", editor::focus, () -> !editor.selected().isEmpty());
        menu.toggle("editor.menue.raster", "", editor::snapping, editor::toggleSnap);
        menu.toggle("editor.menue.leisten", "", () -> sidebars, () -> sidebars = !sidebars);
        menu.toggle("editor.menue.leistung", "F3", editor::statsShown, () -> editor.showStats(!editor.statsShown()));
        menu.toggle("editor.menue.fluessig", "", editor::smoothPreview, () -> editor.smoothPreview(!editor.smoothPreview()));
        menu.separator();
        menu.item("editor.menue.spielen", "F5", () -> editor.play(true));
        menu.tip(Language.text("editor.menue.ansicht.tipp"));
        return menu;
    }

    private Menu helpMenu() {
        Menu menu = new Menu(Language.text("editor.menue.hilfe"));
        menu.item("editor.hilfe.erste", "F1", () -> help(true));
        menu.tip(Language.text("editor.menue.hilfe.tipp"));
        return menu;
    }

    private List<String> worlds() {
        List<String> names = new java.util.ArrayList<>();

        for (String file : Resources.list("/worlds")) {
            if (file.endsWith(".world")) {
                names.add(file.substring(0, file.length() - 6));
            }
        }
        return names;
    }

    private void fillHelp() {
        Panel body = helpFrame.body;
        body.add(new Label(Language.text("editor.hilfe.willkommen")).wrap());
        String[] sections = { "start", "kamera", "auswahl", "bereiche", "animation", "speichern" };

        for (String section : sections) {
            body.gap(6.0f);
            body.add(new Label(Language.text("editor.hilfe." + section)));
            body.add(new Label(Language.text("editor.hilfe." + section + ".text")).tint(gui.theme.textOff).wrap());
        }

        body.gap(10.0f);
        Checkbox again = body.add(new Checkbox(Language.text("editor.hilfe.start.zeigen")).checked(editor.helpAtStart()));
        again.onChange(editor::helpAtStart);
        body.add(new Button(Language.text("editor.hilfe.los")).onPress(() -> help(false)));
    }
}
