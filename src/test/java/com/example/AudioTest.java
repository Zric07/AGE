package com.example;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import com.example.engine.audio.Audio;
import com.example.engine.audio.Bus;
import com.example.engine.audio.Music;
import com.example.engine.audio.ReverbZone;
import com.example.engine.audio.Sound;
import com.example.engine.audio.SoundEvent;
import com.example.engine.audio.Voice;
import com.example.engine.audio.Wav;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Scene;
import com.example.engine.world.Collider;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

import static com.example.Check.*;

public class AudioTest {
    private static final Vertex HERE = new Vertex(0, 0, 0);
    private static final Vertex AHEAD = new Vertex(0, 0, -1);

    public static void run() {
        grundlagen();
        formate();
        raum();
        doppler();
        verdeckung();
        hall();
        busse();
        musik();
        stimmen();
        ereignisse();
        weltdatei();
        leistung();
    }

    static void grundlagen() {
        Sound tone = Sound.tone(Audio.RATE, 0.25f, 440.0f, 4.0f);
        check("Ton: Laenge stimmt", near(tone.duration(Audio.RATE), 0.25f), tone.duration(Audio.RATE) + "");

        float peak = 0, last = 0;
        for (float s : tone.samples) peak = Math.max(peak, Math.abs(s));
        for (int i = tone.samples.length - 100; i < tone.samples.length; i++)
            last = Math.max(last, Math.abs(tone.samples[i]));
        check("Ton: klingt aus", peak > 0.8f && last < peak * 0.1f,
              String.format("Spitze %.2f, Ende %.3f", peak, last));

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
        audio.fill(block);
        check("Mischer: stopAll leert", audio.playing() == 0, audio.playing() + "");

        Sound flat = constant(0.5f, 2.0f);
        Audio quiet = new Audio();
        Voice voice = quiet.play(flat, Bus.INTERFACE, 1.0f);
        float[] before = render(quiet, 4096);
        voice.stop(0.1f);
        float[] after = render(quiet, 8192);
        float jump = 0.0f;
        for (int i = 2; i < after.length; i += 2) jump = Math.max(jump, Math.abs(after[i] - after[i - 2]));
        check("Mischer: Ausblenden ohne Knacken", jump < 0.01f && Math.abs(after[after.length - 2]) < 1e-4f
              && before[before.length - 2] > 0.4f, String.format("groesster Sprung %.4f", jump));
    }

    static void formate() {
        Sound wav = Wav.decode(makeWav(22050, 2, 1000, 16, false), Audio.RATE);
        check("WAV: Stereo zu Mono, neu abgetastet", Math.abs(wav.samples.length - 2000) <= 2,
              wav.samples.length + " Werte (erwartet ~2000)");

        try {
            Wav.decode(new byte[]{1, 2, 3, 4}, Audio.RATE);
            check("WAV: Muell meldet sich", false, "keine Ausnahme");
        } catch (RuntimeException e) {
            check("WAV: Muell meldet sich", true, e.getMessage());
        }

        float expected = (float) Math.sin(10 * 0.05);
        boolean all = true;
        StringBuilder detail = new StringBuilder();

        for (int bits : new int[] { 8, 16, 24, 32 }) {
            for (boolean floating : bits == 32 ? new boolean[] { false, true } : new boolean[] { false }) {
                Sound s = Wav.decode(makeWav(Audio.RATE, 1, 100, bits, floating), Audio.RATE);
                float got = s.samples[10] / 0.6f;
                boolean ok = near(got, expected, bits == 8 ? 0.02f : 0.001f);
                all &= ok;
                detail.append(bits).append(floating ? "f " : " ");
            }
        }
        check("WAV: 8, 16, 24, 32 bit und Gleitkomma", all, detail.toString().trim());

        byte[] odd = makeWav(Audio.RATE, 1, 50, 16, false);
        ByteBuffer extra = ByteBuffer.allocate(odd.length + 10).order(ByteOrder.LITTLE_ENDIAN);
        extra.put(odd, 0, 36).putInt(0x5453494C).putInt(1).put((byte) 7).put((byte) 0).put(odd, 36, odd.length - 36);
        check("WAV: fremde Bloecke werden uebersprungen", Wav.decode(extra.array(), Audio.RATE).samples.length == 50, "");
    }

    static void raum() {
        Sound tone = Sound.tone(Audio.RATE, 3.0f, 440.0f, 0.0f);

        Audio audio = listening();
        audio.playAt(tone, new Vertex(5, 0, 0), 1.0f);
        float[] right = levels(render(audio, 8192), 4096);
        check("Raum: Quelle rechts klingt rechts", right[1] > right[0] * 2.0f,
              String.format("links %.3f rechts %.3f", right[0], right[1]));

        float nearLevel = level(tone, new Vertex(0, 0, -2));
        float farLevel = level(tone, new Vertex(0, 0, -20));
        check("Raum: leiser mit der Entfernung", nearLevel > farLevel * 5.0f,
              String.format("2 m %.3f, 20 m %.3f", nearLevel, farLevel));

        Audio away = listening();
        Voice distant = away.playAt(tone, new Vertex(0, 0, -200), 1.0f).range(1, 60);
        render(away, 2048);
        check("Raum: jenseits der Reichweite stumm, laeuft aber weiter", away.audible() == 0 && away.virtual() == 1
              && distant.playing() && distant.time() > 0.04f, distant.time() + " s");

        Sound noise = noise(2.0f);
        float front = brightness(noise, new Vertex(0, 0, -4));
        float back = brightness(noise, new Vertex(0, 0, 4));
        check("Raum: von hinten dumpfer", back < front * 0.85f, String.format("vorn %.3f hinten %.3f", front, back));

        Sound click = click();
        Audio ears = listening();
        ears.playAt(click, new Vertex(3, 0, 0), 1.0f);
        float[] out = render(ears, 512);
        int leftPeak = peakIndex(out, 0);
        int rightPeak = peakIndex(out, 1);
        check("Raum: das fernere Ohr hoert spaeter", leftPeak - rightPeak >= 20 && leftPeak - rightPeak <= 32,
              (leftPeak - rightPeak) + " Abtastwerte (" + (leftPeak - rightPeak) * 1000.0f / Audio.RATE + " ms)");
    }

    static void doppler() {
        Sound tone = Sound.tone(Audio.RATE, 3.0f, 440.0f, 0.0f);

        Audio still = listening();
        still.playAt(tone, new Vertex(0, 0, -50), 1.0f).range(5, 400);
        float resting = frequency(render(still, 16384), 8192);

        Audio coming = listening();
        coming.playAt(tone, new Vertex(0, 0, -50), 1.0f).range(5, 400).velocity(0, 0, 100);
        float approaching = frequency(render(coming, 16384), 8192);

        Audio going = listening();
        going.playAt(tone, new Vertex(0, 0, -50), 1.0f).range(5, 400).velocity(0, 0, -100);
        float leaving = frequency(render(going, 16384), 8192);

        float expected = 440.0f * Audio.SPEED_OF_SOUND / (Audio.SPEED_OF_SOUND - 100.0f);
        check("Doppler: ruhend unveraendert", near(resting, 440.0f, 6.0f), String.format("%.0f Hz", resting));
        check("Doppler: naeher kommend hoeher", near(approaching, expected, 12.0f), String.format("%.0f Hz (erwartet %.0f)",
              approaching, expected));
        check("Doppler: sich entfernend tiefer", leaving < 360.0f, String.format("%.0f Hz", leaving));
    }

    static void verdeckung() {
        Sound tone = Sound.tone(Audio.RATE, 3.0f, 2000.0f, 0.0f);
        float open = occluded(tone, false);
        float blocked = occluded(tone, true);
        check("Verdeckung: Wand dazwischen macht leiser und dumpfer", blocked < open * 0.4f,
              String.format("frei %.4f, hinter Wand %.4f", open, blocked));

        World world = new World(new Scene());
        world.scene.addWater(5.0f, -50, -50, 50, 50);
        Sound noise = noise(3.0f);

        Audio dry = listening();
        dry.playAt(noise, new Vertex(0, 0, -3), 1.0f);
        render(dry, 4096);
        float air = highs(render(dry, 8192));

        Audio wet = listening();
        wet.update(world, 0.016f);
        wet.playAt(noise, new Vertex(0, 0, -3), 1.0f);
        render(wet, 16384);
        float water = highs(render(wet, 8192));
        check("Unter Wasser: alles dumpf", water < air * 0.3f, String.format("Luft %.4f, Wasser %.4f", air, water));
    }

    static void hall() {
        Sound click = click();
        float dry = tail(click, null);
        float cave = tail(click, new ReverbZone(new Vertex(0, 0, 0), new Vertex(10, 10, 10), 0.9f, 0.2f, 0.8f));
        check("Hall: Nachhall in der Hoehle", cave > dry * 5.0f && cave > 1e-4f,
              String.format("draussen %.5f, Hoehle %.5f", dry, cave));
    }

    static void busse() {
        Sound tone = Sound.tone(Audio.RATE, 3.0f, 440.0f, 0.0f);
        Audio audio = new Audio();
        audio.play(tone, Bus.EFFECTS, 0.5f);
        audio.play(tone, Bus.INTERFACE, 0.5f);
        render(audio, 2048);
        float both = rms(render(audio, 4096));

        audio.volume(Bus.EFFECTS, 0.0f);
        render(audio, 8192);
        float one = rms(render(audio, 4096));
        check("Busse: Effekte leise, Oberflaeche bleibt", near(one, both * 0.5f, both * 0.05f),
              String.format("%.3f -> %.3f", both, one));

        audio.volume(Bus.EFFECTS, 1.0f);
        audio.mute(Bus.INTERFACE, true);
        render(audio, 8192);
        check("Busse: stumm schalten", near(rms(render(audio, 4096)), both * 0.5f, both * 0.05f), "");
        audio.mute(Bus.INTERFACE, false);

        Audio pausing = new Audio();
        Voice game = pausing.play(tone, Bus.EFFECTS, 0.5f);
        pausing.play(tone, Bus.INTERFACE, 0.5f);
        render(pausing, 2048);
        pausing.pause(true);
        render(pausing, 2048);
        float stopped = game.time();
        float menu = rms(render(pausing, 4096));
        check("Pause: Spielgeraeusche halten an, Menue klingt weiter", near(game.time(), stopped, 0.0001f)
              && near(menu, both * 0.5f, both * 0.08f), String.format("%.3f", menu));
        pausing.pause(false);
        render(pausing, 2048);
        check("Pause: danach geht es an derselben Stelle weiter", game.time() > stopped, "");
    }

    static void musik() {
        Audio audio = new Audio();
        Music music = audio.music("/music/probe.wav").volume(1.0f).loop(true);
        check("Musik: startet", music.start(0.0f) && music.playing(), "");

        float[] out = render(audio, 8192);
        float[] lr = levels(out, 0);
        check("Musik: Stereo bleibt erhalten", lr[0] > 0.2f && lr[1] < 0.001f,
              String.format("links %.3f rechts %.4f", lr[0], lr[1]));
        check("Musik: Abtastrate angepasst", near(frequency(out, 0), 330.0f, 5.0f), String.format("%.0f Hz", frequency(out, 0)));

        for (int i = 0; i < 30; i++) {
            audio.refill();
            render(audio, 4096);
        }
        check("Musik: laeuft in Schleife weiter", music.playing() && music.position() > 2.5f, music.position() + " s");

        Music other = audio.music("/music/probe.wav").volume(0.5f);
        audio.playMusic(other, 0.2f);

        for (int i = 0; i < 6; i++) {
            audio.refill();
            render(audio, 4096);
        }
        check("Musik: Ueberblenden beendet die alte", !music.playing() && other.playing(), "");

        Sound speech = Sound.tone(Audio.RATE, 2.0f, 900.0f, 0.0f);
        audio.refill();
        float alone = levels(render(audio, 4096), 0)[0];
        audio.play(speech, Bus.SPEECH, 0.001f);
        audio.refill();
        render(audio, 8192);
        audio.refill();
        float ducked = levels(render(audio, 4096), 0)[0];
        check("Musik: wird leiser, wenn gesprochen wird", ducked < alone * 0.5f && ducked > alone * 0.2f,
              String.format("%.3f -> %.3f", alone, ducked));

        check("Musik: fehlende Datei meldet sich", !audio.music("/music/fehlt.wav").start(), "");
        other.stop(0.05f);
        render(audio, 8192);
        check("Musik: stop blendet aus und endet", !other.playing(), "");
    }

    static void stimmen() {
        Sound tone = Sound.tone(Audio.RATE, 3.0f, 440.0f, 0.0f);
        Audio audio = listening();

        for (int i = 0; i < 100; i++) {
            audio.playAt(tone, new Vertex(i % 10 - 5, 0, -2 - i / 10), 1.0f);
        }
        float[] out = render(audio, 4096);
        float peak = 0.0f;
        boolean finite = true;
        for (float s : out) {
            peak = Math.max(peak, Math.abs(s));
            finite &= Float.isFinite(s);
        }
        check("Stimmen: hoechstens 48 hoerbar, der Rest leise weiter", audio.audible() == Audio.MAX_AUDIBLE
              && audio.virtual() == 100 - Audio.MAX_AUDIBLE, audio.audible() + " + " + audio.virtual());
        check("Stimmen: Begrenzer verhindert Uebersteuern", peak <= 0.951f && finite, String.format("Spitze %.3f", peak));

        Audio full = new Audio();

        for (int i = 0; i < Audio.MAX_VOICES + 40; i++) {
            full.play(tone, 0.01f);
        }
        Voice important = full.play(tone, 0.01f).priority(5);
        render(full, 512);
        check("Stimmen: bei Ueberlauf werden die schwaechsten verdraengt", full.playing() == Audio.MAX_VOICES
              && important.playing(), full.playing() + "");
    }

    static void ereignisse() {
        Sound a = Sound.tone(Audio.RATE, 0.5f, 300.0f, 2.0f);
        Sound b = Sound.tone(Audio.RATE, 0.5f, 500.0f, 2.0f);
        Audio audio = new Audio();
        SoundEvent event = new SoundEvent(a, b, null).pitch(0.8f, 1.2f).volume(0.5f, 1.0f).limit(3).seed(4);

        check("Ereignis: leere Varianten werden ignoriert", event.variants() == 2, "");

        Voice first = event.play(audio);
        Voice second = event.play(audio);
        check("Ereignis: nie zweimal dieselbe Variante hintereinander", first.sound != second.sound, "");

        float lowest = 9, highest = 0;
        for (int i = 0; i < 40; i++) {
            Voice v = event.play(audio);
            lowest = Math.min(lowest, v.volume());
            highest = Math.max(highest, v.volume());
        }
        render(audio, 8192);
        check("Ereignis: Lautstaerke streut im Bereich", lowest >= 0.5f && highest <= 1.0f && highest - lowest > 0.2f,
              String.format("%.2f..%.2f", lowest, highest));
        check("Ereignis: hoechstens 3 gleichzeitig", audio.playing() == 3, audio.playing() + "");

        SoundEvent rare = new SoundEvent(a).cooldown(10.0f);
        check("Ereignis: Wartezeit verhindert Wiederholung", rare.play(audio) != null && rare.play(audio) == null, "");
    }

    static void weltdatei() {
        World world = new World(new Scene());
        new WorldFile().load(world, "klang");

        check("Weltdatei: sound, ambience, reverb, acoustics", world.sounds().size() == 3 && world.reverbs().size() == 1
              && world.acoustics != null && near(world.acoustics.wet, 0.05f)
              && world.sounds().get(0).everywhere() && near(world.sounds().get(1).range, 20), "");

        Audio audio = listening();
        audio.update(world, 0.016f);
        check("Geraeuschquellen: nur die nahen laufen", audio.playing() == 2, audio.playing() + "");

        world.sounds().remove(1);
        audio.update(world, 0.016f);
        render(audio, 32768);
        check("Geraeuschquellen: entfernte Quelle verstummt", audio.playing() == 1, audio.playing() + "");
    }

    static void leistung() {
        Sound tone = Sound.tone(Audio.RATE, 2.0f, 440.0f, 0.0f);
        Audio audio = listening();

        for (int i = 0; i < 64; i++) {
            audio.loopAt(tone, new Vertex((i % 8) * 3 - 12, 0, -3 - i / 8 * 3), 0.3f);
        }
        audio.music("/music/probe.wav").start(0.0f);
        render(audio, 44100);

        long start = System.nanoTime();
        for (int i = 0; i < 5; i++) {
            audio.refill();
            render(audio, 44100);
        }
        float seconds = (System.nanoTime() - start) / 1e9f;
        check("Leistung: 64 Stimmen mit Raum, Hall und Musik", seconds < 1.5f,
              String.format("5 s Ton in %.0f ms (%.1f %% der Echtzeit)", seconds * 1000, seconds / 5 * 100));
    }

    private static Audio listening() {
        Audio audio = new Audio();
        audio.listener(HERE, AHEAD);
        return audio;
    }

    private static float level(Sound sound, Vertex where) {
        Audio audio = listening();
        audio.playAt(sound, where, 1.0f).range(1, 60);
        render(audio, 4096);
        return rms(render(audio, 4096));
    }

    private static float brightness(Sound sound, Vertex where) {
        Audio audio = listening();
        audio.playAt(sound, where, 1.0f);
        render(audio, 4096);
        float[] out = render(audio, 8192);
        return highs(out) / Math.max(rms(out), 1e-9f);
    }

    private static float occluded(Sound tone, boolean wall) {
        World world = new World(new Scene());

        if (wall) {
            world.add(Collider.box(new Vertex(0, 0, -5), new Vertex(5, 5, 0.2f)));
        }

        Audio audio = listening();
        audio.playAt(tone, new Vertex(0, 0, -10), 1.0f);

        for (int i = 0; i < 20; i++) {
            audio.update(world, 0.016f);
            render(audio, 2048);
        }
        return rms(render(audio, 4096));
    }

    private static float tail(Sound click, ReverbZone zone) {
        World world = new World(new Scene());

        if (zone != null) {
            world.add(zone);
        }

        Audio audio = listening();
        audio.update(world, 0.016f);
        render(audio, 44100);
        audio.playAt(click, new Vertex(0, 0, -3), 1.0f);
        render(audio, 4096);
        return rms(render(audio, 8192));
    }

    private static float[] render(Audio audio, int frames) {
        float[] out = new float[frames * 2];
        audio.fill(out);
        return out;
    }

    private static float[] levels(float[] out, int skip) {
        double l = 0, r = 0;
        int n = 0;

        for (int i = skip * 2; i < out.length; i += 2) {
            l += out[i] * out[i];
            r += out[i + 1] * out[i + 1];
            n++;
        }
        return new float[] { (float) Math.sqrt(l / Math.max(n, 1)), (float) Math.sqrt(r / Math.max(n, 1)) };
    }

    private static float rms(float[] out) {
        float[] lr = levels(out, 0);
        return (lr[0] + lr[1]) * 0.5f;
    }

    private static float highs(float[] out) {
        double sum = 0;

        for (int i = 2; i < out.length; i += 2) {
            float d = out[i] - out[i - 2];
            sum += d * d;
        }
        return (float) Math.sqrt(sum / (out.length / 2));
    }

    private static int peakIndex(float[] out, int channel) {
        int best = 0;

        for (int i = 0; i < out.length / 2; i++) {
            if (Math.abs(out[i * 2 + channel]) > Math.abs(out[best * 2 + channel])) {
                best = i;
            }
        }
        return best;
    }

    private static float frequency(float[] out, int skip) {
        int crossings = 0;
        int first = -1;
        int last = -1;

        for (int i = skip + 1; i < out.length / 2; i++) {
            float a = out[(i - 1) * 2] + out[(i - 1) * 2 + 1];
            float b = out[i * 2] + out[i * 2 + 1];

            if (a <= 0.0f && b > 0.0f) {
                if (first < 0) first = i;
                last = i;
                crossings++;
            }
        }
        return crossings < 2 ? 0.0f : (crossings - 1) * (float) Audio.RATE / (last - first);
    }

    private static Sound constant(float value, float seconds) {
        float[] samples = new float[(int) (Audio.RATE * seconds)];
        java.util.Arrays.fill(samples, value);
        return new Sound(samples);
    }

    private static Sound noise(float seconds) {
        float[] samples = new float[(int) (Audio.RATE * seconds)];
        java.util.Random random = new java.util.Random(3);
        for (int i = 0; i < samples.length; i++) samples[i] = random.nextFloat() * 2 - 1;
        return new Sound(samples);
    }

    private static Sound click() {
        float[] samples = new float[64];
        samples[0] = 1.0f;
        return new Sound(samples);
    }

    static byte[] makeWav(int rate, int channels, int frames, int bits, boolean floating) {
        int bytes = bits / 8;
        int dataSize = frames * channels * bytes;
        ByteBuffer b = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x46464952).putInt(36 + dataSize).putInt(0x45564157);
        b.putInt(0x20746D66).putInt(16).putShort((short) (floating ? 3 : 1)).putShort((short) channels);
        b.putInt(rate).putInt(rate * channels * bytes).putShort((short) (channels * bytes)).putShort((short) bits);
        b.putInt(0x61746164).putInt(dataSize);

        for (int i = 0; i < frames; i++) {
            double value = Math.sin(i * 0.05) * 0.6;

            for (int c = 0; c < channels; c++) {
                switch (bits) {
                    case 8: b.put((byte) (Math.round(value * 127) + 128)); break;
                    case 16: b.putShort((short) Math.round(value * 32767)); break;
                    case 24:
                        int v = (int) Math.round(value * 8388607);
                        b.put((byte) v).put((byte) (v >> 8)).put((byte) (v >> 16));
                        break;
                    default:
                        if (floating) b.putFloat((float) value);
                        else b.putInt((int) Math.round(value * 2147483647.0));
                }
            }
        }
        return b.array();
    }
}
