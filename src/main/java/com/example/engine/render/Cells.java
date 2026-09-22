package com.example.engine.render;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;
import com.example.engine.scene.Node;

public final class Cells {
    public static final float SIZE = 16.0f;
    public static final int MOST = 64;

    static final class Cell {
        final List<Node> nodes = new ArrayList<>();
        final float[] box = new float[6];
        boolean listed;
    }

    private final List<Cell> used = new ArrayList<>();
    private Cell[] cells = new Cell[0];
    private int columns;
    private float originX;
    private float originZ;
    private float size = SIZE;
    private int rows;

    private Node[] known = new Node[0];
    private int[] where = new int[0];
    private int[] seen = new int[0];
    private int knownCount = -1;
    private final List<Cell> emptied = new ArrayList<>();

    public void update(List<Node> nodes) {
        if (nodes.size() != knownCount) {
            rebuild(nodes);
            return;
        }

        for (int i = 0; i < knownCount; i++) {
            Node node = nodes.get(i);

            if (node != known[i]) {
                rebuild(nodes);
                return;
            }

            int changes = node.changes();

            if (changes != seen[i] && where[i] >= 0) {
                seen[i] = changes;
                move(i, node);
            }
        }

        for (Cell cell : emptied) {
            refit(cell);
        }
        emptied.clear();
    }

    private void move(int i, Node node) {
        int index = indexOf(node.center());
        Cell cell = cells[where[i]];

        if (index != where[i]) {
            cell.nodes.remove(node);
            emptied.add(cell);
            where[i] = index;
            cell = place(node, index);
        }

        grow(cell.box, node.box());
    }

    private void refit(Cell cell) {
        if (cell.nodes.isEmpty()) {
            if (cell.listed) {
                used.remove(cell);
                cell.listed = false;
            }
            return;
        }

        System.arraycopy(cell.nodes.get(0).box(), 0, cell.box, 0, 6);

        for (Node node : cell.nodes) {
            grow(cell.box, node.box());
        }
    }

    private void rebuild(List<Node> nodes) {
        for (Cell cell : used) {
            cell.nodes.clear();
            cell.listed = false;
        }
        used.clear();
        emptied.clear();

        knownCount = nodes.size();

        if (known.length < knownCount) {
            known = new Node[knownCount * 2];
            where = new int[knownCount * 2];
            seen = new int[knownCount * 2];
        }

        float lowX = Float.MAX_VALUE, lowZ = Float.MAX_VALUE;
        float highX = -Float.MAX_VALUE, highZ = -Float.MAX_VALUE;

        for (Node node : nodes) {
            Vertex c = node.center();
            lowX = Math.min(lowX, c.x);
            lowZ = Math.min(lowZ, c.z);
            highX = Math.max(highX, c.x);
            highZ = Math.max(highZ, c.z);
        }

        if (nodes.isEmpty()) {
            return;
        }

        size = Math.max(SIZE, Math.max(highX - lowX, highZ - lowZ) / (MOST - 1));
        columns = (int) ((highX - lowX) / size) + 1;
        rows = (int) ((highZ - lowZ) / size) + 1;
        originX = lowX;
        originZ = lowZ;

        if (cells.length < columns * rows) {
            cells = new Cell[columns * rows];
        }

        for (int i = 0; i < knownCount; i++) {
            Node node = nodes.get(i);
            known[i] = node;
            seen[i] = node.changes();
            where[i] = -1;

            if (node.mesh != null) {
                where[i] = indexOf(node.center());
                grow(place(node, where[i]).box, node.box());
            }
        }
    }

    private Cell place(Node node, int index) {
        Cell cell = cells[index];

        if (cell == null) {
            cell = cells[index] = new Cell();
        }

        if (!cell.listed) {
            used.add(cell);
            cell.listed = true;
        }
        if (cell.nodes.isEmpty()) {
            System.arraycopy(node.box(), 0, cell.box, 0, 6);
        }

        cell.nodes.add(node);
        return cell;
    }

    private int indexOf(Vertex c) {
        int column = Math.min(Math.max((int) ((c.x - originX) / size), 0), columns - 1);
        int row = Math.min(Math.max((int) ((c.z - originZ) / size), 0), rows - 1);
        return row * columns + column;
    }

    public int count() {
        return used.size();
    }

    List<Cell> used() {
        return used;
    }

    public void inFrustum(Frustum frustum, List<Node> out) {
        for (Cell cell : used) {
            int where = frustum.test(cell.box);

            if (where == Frustum.INSIDE) {
                out.addAll(cell.nodes);
            } else if (where == Frustum.PARTLY) {
                for (Node node : cell.nodes) {
                    if (frustum.contains(node.center(), node.boundingRadius())) {
                        out.add(node);
                    }
                }
            }
        }
    }

    public void inSphere(Vertex centre, float radius, List<Node> out) {
        for (Cell cell : used) {
            if (distance(cell.box, centre) > radius) {
                continue;
            }

            for (Node node : cell.nodes) {
                Vertex c = node.center();
                float dx = c.x - centre.x, dy = c.y - centre.y, dz = c.z - centre.z;
                float reach = radius + node.boundingRadius();

                if (dx * dx + dy * dy + dz * dz < reach * reach) {
                    out.add(node);
                }
            }
        }
    }

    private static float distance(float[] box, Vertex p) {
        float dx = Math.max(Math.max(box[0] - p.x, p.x - box[3]), 0.0f);
        float dy = Math.max(Math.max(box[1] - p.y, p.y - box[4]), 0.0f);
        float dz = Math.max(Math.max(box[2] - p.z, p.z - box[5]), 0.0f);
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static void grow(float[] box, float[] other) {
        for (int i = 0; i < 3; i++) {
            box[i] = Math.min(box[i], other[i]);
            box[i + 3] = Math.max(box[i + 3], other[i + 3]);
        }
    }
}
