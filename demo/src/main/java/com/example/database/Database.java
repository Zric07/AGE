package com.example.database;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Database {
    private final Map<String, Table> tables = new LinkedHashMap<>();

    public Table table(String name, String... columns) {
        Table table = tables.get(name);

        if (table == null) {
            table = new Table(name, columns);
            tables.put(name, table);
        }

        return table;
    }

    public Table get(String name) {
        return tables.get(name);
    }

    public boolean has(String name) {
        return tables.containsKey(name);
    }

    public List<Table> tables() {
        return new ArrayList<>(tables.values());
    }

    public boolean drop(String name) {
        return tables.remove(name) != null;
    }

    public void clear() {
        tables.clear();
    }

    public String write() {
        StringBuilder text = new StringBuilder();

        for (Table table : tables.values()) {
            text.append("tabelle\t").append(Row.clean(table.name));

            for (String column : table.columns()) {
                text.append('\t').append(Row.clean(column));
            }
            text.append('\n');

            for (Row row : table.rows()) {
                text.append("zeile");

                for (String value : row.raw()) {
                    text.append('\t').append(value);
                }
                text.append('\n');
            }
        }

        return text.toString();
    }

    public void read(String text) {
        clear();

        Table current = null;

        for (String line : text.split("\\R")) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }

            String[] part = line.split("\t", -1);

            if (part[0].equals("tabelle") && part.length >= 2) {
                String[] columns = new String[part.length - 2];
                System.arraycopy(part, 2, columns, 0, columns.length);

                current = table(part[1], columns);
            } else if (part[0].equals("tabelle")) {
                current = null;
            } else if (part[0].equals("zeile") && current != null) {
                Row row = current.add();

                for (int i = 1; i < part.length; i++) {
                    row.raw(i - 1, part[i]);
                }
            }
        }
    }

    public boolean save(Path file) {
        try {
            Files.writeString(file, write(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException failure) {
            System.err.println("Datenbank nicht gespeichert: " + failure.getMessage());
            return false;
        }
    }

    public boolean load(Path file) {
        if (!Files.exists(file)) {
            return false;
        }

        try {
            read(Files.readString(file, StandardCharsets.UTF_8));
            return true;
        } catch (IOException failure) {
            System.err.println("Datenbank nicht gelesen: " + failure.getMessage());
            return false;
        }
    }
}
