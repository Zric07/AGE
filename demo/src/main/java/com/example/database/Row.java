package com.example.database;

public class Row {
    private final Table table;
    private final String[] values;

    Row(Table table) {
        this.table = table;
        this.values = new String[table.columns().size()];

        for (int i = 0; i < values.length; i++) {
            values[i] = "";
        }
    }

    public Table table() {
        return table;
    }

    public Row set(String column, Object value) {
        values[index(column)] = clean(value);
        return this;
    }

    public String text(String column) {
        return values[index(column)];
    }

    public float number(String column) {
        try {
            return Float.parseFloat(text(column));
        } catch (NumberFormatException failure) {
            return 0.0f;
        }
    }

    public int whole(String column) {
        return Math.round(number(column));
    }

    public boolean flag(String column) {
        return text(column).equals("ja") || text(column).equals("true");
    }

    public boolean is(String column, Object value) {
        return text(column).equals(clean(value));
    }

    String[] raw() {
        return values;
    }

    void raw(int at, String value) {
        if (at >= 0 && at < values.length) {
            values[at] = value;
        }
    }

    private int index(String column) {
        int at = table.columns().indexOf(column);

        if (at < 0) {
            throw new IllegalArgumentException(
                    "Spalte '" + column + "' gibt es in der Tabelle '" + table.name + "' nicht");
        }
        return at;
    }

    static String clean(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Boolean flag) {
            return flag ? "ja" : "nein";
        }

        return String.valueOf(value)
                .replaceAll("[\\t\\n\\r\\u000B\\u000C\\u0085\\u2028\\u2029]", " ");
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder(table.name);

        for (int i = 0; i < values.length; i++) {
            text.append(' ').append(table.columns().get(i)).append('=').append(values[i]);
        }

        return text.toString();
    }
}
