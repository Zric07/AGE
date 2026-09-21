package com.example.engine.database;

import java.util.ArrayList;
import java.util.List;

public class Table {
    public final String name;

    private final List<String> columns;
    private final List<Row> rows = new ArrayList<>();

    Table(String name, List<String> columns) {
        this.name = name;
        this.columns = List.copyOf(columns);
    }

    public List<String> columns() {
        return columns;
    }

    public List<Row> rows() {
        return rows;
    }

    public int size() {
        return rows.size();
    }

    public Row add() {
        Row row = new Row(this);
        rows.add(row);
        return row;
    }

    public Row insert(Object... values) {
        Row row = add();

        for (int i = 0; i < values.length && i < columns.size(); i++) {
            row.set(columns.get(i), values[i]);
        }

        return row;
    }

    public Row find(String column, Object value) {
        for (Row row : rows) {
            if (row.is(column, value)) {
                return row;
            }
        }
        return null;
    }

    public Row top(String column) {
        Row best = null;

        for (Row row : rows) {
            if (best == null || row.number(column) > best.number(column)) {
                best = row;
            }
        }

        return best;
    }

    public void sort(String column) {
        rows.sort((a, b) -> Float.compare(b.number(column), a.number(column)));
    }

    public int removeAll(String column, Object value) {
        int before = rows.size();

        rows.removeIf(row -> row.is(column, value));
        return before - rows.size();
    }
}
