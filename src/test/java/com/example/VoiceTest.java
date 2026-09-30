package com.example;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.example.engine.audio.Audio;
import com.example.engine.netcode.Command;
import com.example.engine.netcode.NetClient;
import com.example.engine.netcode.NetServer;
import com.example.engine.netcode.SimulatedNetwork;
import com.example.engine.netcode.Solids;
import com.example.engine.netcode.Walker;
import com.example.engine.online.Identity;
import com.example.engine.online.NetStack;
import com.example.engine.voice.SpeechCodec;
import com.example.engine.voice.VoiceChat;
import com.example.engine.voice.VoiceInput;
import com.example.engine.voice.VoiceRelay;

import static com.example.Check.*;

public class VoiceTest {
    public static void run() {
        codec();
        verluste();
        erkennung();
        chat(0.0f);
        chat(0.1f);
    }

    static float[] speech(int count, long seed) {
        Random dice = new Random(seed);
        float[] out = new float[count];
        double phase = 0.0;
        double[] y1 = new double[3];
        double[] y2 = new double[3];
        double[][] vowels = { { 700, 1200, 2600 }, { 300, 2300, 3000 }, { 500, 900, 2400 }, { 350, 800, 2300 } };

        for (int i = 0; i < count; i++) {
            double t = i / (double) SpeechCodec.RATE;
            int part = (int) (t / 0.25);
            int kind = part % 5;
            double pitch = 110 + 60 * Math.sin(t * 3) + 40 * (part % 3);
            double source;

            if (kind == 4) {
                source = 0.0;
            } else if (kind == 3) {
                source = (dice.nextDouble() * 2 - 1) * 0.3;
            } else {
                phase += pitch / SpeechCodec.RATE;
                source = (phase % 1.0) < 0.08 ? 1.0 : -0.087;
            }

            double value = 0.0;
            double[] formants = vowels[part % 4];

            for (int k = 0; k < 3; k++) {
                double r = Math.exp(-Math.PI * (80 + k * 40) / SpeechCodec.RATE);
                double theta = 2 * Math.PI * formants[k] / SpeechCodec.RATE;
                double y = source * (1 - r) + 2 * r * Math.cos(theta) * y1[k] - r * r * y2[k];
                y2[k] = y1[k];
                y1[k] = y;
                value += y * (k == 0 ? 1.0 : 0.6);
            }
            out[i] = (float) ((kind == 3 ? source : value) * 0.25);
        }
        return out;
    }

    static float snr(float[] original, float[] decoded, int delay) {
        double noise = 0.0;
        double signal = 0.0;

        for (int i = delay + SpeechCodec.FRAME; i < decoded.length - SpeechCodec.FRAME; i++) {
            double d = decoded[i] - original[i - delay];
            noise += d * d;
            signal += original[i - delay] * original[i - delay];
        }
        return (float) (10.0 * Math.log10(signal / (noise + 1e-12)));
    }

    static void codec() {
        int count = SpeechCodec.RATE * 6;
        float[] input = speech(count, 3);

        for (int rate : new int[] { 12000, 24000 }) {
            SpeechCodec encoder = new SpeechCodec(rate);
            SpeechCodec decoder = new SpeechCodec(rate);
            float[] output = new float[count];
            byte[] frame = new byte[256];
            long bytes = 0;
            long start = System.nanoTime();

            for (int at = 0; at + SpeechCodec.FRAME <= count; at += SpeechCodec.FRAME) {
                int length = encoder.encode(input, at, frame, 0);
                bytes += length;
                decoder.decode(frame, 0, length, output, at);
            }

            float micros = (System.nanoTime() - start) / 1000.0f / (count / SpeechCodec.FRAME);
            float kilobits = bytes * 8.0f / 6.0f / 1000.0f;
            float quality = snr(input, output, SpeechCodec.FRAME);
            check("Sprachcodec " + rate / 1000 + " kbit/s: Datenrate eingehalten", kilobits <= rate / 1000.0f, kilobits + " kbit/s");
            check("Sprachcodec " + rate / 1000 + " kbit/s: gute Wiedergabe", quality > (rate < 16000 ? 6.0f : 10.0f),
                    quality + " dB Abstand zum Rauschen");
            check("Sprachcodec " + rate / 1000 + " kbit/s: schnell", micros < 1000.0f, micros + " us je 16 ms");
        }
    }

    static void verluste() {
        int count = SpeechCodec.RATE * 4;
        float[] input = speech(count, 5);
        SpeechCodec encoder = new SpeechCodec(16000);
        SpeechCodec decoder = new SpeechCodec(16000);
        float[] output = new float[count];
        byte[] frame = new byte[256];
        Random dice = new Random(2);
        float worst = 0.0f;

        for (int at = 0; at + SpeechCodec.FRAME <= count; at += SpeechCodec.FRAME) {
            int length = encoder.encode(input, at, frame, 0);
            boolean lost = dice.nextFloat() < 0.1f;
            decoder.decode(lost ? null : frame, 0, lost ? 0 : length, output, at);
        }
        for (int i = 1; i < count; i++) {
            worst = Math.max(worst, Math.abs(output[i] - output[i - 1]));
        }
        check("Sprachcodec: 10 % Verlust ohne Knacken", worst < 0.5f && snr(input, output, SpeechCodec.FRAME) > 2.0f,
                "groesster Sprung " + worst + ", " + snr(input, output, SpeechCodec.FRAME) + " dB");
    }

    static void erkennung() {
        VoiceInput input = new VoiceInput();
        Random dice = new Random(1);
        float[] frame = new float[SpeechCodec.FRAME];
        int talking = 0;

        for (int i = 0; i < 100; i++) {
            for (int k = 0; k < frame.length; k++) {
                frame[k] = (dice.nextFloat() * 2 - 1) * 0.002f;
            }
            talking += input.process(frame, 0, frame.length) ? 1 : 0;
        }

        float[] voice = speech(SpeechCodec.RATE, 7);
        int heard = 0;

        for (int at = 0; at + SpeechCodec.FRAME <= SpeechCodec.RATE * 3 / 4; at += SpeechCodec.FRAME) {
            System.arraycopy(voice, at, frame, 0, frame.length);
            heard += input.process(frame, 0, frame.length) ? 1 : 0;
        }
        check("Sprachchat: Rauschen ist keine Sprache, Sprache wird erkannt", talking < 5 && heard > 35,
                talking + " von 100 Rauschbildern, " + heard + " von 46 Sprachbildern");
    }

    static void chat(float loss) {
        SimulatedNetwork net = new SimulatedNetwork(11);
        net.latency = 0.06f;
        net.jitter = 0.03f;
        net.loss = loss;

        Identity serverId = Identity.create();
        NetStack host = new NetStack(net.open("server", 7790), serverId).clock(net::time);
        host.secure.serving(true);
        NetServer server = new NetServer(host.game()).simulation(new Walker(Solids.NONE));
        VoiceRelay relay = new VoiceRelay(host.voice(), server);
        relay.team(player -> player.name.startsWith("Rot") ? 1 : 0);

        String[] names = { "Rot-Anna", "Rot-Ben", "Blau-Cem" };
        List<NetStack> stacks = new ArrayList<>();
        List<NetClient> clients = new ArrayList<>();
        List<VoiceChat> chats = new ArrayList<>();
        List<Audio> ears = new ArrayList<>();

        for (int i = 0; i < names.length; i++) {
            NetStack stack = new NetStack(net.open("spieler" + i, 5000), Identity.create()).clock(net::time);
            stack.secure.trust(host.raw.local(), serverId.publicKey());
            clients.add(new NetClient(stack.game(), host.raw.local(), names[i]).simulation(new Walker(Solids.NONE)));
            Audio audio = new Audio();
            ears.add(audio);
            VoiceChat chat = new VoiceChat(stack.voice(), host.raw.local(), audio);
            chat.mode = VoiceChat.Mode.OPEN;
            chat.positional = false;
            chats.add(chat);
            stacks.add(stack);
        }

        float[] talk = speech(SpeechCodec.RATE * 4, 9);
        int fed = 0;
        float[] out = new float[(Audio.RATE / 60) * 2];
        double[] energy = new double[names.length];
        float busiest = 0.0f;

        for (int step = 0; step < 60 * 6; step++) {
            float dt = 1.0f / 60.0f;
            net.advance(dt);
            server.update(dt);
            relay.update();

            if (step == 120) {
                chats.get(0).channel = VoiceChat.TEAM;
            }
            if (step >= 30 && fed + SpeechCodec.RATE / 60 <= talk.length) {
                chats.get(0).microphone().feed(talk, fed, SpeechCodec.RATE / 60 + (step % 3 == 0 ? 1 : 0));
                fed += SpeechCodec.RATE / 60 + (step % 3 == 0 ? 1 : 0);
            }

            busiest = Math.max(busiest, chats.get(0).kilobitsOut());

            for (int i = 0; i < names.length; i++) {
                clients.get(i).update(dt, new Command());
                chats.get(i).update(dt, null);
                ears.get(i).fill(out);

                if (step > 150) {
                    for (float v : out) {
                        energy[i] += v * v;
                    }
                }
            }
        }

        int anna = clients.get(0).ownId();
        String label = loss > 0.0f ? " bei 10 % Verlust" : "";
        check("Sprachchat" + label + ": Team hoert Anna", chats.get(1).concealed(anna) >= 0 && energy[1] > 1.0,
                "Energie " + (float) energy[1] + ", verdeckt " + chats.get(1).concealed(anna));
        check("Sprachchat" + label + ": anderes Team hoert Teamfunk nicht", energy[2] < energy[1] * 0.02,
                "Energie " + (float) energy[2]);
        check("Sprachchat" + label + ": Datenrate klein", busiest > 5.0f && busiest < 24.0f,
                busiest + " kbit/s beim Sprechen, ohne Verschluesselung und UDP");

        if (loss > 0.0f) {
            check("Sprachchat: Verluste werden verdeckt", chats.get(1).concealed(anna) > 0, chats.get(1).concealed(anna) + " Bilder");
        }
    }
}
