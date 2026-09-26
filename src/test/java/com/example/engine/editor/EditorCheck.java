package com.example.engine.editor;

import java.util.ArrayList;
import java.util.List;

public final class EditorCheck {
    private EditorCheck() {
    }

    public static List<String> assets() {
        List<String> names = new ArrayList<>();

        for (AssetBrowser.Asset asset : AssetBrowser.scan()) {
            names.add(asset.kind() + ":" + asset.path());
        }
        return names;
    }

    public static int prefabShots(String name) {
        return AssetBrowser.prefab(name).size();
    }

    public static int modelShots(String path) {
        return AssetBrowser.model(path).size();
    }
}
