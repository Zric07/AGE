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

    public static void terrain(WorldDocument doc, String shape, int size, float height, boolean water) {
        TerrainDesk.write(doc, com.example.engine.terrain.Heightmap.Shape.named(shape), size, height, 5, water, true);
    }

    public static List<String> layers(WorldDocument doc) {
        return TerrainDesk.layerNames(doc);
    }

    public static com.example.engine.ui.UiDocument.Element template(String type) {
        return UiWorkspace.template(type, type);
    }

    public static String[] palette() {
        return UiWorkspace.PALETTE.clone();
    }

    public static int modelShots(String path) {
        return AssetBrowser.model(path).size();
    }
}
