package com.example.engine.platform;

import java.util.List;

public interface Cloud {
    boolean enabled();

    boolean write(String name, byte[] data);

    byte[] read(String name);

    boolean exists(String name);

    boolean delete(String name);

    long modified(String name);

    List<String> files();
}
