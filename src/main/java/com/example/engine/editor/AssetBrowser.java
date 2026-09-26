package com.example.engine.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.example.engine.assets.Resources;
import com.example.engine.math.Matrix;
import com.example.engine.mesh.Mesh;
import com.example.engine.model.Actor;
import com.example.engine.model.Model;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.scene.TextureFolder;
import com.example.engine.ui.Button;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.Text;
import com.example.engine.ui.TextField;
import com.example.engine.ui.Theme;
import com.example.engine.world.Prefab;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

final class AssetBrowser {
    private static final float RESCAN = 2.0f;
    private static final float[] EMPTY = { 1.0f, 1.0f, 1.0f, 0.08f };
    private static final float[] WHITE = { 1.0f, 1.0f, 1.0f, 1.0f };

    record Asset(String kind, String path, String name) {
    }

    private final class Tile extends Button {
        final Asset asset;
        final String key;

        Tile(Asset asset) {
            super(asset.name());
            this.asset = asset;
            this.key = "datei:" + asset.path();
            onPress(() -> use(asset));
        }

        @Override
        protected float naturalWidth(Text text, Theme theme) {
            return 118.0f;
        }

        @Override
        protected float naturalHeight(Text text, Theme theme) {
            return 118.0f + text.height(theme.scale * 0.8f);
        }

        @Override
        public void draw(Text text, Theme theme) {
            float side = Math.min(width, height - text.height(theme.scale * 0.8f)) - 6.0f;
            float left = x + (width - side) * 0.5f;
            text.rect(x, y, width, height, hovered ? theme.buttonHover : theme.field);
            text.rect(left, y + 3.0f, side, side, EMPTY);

            float[] uv = thumbnails.find(key);

            if (uv != null) {
                text.image(left, y + 3.0f, side, side, uv[0], uv[1], uv[2], uv[3], WHITE);
            } else if (!thumbnails.known(key)) {
                request(this);
            }
            if (uv == null) {
                String sign = thumbnails.failed(key) || !pictured(asset.kind()) ? asset.kind().toUpperCase(Locale.ROOT) : "...";
                float scale = theme.scale * 0.8f;
                text.draw(sign, left + (side - text.width(sign, scale)) * 0.5f, y + side * 0.5f - 6.0f, scale, theme.textOff);
            }

            float scale = theme.scale * 0.8f;
            String name = text.fit(asset.name(), width - 6.0f, scale);
            text.draw(name, x + (width - text.width(name, scale)) * 0.5f, y + side + 5.0f, scale, theme.text);
        }
    }

    private final Editor editor;
    private final Thumbnails thumbnails;
    private final Panel page;
    private final TextField search;
    private final Panel grid;
    private final Label info;
    private List<Asset> assets = new ArrayList<>();
    private String shown = "";
    private float scanIn;

    AssetBrowser(Editor editor, Panel page) {
        this.editor = editor;
        this.thumbnails = editor.thumbnails();
        this.page = page;

        search = page.add(new TextField());
        search.placeholder(Language.text("editor.dateien.suchen"));
        search.maxLength = 60;
        info = page.add(new Label(""));
        grid = page.add(Panel.grid(2));
        grid.spacing = 6.0f;
    }

    void refresh(float dt) {
        scanIn -= dt;

        if (scanIn <= 0.0f) {
            assets = scan();
            scanIn = RESCAN;
        }

        String filter = search.text().trim().toLowerCase(Locale.ROOT);
        StringBuilder key = new StringBuilder(filter);

        for (Asset asset : assets) {
            key.append('|').append(asset.path());
        }
        if (key.toString().equals(shown)) {
            return;
        }

        shown = key.toString();
        float scroll = page.scroll;
        grid.clear();
        int count = 0;

        for (Asset asset : assets) {
            if (filter.isEmpty() || asset.name().toLowerCase(Locale.ROOT).contains(filter)
                    || asset.kind().contains(filter)) {
                grid.add(new Tile(asset));
                count++;
            }
        }

        info.caption = Language.text("editor.dateien.anzahl", count);
        page.scroll = scroll;
    }

    static List<Asset> scan() {
        List<Asset> found = new ArrayList<>();

        for (String file : Resources.list("/models")) {
            String lower = file.toLowerCase(Locale.ROOT);

            if (lower.endsWith(".glb") || lower.endsWith(".gltf") || lower.endsWith(".fbx") || lower.endsWith(".obj")) {
                found.add(new Asset("modell", "/models/" + file, stem(file)));
            }
        }
        for (String file : Resources.list("/prefabs")) {
            if (file.endsWith(".prefab")) {
                found.add(new Asset("bauteil", Prefab.path(stem(file)), stem(file)));
            }
        }
        for (String folder : Resources.folders("/textures")) {
            if (!colorMap("/textures/" + folder).isEmpty()) {
                found.add(new Asset("textur", "/textures/" + folder, folder));
            }
        }
        for (String file : Resources.list("/sequences")) {
            if (file.endsWith(".seq")) {
                found.add(new Asset("film", "/sequences/" + file, stem(file)));
            }
        }
        return found;
    }

    private void use(Asset asset) {
        switch (asset.kind()) {
            case "textur" -> editor.texture(asset.path().substring("/textures/".length()));
            case "film" -> editor.openSequence(asset.name());
            default -> editor.place(asset.path());
        }
    }

    private static boolean pictured(String kind) {
        return !kind.equals("film");
    }

    private void request(Tile tile) {
        Asset asset = tile.asset;

        switch (asset.kind()) {
            case "modell" -> thumbnails.request(tile.key, () -> model(asset.path()));
            case "bauteil" -> thumbnails.request(tile.key, () -> prefab(asset.name()));
            case "textur" -> {
                String map = colorMap(asset.path());

                if (!map.isEmpty()) {
                    thumbnails.requestImage(tile.key, map);
                }
            }
            default -> {
            }
        }
    }

    static List<Thumbnails.Shot> model(String path) {
        if (path.toLowerCase(Locale.ROOT).endsWith(".obj")) {
            return List.of(new Thumbnails.Shot(Mesh.loadObj(path), Material.matt(0.7f, 0.7f, 0.7f),
                    Matrix.identity().toArray()));
        }

        Actor actor = Model.load(path).spawn(new Scene());
        actor.update(0.0f);
        return shots(actor.parts());
    }

    static List<Thumbnails.Shot> prefab(String name) {
        World world = new World(new Scene());
        new WorldFile().loadText(world, "prefab " + name + " 0 0 0\n");
        return shots(world.scene.nodes());
    }

    static List<Thumbnails.Shot> material(Material material) {
        return List.of(new Thumbnails.Shot(Mesh.sphere(24, 32), material, Matrix.identity().toArray()));
    }

    private static List<Thumbnails.Shot> shots(List<Node> nodes) {
        List<Thumbnails.Shot> shots = new ArrayList<>();

        for (Node node : nodes) {
            if (node.mesh == null || node.material == null) {
                continue;
            }

            Matrix matrix = node.model();

            if (node.skeleton != null && node.skeleton.palette() != null && node.skeleton.palette().length >= 16) {
                Matrix bind = new Matrix();
                System.arraycopy(node.skeleton.palette(), 0, bind.m, 0, 16);
                matrix = matrix.multiply(bind);
            }
            shots.add(new Thumbnails.Shot(node.mesh, node.material, matrix.toArray()));
        }
        return shots;
    }

    private static String colorMap(String folder) {
        for (String file : Resources.list(folder)) {
            if ("farbe".equals(TextureFolder.kind(file))) {
                return folder + "/" + file;
            }
        }
        return "";
    }

    private static String stem(String file) {
        int dot = file.lastIndexOf('.');
        return dot > 0 ? file.substring(0, dot) : file;
    }
}
