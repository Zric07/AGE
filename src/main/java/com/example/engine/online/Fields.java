package com.example.engine.online;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;

public final class Fields {
    private Fields() {
    }

    public static String join(Object... parts) {
        StringBuilder out = new StringBuilder();

        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                out.append('|');
            }
            out.append(clean(String.valueOf(parts[i])));
        }
        return out.toString();
    }

    public static String[] split(String text, int count) {
        String[] raw = text.split("\\|", -1);
        String[] out = new String[Math.max(count, raw.length)];

        for (int i = 0; i < out.length; i++) {
            out[i] = i < raw.length ? raw[i] : "";
        }
        return out;
    }

    public static String clean(String text) {
        if (text == null) {
            return "";
        }

        StringBuilder out = new StringBuilder(text.length());

        for (int i = 0; i < text.length() && out.length() < 1000; i++) {
            char c = text.charAt(i);
            out.append(c == '|' || c < 32 ? ' ' : c);
        }
        return out.toString();
    }

    public static String name(String text, String fallback, int max) {
        String cleaned = clean(text).strip().replace(',', ' ').replace(':', ' ');

        if (cleaned.isEmpty()) {
            return fallback;
        }
        return cleaned.length() > max ? cleaned.substring(0, max) : cleaned;
    }

    public static int whole(String text, int fallback) {
        try {
            return Integer.parseInt(text.trim());
        } catch (RuntimeException failure) {
            return fallback;
        }
    }

    public static long wholeLong(String text, long fallback) {
        try {
            return Long.parseLong(text.trim());
        } catch (RuntimeException failure) {
            return fallback;
        }
    }

    public static String address(SocketAddress address) {
        if (address instanceof InetSocketAddress inet) {
            String host = inet.getAddress() != null ? inet.getAddress().getHostAddress() : inet.getHostString();
            return (host.contains(":") ? "[" + host + "]" : host) + ":" + inet.getPort();
        }
        return String.valueOf(address);
    }

    public static InetSocketAddress address(String text) {
        if (text == null || text.isBlank() || text.equals("-")) {
            return null;
        }

        String trimmed = text.trim();
        int colon = trimmed.lastIndexOf(':');

        if (colon <= 0) {
            return null;
        }

        String host = trimmed.substring(0, colon);

        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }

        int port = whole(trimmed.substring(colon + 1), -1);

        if (port < 0 || port > 65535) {
            return null;
        }
        return host.matches("[0-9.]+|[0-9a-fA-F]*:[0-9a-fA-F:.]*") ? new InetSocketAddress(host, port)
                : InetSocketAddress.createUnresolved(host, port);
    }

    public static String addresses(List<SocketAddress> list) {
        StringBuilder out = new StringBuilder();

        for (SocketAddress address : list) {
            if (out.length() > 0) {
                out.append(',');
            }
            out.append(address(address));
        }
        return out.length() == 0 ? "-" : out.toString();
    }

    public static List<SocketAddress> addresses(String text) {
        List<SocketAddress> list = new ArrayList<>();

        for (String part : text.split(",")) {
            InetSocketAddress address = address(part);

            if (address != null && list.size() < 8) {
                list.add(address);
            }
        }
        return list;
    }
}
