package com.example.engine.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.Arrays;

import org.lwjgl.BufferUtils;

import static org.lwjgl.opengl.GL33.*;

public final class FontAtlas {
    public static final String CHARS =
            " !\"#$%&'()*+,-./0123456789:;<=>?@"
            + "ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`"
            + "abcdefghijklmnopqrstuvwxyz{|}~"
            + "ÄÖÜäöüß°"
            + "ÀÁÂÃÅÆÇÈÉÊËÌÍÎÏÑÒÓÔÕØÙÚÛÝàáâãåæçèéêëìíîïñòóôõøùúûýÿŒœ"
            + "¡¿«»€£¥©®±×÷–—‘’‚“”„…•·²³▲▼►◄";

    private static final String[] FAMILIES = { "Arial", "Liberation Sans", "Helvetica" };
    private static final int PADDING = 2;
    private static final int ROW = 1024;
    private static final short[] LOOKUP = new short[65536];

    static {
        Arrays.fill(LOOKUP, (short) -1);

        for (int i = 0; i < CHARS.length(); i++) {
            LOOKUP[CHARS.charAt(i)] = (short) i;
        }
    }

    public static final int SMALL = 0;
    public static final int LARGE = 1;
    public static final int TINY = 2;
    private static final int FACES = 3;

    private final float[][] advance = new float[FACES][CHARS.length()];
    private final float[][] left = new float[FACES][CHARS.length()];
    private final float[][] right = new float[FACES][CHARS.length()];
    private final float[][] top = new float[FACES][CHARS.length()];
    private final float[][] bottom = new float[FACES][CHARS.length()];
    private final float[] lineHeight = new float[FACES];
    private final int[] size = new int[FACES];

    private int texture;
    private int atlasWidth;
    private int atlasHeight;
    private float solidLeft;
    private float solidRight;
    private float solidTop;
    private float solidBottom;

    public static boolean known(char character) {
        return LOOKUP[character] >= 0;
    }

    public int size(int face) {
        return size[face];
    }

    public float lineHeight() {
        return lineHeight[SMALL];
    }

    public float lineHeight(int face) {
        return lineHeight[face];
    }

    public float advance(char character) {
        return advance(SMALL, character);
    }

    public float advance(int face, char character) {
        int index = LOOKUP[character];
        return index < 0 ? advance[face][0] : advance[face][index];
    }

    public float left(int face, int index) {
        return left[face][index];
    }

    public float right(int face, int index) {
        return right[face][index];
    }

    public float top(int face, int index) {
        return top[face][index];
    }

    public float bottom(int face, int index) {
        return bottom[face][index];
    }

    public float solidLeft() {
        return solidLeft;
    }

    public float solidRight() {
        return solidRight;
    }

    public float solidTop() {
        return solidTop;
    }

    public float solidBottom() {
        return solidBottom;
    }

    public int texture() {
        return texture;
    }

    public int index(char character) {
        return LOOKUP[character];
    }

    public float width(String text) {
        return width(SMALL, text);
    }

    public float width(int face, String text) {
        float sum = 0.0f;

        for (int i = 0; i < text.length(); i++) {
            sum += advance(face, text.charAt(i));
        }

        return sum;
    }

    public void create(int small, int large, int tiny) {
        upload(paint(small, large, tiny));
    }

    public void measure(int small, int large, int tiny) {
        paint(small, large, tiny);
    }

    private BufferedImage paint(int small, int large, int tiny) {
        size[SMALL] = small;
        size[LARGE] = large;
        size[TINY] = tiny;

        Font[] fonts = { pick(small), pick(large), pick(tiny) };
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D measure = probe.createGraphics();
        FontMetrics[] metrics = new FontMetrics[FACES];
        int[][] x = new int[FACES][CHARS.length()];
        int[][] y = new int[FACES][CHARS.length()];
        int cursorX = 0;
        int cursorY = 0;

        for (int face = 0; face < FACES; face++) {
            metrics[face] = measure.getFontMetrics(fonts[face]);
            lineHeight[face] = metrics[face].getHeight();
            int line = metrics[face].getHeight() + PADDING * 2;

            if (cursorX > 0) {
                cursorX = 0;
                cursorY += metrics[0].getHeight() + PADDING * 2;
            }

            for (int i = 0; i < CHARS.length(); i++) {
                int width = metrics[face].charWidth(CHARS.charAt(i));

                if (cursorX + width + PADDING * 2 > ROW) {
                    cursorX = 0;
                    cursorY += line;
                }

                advance[face][i] = width;
                x[face][i] = cursorX;
                y[face][i] = cursorY;
                cursorX += width + PADDING * 2;
            }
            cursorY += line;
            cursorX = 0;
        }

        measure.dispose();

        int solidY = cursorY;
        atlasWidth = ROW;
        atlasHeight = solidY + 16;

        BufferedImage image = new BufferedImage(atlasWidth, atlasHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D paint = image.createGraphics();

        paint.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        paint.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        paint.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        paint.setColor(Color.WHITE);

        for (int face = 0; face < FACES; face++) {
            paint.setFont(fonts[face]);
            int baseline = metrics[face].getAscent();

            for (int i = 0; i < CHARS.length(); i++) {
                paint.drawString(String.valueOf(CHARS.charAt(i)), x[face][i] + PADDING, y[face][i] + PADDING + baseline);

                left[face][i] = (x[face][i] + PADDING) / (float) atlasWidth;
                right[face][i] = (x[face][i] + PADDING + advance[face][i]) / (float) atlasWidth;
                top[face][i] = (y[face][i] + PADDING) / (float) atlasHeight;
                bottom[face][i] = (y[face][i] + PADDING + lineHeight[face]) / (float) atlasHeight;
            }
        }

        paint.fillRect(0, solidY, 16, 16);

        solidLeft = 4.0f / atlasWidth;
        solidRight = 12.0f / atlasWidth;
        solidTop = (solidY + 4.0f) / atlasHeight;
        solidBottom = (solidY + 12.0f) / atlasHeight;

        paint.dispose();
        return image;
    }

    public void destroy() {
        glDeleteTextures(texture);
    }

    private Font pick(int size) {
        for (String wanted : FAMILIES) {
            Font font = new Font(wanted, Font.PLAIN, size);

            if (font.getFamily().equalsIgnoreCase(wanted)) {
                return font;
            }
        }

        return new Font(Font.SANS_SERIF, Font.PLAIN, size);
    }

    private void upload(BufferedImage image) {
        ByteBuffer pixels = BufferUtils.createByteBuffer(atlasWidth * atlasHeight);

        for (int y = 0; y < atlasHeight; y++) {
            for (int x = 0; x < atlasWidth; x++) {
                pixels.put((byte) ((image.getRGB(x, y) >>> 24) & 0xFF));
            }
        }

        pixels.flip();

        texture = glGenTextures();

        glBindTexture(GL_TEXTURE_2D, texture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, atlasWidth, atlasHeight, 0, GL_RED, GL_UNSIGNED_BYTE, pixels);

        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

        glBindTexture(GL_TEXTURE_2D, 0);
    }
}
