package com.example.engine.addon;

import java.util.List;

import com.example.engine.ui.Language;

public final class AddonType {
    public interface Maker {
        Addon make(Place place, Values values);
    }

    public interface Presets {
        String preset(String setting, Values current);
    }

    public final String name;
    public final List<Setting> settings;
    private final Maker maker;
    private String title;
    private String tip;
    private Presets presets;

    public AddonType(String name, Maker maker, Setting... settings) {
        this.name = name;
        this.maker = maker;
        this.settings = List.of(settings);

        for (Setting setting : settings) {
            setting.owner = name;
        }
    }

    public AddonType presets(Presets wanted) {
        presets = wanted;
        return this;
    }

    public String preset(String setting, Values current) {
        return presets == null ? null : presets.preset(setting, current);
    }

    public AddonType title(String text) {
        title = text;
        return this;
    }

    public AddonType tip(String text) {
        tip = text;
        return this;
    }

    public String title() {
        if (title != null) {
            return title;
        }
        String text = Language.text("addon." + name);
        return text.equals("addon." + name) ? name : text;
    }

    public String tip() {
        if (tip != null) {
            return tip;
        }
        String text = Language.text("addon." + name + ".tipp");
        return text.equals("addon." + name + ".tipp") ? "" : text;
    }

    public Setting setting(String wanted) {
        for (Setting setting : settings) {
            if (setting.name.equals(wanted)) {
                return setting;
            }
        }
        return null;
    }

    public Addon make(Place place, Values values) {
        return maker.make(place, values);
    }
}
