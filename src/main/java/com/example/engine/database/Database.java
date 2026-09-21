package com.example.engine.database;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Database {
    private final Map<String, Table> tables = new LinkedHashMap<>();

    public Table table(String name, String... columns) {
        String clean = Row.clean(name);
        Table table = tables.get(clean);

        if (table == null) {
            List<String> names = new ArrayList<>();

            for (String column : columns) {
                names.add(Row.clean(column));
            }

            table = new Table(clean, names);
            tables.put(clean, table);
        }

        return table;
    }

    public Table get(String name) {
        return tables.get(name);
    }

    public boolean has(String name) {
        return tables.containsKey(name);
    }

    public boolean drop(String name) {
        return tables.remove(name) != null;
    }

    public String write() {
        StringBuilder text = new StringBuilder();

        for (Table table : tables.values()) {
            text.append("tabelle\t").append(table.name);

            for (String column : table.columns()) {
                text.append('\t').append(column);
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
        tables.clear();

        Table current = null;

        for (String line : text.split("\\R")) {
            String[] part = line.split("\t", -1);

            if (part[0].equals("tabelle")) {
                current = part.length < 2 ? null : table(part[1], Arrays.copyOfRange(part, 2, part.length));
            } else if (part[0].equals("zeile") && current != null) {
                Row row = current.add();

                for (int i = 1; i < part.length; i++) {
                    row.raw(i - 1, part[i]);
                }
            }
        }
    }

    public boolean save(Path file) {
        Path temporary = file.resolveSibling(file.getFileName() + ".neu");

        try {
            Files.writeString(temporary, write(), StandardCharsets.UTF_8);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException failure) {
            System.err.println("Datenbank nicht gespeichert: " + failure.getMessage());
            return false;
        }
    }

    public boolean load(Path file) {
        if (!Files.isRegularFile(file)) {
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
