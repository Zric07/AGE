package com.example.engine.netcode;

public final class Protocol {
    public static final int MAGIC = 0xA6E9;
    public static final int VERSION = 1;
    public static final int MTU = 1200;
    public static final int TICK_RATE = 60;

    static final int CONNECT = 0;
    static final int CHALLENGE = 1;
    static final int RESPONSE = 2;
    static final int ACCEPT = 3;
    static final int DENY = 4;
    static final int DATA = 5;
    static final int BYE = 6;
    static final int PIECE = 7;

    private Protocol() {
    }

    static boolean newer(int a, int b) {
        int diff = (a - b) & 0xFFFF;
        return diff != 0 && diff < 32768;
    }

    static void header(BitWriter out, int type) {
        out.bits(MAGIC, 16).bits(type, 3);
    }
}
