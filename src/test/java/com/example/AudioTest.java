package com.example;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import com.example.engine.audio.Audio;
import com.example.engine.audio.Sound;
import com.example.engine.audio.Wav;
import com.example.engine.math.Vertex;

import static com.example.Check.*;

public class AudioTest {
    public static void run() {
        audio();
    }

    static void audio() {
        Sound tone = Sound.tone(Audio.RATE, 0.25f, 440.0f, 4.0f);
        check("Ton: Laenge stimmt", near(tone.duration(Audio.RATE), 0.25f), tone.duration(Audio.RATE) + "");

        float peak = 0, last = 0;
        for (float s : tone.samples) peak = Math.max(peak, Math.abs(s));
        for (int i = tone.samples.length - 100; i < tone.samples.length; i++)
            last = Math.max(last, Math.abs(tone.samples[i]));
        check("Ton: klingt aus", peak > 0.8f && last < peak * 0.1f,
              String.format("Spitze %.2f, Ende %.3f", peak, last));

        Sound wav = Wav.decode(makeWav(22050, 2, 1000), Audio.RATE);
        check("WAV: Stereo zu Mono, neu abgetastet", Math.abs(wav.samples.length - 2000) <= 2,
              wav.samples.length + " Werte (erwartet ~2000)");

        try {
            Wav.decode(new byte[]{1,2,3,4}, Audio.RATE);
            check("WAV: Muell meldet sich", false, "keine Ausnahme");
        } catch (RuntimeException e) {
            check("WAV: Muell meldet sich", true, e.getMessage());
        }

        Audio audio = new Audio();
        audio.play(tone, 1.0f);
        audio.playAt(tone, new Vertex(0, 0, -5), 1.0f);
        check("Mischer: 2 Stimmen", audio.playing() == 2, audio.playing() + "");

        float[] block = new float[2048];
        audio.fill(block);
        float loud = 0;
        for (float s : block) loud = Math.max(loud, Math.abs(s));
        check("Mischer: erzeugt Pegel", loud > 0.1f, String.format("%.3f", loud));

        for (int i = 0; i < 20; i++) audio.fill(block);
        check("Mischer: fertige Stimmen verschwinden", audio.playing() == 0, audio.playing() + "");

        audio.loop(tone, 1.0f);
        for (int i = 0; i < 40; i++) audio.fill(block);
        check("Mischer: Schleife laeuft weiter", audio.playing() == 1, audio.playing() + "");
        audio.stopAll();
        check("Mischer: stopAll leert", audio.playing() == 0, audio.playing() + "");
    }

    static byte[] makeWav(int rate, int channels, int frames) {
        int dataSize = frames * channels * 2;
        ByteBuffer b = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x46464952).putInt(36 + dataSize).putInt(0x45564157);
        b.putInt(0x20746D66).putInt(16).putShort((short)1).putShort((short)channels);
        b.putInt(rate).putInt(rate*channels*2).putShort((short)(channels*2)).putShort((short)16);
        b.putInt(0x61746164).putInt(dataSize);
        for (int i = 0; i < frames; i++)
            for (int c = 0; c < channels; c++)
                b.putShort((short)(Math.sin(i * 0.05) * 20000));
        return b.array();
    }
}
