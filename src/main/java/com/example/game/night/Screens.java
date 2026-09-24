package com.example.game.night;

import java.util.List;
import java.util.Locale;

import com.example.engine.ui.Bar;
import com.example.engine.ui.Button;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Menus;
import com.example.engine.ui.Panel;
import com.example.engine.ui.TextField;
import com.example.engine.ui.Theme;

public class Screens {
    public interface Actions {
        void solo();

        void createRoom();

        void connect();

        void searchLan();

        void enterRoom();

        void startNight();

        void chooseMap(String file);

        void leaveRoom();

        void backToMenu();

        void resume();

        void options();

        void quit();
    }

    private static final int LOBBY_ROWS = Match.MAX_PLAYERS;
    private static final float BUTTON = 46.0f;

    private final Theme theme;
    private final Menus menus;

    private final Frame maps;

    private final TextField nameField;
    private final TextField roomField;
    private final TextField hostField;

    private final Label menuNote;
    private final Label lobbyTitle;
    private final Label lobbyNote;
    private final Label[] lobbyRows = new Label[LOBBY_ROWS];
    private final Button startButton;
    private final Button[] mapButtons;
    private final Label[] mapHints;
    private final List<GameMap> mapList = GameMap.all();

    private final Label clock;
    private final Label roleLine;
    private final Label attemptLine;
    private final Bar health;
    private final Bar stamina;
    private final Frame flash;
    private final Label loadingNote;
    private final Label bannerBig;
    private final Label bannerSmall;
    private final Label bannerLines;
    private final Button bannerBack;

    private String chosenMap = "";

    public Screens(Menus menus, Theme theme, Actions actions) {
        this.menus = menus;
        this.theme = theme;

        Language.bundle("nacht");

        Frame menu = menus.page("start").column(460.0f, 0.30f);

        menu.stack(new Label("").centred(true).size(2.10f)).key("nacht.titel");
        menuNote = menu.stack(new Label("").centred(true).tint(theme.textOff)).key("nacht.untertitel");

        menu.gap(22.0f);
        nameField = menu.stack(new TextField().hint("nacht.spielername").text("Spieler").prefer(0, BUTTON - 6.0f));
        Panel room = menu.stack(Panel.even(2));
        roomField = room.add(new TextField().hint("nacht.raumname").text("Halle"));
        hostField = room.add(new TextField().hint("nacht.adresse").text("localhost"));
        roomField.prefHeight = BUTTON - 6.0f;
        hostField.prefHeight = BUTTON - 6.0f;

        menu.gap(18.0f);
        button(menu, "nacht.alleine", actions::solo);

        Panel online = menu.stack(Panel.even(2));
        online.spacing = 9.0f;
        button(online, "nacht.erstellen", actions::createRoom);
        button(online, "nacht.betreten", actions::enterRoom);
        button(online, "nacht.suchen", actions::searchLan);
        button(online, "nacht.verbinden", actions::connect);

        menu.gap(12.0f);
        Panel bottom = menu.stack(Panel.even(2));
        bottom.spacing = 9.0f;
        button(bottom, "optionen.titel", actions::options);
        button(bottom, "nacht.beenden", actions::quit);

        Frame lobby = menus.page("lobby").column(460.0f, 0.30f);

        lobbyTitle = lobby.stack(new Label("").centred(true).size(1.70f));
        lobbyNote = lobby.stack(new Label("").centred(true).tint(theme.textOff)).key("nacht.warte");
        lobby.gap(20.0f);

        Panel seats = lobby.stack(Panel.column());
        seats.padding = 10.0f;
        seats.spacing = 6.0f;
        seats.background = theme.section;

        for (int i = 0; i < LOBBY_ROWS; i++) {
            lobbyRows[i] = seats.add(new Label("").tint(theme.textOff));
            lobbyRows[i].prefHeight = 30.0f;
        }

        lobby.gap(20.0f);
        startButton = button(lobby, "nacht.starten", actions::startNight);
        button(lobby, "nacht.verlassen", actions::leaveRoom);

        maps = new Frame("");
        maps.key("nacht.karte");
        maps.anchor(0.80f, 0.5f);
        maps.size(340.0f, 0.0f);
        maps.fitHeight();
        mapButtons = new Button[mapList.size()];
        mapHints = new Label[mapList.size()];

        for (int i = 0; i < mapList.size(); i++) {
            GameMap map = mapList.get(i);

            mapButtons[i] = maps.stack(new Button(map.name()).onPress(() -> actions.chooseMap(map.file)));
            mapButtons[i].prefHeight = BUTTON;
            mapHints[i] = maps.stack(new Label(map.description()).tint(theme.textOff));
            maps.gap(4.0f);
        }

        menus.panel("start", maps);
        menus.panel("lobby", maps);

        Frame loading = menus.page("loading").column(520.0f);
        loadingNote = loading.stack(new Label("").centred(true).size(1.30f));

        Frame banner = menus.page("banner").column(640.0f);
        bannerBig = banner.stack(new Label("").centred(true).size(2.10f));
        bannerSmall = banner.stack(new Label("").centred(true));
        bannerLines = banner.stack(new Label("").centred(true).tint(theme.textOff));
        banner.gap(26.0f);
        bannerBack = button(banner, "nacht.menue", actions::backToMenu);

        Frame pause = menus.page("pause").column(360.0f).colour(0.02f, 0.022f, 0.028f, 0.82f);
        pause.stack(new Label("").centred(true).size(1.70f)).key("nacht.pause");
        pause.gap(22.0f);
        button(pause, "nacht.weiter", actions::resume);
        button(pause, "optionen.titel", actions::options);
        button(pause, "nacht.menue", actions::backToMenu);
        button(pause, "nacht.beenden", actions::quit);

        Frame hud = menus.overlay("hud", new Frame(""));
        hud.key("nacht.hud");
        hud.at(28.0f, 28.0f);
        hud.size(300.0f, 0.0f);
        hud.fitHeight();

        clock = hud.stack(new Label("15:00").size(1.05f));
        roleLine = hud.stack(new Label(""));
        attemptLine = hud.stack(new Label(""));
        health = hud.stack(new Bar(""));
        stamina = hud.stack(new Bar("").color(0.35f, 0.62f, 0.85f));

        Frame crosshair = menus.overlay("crosshair");
        crosshair.size(5.0f, 5.0f);
        crosshair.centred();
        crosshair.colour(0.92f, 0.93f, 0.95f, 0.55f);

        flash = menus.overlay("flash");
        flash.fullscreen = true;
        flash.colour(0.75f, 0.05f, 0.05f, 0.0f);

        Language.onChange(this::retitle);

        menus.open("hud");
        menus.show("start");
    }

    private static Button button(Frame frame, String key, Button.Action action) {
        Button made = frame.stack(new Button("").onPress(action));

        made.key(key);
        made.prefHeight = BUTTON;
        return made;
    }

    private static Button button(Panel panel, String key, Button.Action action) {
        Button made = panel.add(new Button("").onPress(action));

        made.key(key);
        made.prefHeight = BUTTON;
        return made;
    }

    private void retitle() {
        for (int i = 0; i < mapList.size(); i++) {
            mapHints[i].caption = mapList.get(i).description();
        }
        markMap(chosenMap);
    }

    public String playerName() {
        return nameField.text().isBlank() ? "Spieler" : nameField.text();
    }

    public String roomName() {
        return roomField.text().isBlank() ? "Halle" : roomField.text();
    }

    public String hostName() {
        return hostField.text().isBlank() ? "localhost" : hostField.text();
    }

    public void hostName(String address) {
        hostField.text(address);
    }

    public void note(String text) {
        menuNote.key = null;
        menuNote.caption = text;
    }

    public void showLoading(String mapTitle) {
        menus.show("loading");
        loadingNote.key("nacht.laedt", mapTitle);
    }

    public void flash(float strength) {
        menus.showOverlay("flash", strength > 0.01f);
        flash.colour[3] = Math.min(Math.max(strength, 0.0f), 0.55f);
    }

    public void showMenu(String chosenMap) {
        menus.show("start");
        markMap(chosenMap);
    }

    public void showLobby(Match match, boolean hosting, String roomTitle) {
        menus.show("lobby");
        maps.visible = hosting;

        lobbyTitle.caption = roomTitle;
        lobbyNote.key(hosting ? "nacht.gastgeber" : "nacht.wartegast", GameMap.byFile(match.map()).name());

        List<Participant> players = match.players();

        for (int i = 0; i < lobbyRows.length; i++) {
            boolean used = i < players.size();

            if (used) {
                lobbyRows[i].key = null;
                lobbyRows[i].caption = (i + 1) + ".  " + players.get(i).name;
            } else {
                lobbyRows[i].key("nacht.frei", i + 1);
            }
            lobbyRows[i].tint(used ? theme.text : theme.textOff);
        }

        startButton.enabled = hosting;
        startButton.key(hosting ? "nacht.starten" : "nacht.gaststartet");

        markMap(match.map());
    }

    public void showHunt(boolean aiming, boolean paused) {
        if (paused) {
            if (!"pause".equals(menus.current()) && !"optionen".equals(menus.current())) {
                menus.show("pause");
            }
        } else {
            menus.close();
        }
        menus.showOverlay("crosshair", aiming);
    }

    public void showBanner(String big, String small, String lines, boolean closable) {
        menus.show("banner");
        bannerBig.caption = big;
        bannerSmall.caption = small;
        bannerLines.caption = lines;
        bannerBack.visible = closable;
    }

    public void hunt(float secondsLeft, Role role, int attempt, int alive,
                     float healthFraction, float staminaFraction, String watching) {
        int minutes = (int) (secondsLeft / 60.0f);
        int seconds = (int) (secondsLeft % 60.0f);

        clock.caption = String.format(Locale.ROOT, "%d:%02d", minutes, seconds);
        clock.tint(secondsLeft < 60.0f ? theme.accent : theme.text);

        roleLine.caption = watching.isEmpty()
                ? Language.text("nacht.rolle", role.label(), alive)
                : Language.text("nacht.zuschauer", watching);
        roleLine.tint(role == Role.MONSTER ? theme.accent : theme.text);

        attemptLine.caption = Language.text("nacht.versuch", attempt, Match.ATTEMPTS);

        health.fraction(healthFraction);
        health.caption = Language.text("nacht.leben", Math.round(healthFraction * 100.0f));
        health.visible = watching.isEmpty();

        stamina.fraction(staminaFraction);
        stamina.caption = Language.text("nacht.ausdauer", Math.round(staminaFraction * 100.0f));
        stamina.visible = watching.isEmpty();
    }

    private void markMap(String chosen) {
        chosenMap = chosen;

        for (int i = 0; i < mapButtons.length; i++) {
            GameMap map = mapList.get(i);

            mapButtons[i].caption = map.name();
            mapButtons[i].selected = map.file.equals(chosen);
        }
    }
}
