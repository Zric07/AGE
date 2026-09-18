package com.example.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;

import org.lwjgl.BufferUtils;

import static org.lwjgl.opengl.GL33.*;

public final class FontAtlas {
    public static final String CHARS =
            " !\"#$%&'()*+,-./0123456789:;<=>?@"
            + "ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`"
            + "abcdefghijklmnopqrstuvwxyz{|}~"
            + "ÄÖÜäöüß°";

    private static final String[] FAMILIES = { "Arial", "Liberation Sans", "Helvetica", Font.SANS_SERIF };
    private static final int PADDING = 2;

    private final float[] advance = new float[CHARS.length()];
    private final float[] left = new float[CHARS.length()];
    private final float[] right = new float[CHARS.length()];

    private int texture;
    private int atlasWidth;
    private int atlasHeight;
    private float lineHeight;
    private float baseline;
    private float solidLeft;
    private float solidRight;
    private String family = FAMILIES[0];

    public String family() {
        return family;
    }

    public float lineHeight() {
        return lineHeight;
    }

    public float advance(char character) {
        int index = CHARS.indexOf(character);
        return index < 0 ? advance[0] : advance[index];
    }

    public float left(int index) {
        return left[index];
    }

    public float right(int index) {
        return right[index];
    }

    public float solidLeft() {
        return solidLeft;
    }

    public float solidRight() {
        return solidRight;
    }

    public int texture() {
        return texture;
    }

    public int index(char character) {
        return CHARS.indexOf(character);
    }

    public float width(String text) {
        float sum = 0.0f;

        for (int i = 0; i < text.length(); i++) {
            sum += advance(text.charAt(i));
        }

        return sum;
    }

    public void create(int size) {
        Font font = pick(size);
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D measure = probe.createGraphics();

        measure.setFont(font);

        FontMetrics metrics = measure.getFontMetrics();
        int[] offset = new int[CHARS.length() + 1];
        int cursor = 0;

        for (int i = 0; i < CHARS.length(); i++) {
            int width = metrics.charWidth(CHARS.charAt(i));

            advance[i] = width;
            offset[i] = cursor;
            cursor += width + PADDING * 2;
        }

        offset[CHARS.length()] = cursor;

        measure.dispose();

        lineHeight = metrics.getHeight();
        baseline = metrics.getAscent();
        atlasWidth = cursor + (int) lineHeight;
        atlasHeight = (int) lineHeight;

        BufferedImage image = new BufferedImage(atlasWidth, atlasHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D paint = image.createGraphics();

        paint.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        paint.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        paint.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,
                RenderingHints.VALUE_FRACTIONALMETRICS_ON);

        paint.setFont(font);
        paint.setColor(Color.WHITE);

        for (int i = 0; i < CHARS.length(); i++) {
            paint.drawString(String.valueOf(CHARS.charAt(i)), offset[i] + PADDING, baseline);

            left[i] = (offset[i] + PADDING) / (float) atlasWidth;
            right[i] = (offset[i] + PADDING + advance[i]) / (float) atlasWidth;
        }

        paint.fillRect(cursor, 0, atlasWidth - cursor, atlasHeight);

        solidLeft = (cursor + 2.0f) / atlasWidth;
        solidRight = (atlasWidth - 2.0f) / atlasWidth;

        paint.dispose();
        upload(image);
    }

    public void destroy() {
        glDeleteTextures(texture);
    }

    private Font pick(int size) {
        for (String wanted : FAMILIES) {
            Font font = new Font(wanted, Font.PLAIN, size);

            if (font.getFamily().equalsIgnoreCase(wanted)) {
                family = wanted;
                return font;
            }
        }

        family = Font.SANS_SERIF;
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
        glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, atlasWidth, atlasHeight, 0,
                GL_RED, GL_UNSIGNED_BYTE, pixels);

        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

        glBindTexture(GL_TEXTURE_2D, 0);
    }
}
