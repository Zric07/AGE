package com.example.engine.tools;

import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.Charset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public final class Log {
    private static final int KEEP = 400;
    private static final ArrayDeque<String> LINES = new ArrayDeque<>();
    private static boolean installed;

    private Log() {
    }

    public static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        System.setOut(tee(System.out, ""));
        System.setErr(tee(System.err, "! "));
    }

    public static synchronized void add(String line) {
        LINES.addLast(line);

        while (LINES.size() > KEEP) {
            LINES.removeFirst();
        }
    }

    public static synchronized List<String> lines() {
        return new ArrayList<>(LINES);
    }

    private static PrintStream tee(PrintStream target, String mark) {
        Charset charset = charset();
        OutputStream collect = new OutputStream() {
            private final StringBuilder line = new StringBuilder();
            private final byte[] one = new byte[1];

            @Override
            public synchronized void write(int b) {
                one[0] = (byte) b;
                write(one, 0, 1);
            }

            @Override
            public synchronized void write(byte[] bytes, int offset, int length) {
                target.write(bytes, offset, length);
                String text = new String(bytes, offset, length, charset);

                for (int i = 0; i < text.length(); i++) {
                    char c = text.charAt(i);

                    if (c == '\n') {
                        add(mark + line);
                        line.setLength(0);
                    } else if (c != '\r') {
                        line.append(c);
                    }
                }
            }

            @Override
            public void flush() {
                target.flush();
            }
        };
        return new PrintStream(collect, true, charset);
    }

    private static Charset charset() {
        for (String name : new String[] { "stdout.encoding", "sun.stdout.encoding" }) {
            String wanted = System.getProperty(name);

            if (wanted != null && Charset.isSupported(wanted)) {
                return Charset.forName(wanted);
            }
        }
        return Charset.defaultCharset();
    }
}
