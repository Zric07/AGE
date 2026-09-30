package com.example.engine.voice;

import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

import com.example.engine.audio.Audio;
import com.example.engine.audio.Bus;
import com.example.engine.audio.Stream;
import com.example.engine.audio.Voice;
import com.example.engine.math.Vertex;
import com.example.engine.netcode.Transport;
import com.example.engine.online.Mux;

public final class VoiceChat {
    public enum Mode { OFF, PUSH_TO_TALK, OPEN }

    public static final int ALL = 0;
    public static final int TEAM = 1;
    public static final int NEAR = 2;

    static final int UP = 1;
    static final int DOWN = 2;
    static final int FRAMES_PER_PACKET = 2;

    public Mode mode = Mode.PUSH_TO_TALK;
    public int channel = ALL;
    public float volume = 1.0f;
    public float near = 2.0f;
    public float far = 30.0f;
    public boolean positional = true;

    private final Transport transport;
    private final SocketAddress server;
    private final Audio audio;
    private final Microphone microphone = new Microphone();
    private final VoiceInput input = new VoiceInput();
    private final SpeechCodec encoder;
    private final Map<Integer, Speaker> speakers = new HashMap<>();
    private final float[] frame = new float[SpeechCodec.FRAME];
    private final float[] decoded = new float[SpeechCodec.FRAME];
    private final byte[] packet = new byte[512];
    private final byte[] incoming = new byte[2048];
    private final SocketAddress[] from = new SocketAddress[1];
    private final byte[][] popped = new byte[1][];
    private final List<Integer> talking = new ArrayList<>();

    private boolean pushed;
    private boolean sending;
    private int seq;
    private int packed;
    private int packetLength;
    private double time;
    private long bytesOut;
    private long bytesIn;
    private float rateOut;
    private float rateIn;
    private double rateAt;
    private long lastOut;
    private long lastIn;

    private final class Speaker {
        final int id;
        final SpeechCodec decoder = new SpeechCodec(24000);
        final JitterBuffer jitter = new JitterBuffer();
        final Stream stream = new Stream(SpeechCodec.RATE, 1.0f);
        Voice voice;
        double heard = -10.0;
        float gain = 1.0f;
        boolean muted;
        boolean was;

        Speaker(int id) {
            this.id = id;
            stream.targetLead = SpeechCodec.FRAME * 3;
            stream.minLead = SpeechCodec.FRAME / 2;
            stream.maxLead = SpeechCodec.FRAME * 16;

            if (audio != null) {
                voice = audio.voice(stream, Bus.SPEECH, volume, true);

                if (voice != null) {
                    voice.pitch(stream.pitch()).range(near, far).priority(2);
                    audio.start(voice);
                }
            }
        }
    }

    public VoiceChat(Transport transport, SocketAddress server, Audio audio) {
        this.transport = transport;
        this.server = server;
        this.audio = audio;
        this.encoder = new SpeechCodec(16000);
    }

    public boolean start() {
        return microphone.start();
    }

    public Microphone microphone() {
        return microphone;
    }

    public VoiceInput input() {
        return input;
    }

    public void bitrate(int bitsPerSecond) {
        encoder.bitrate(bitsPerSecond);
    }

    public void push(boolean down) {
        pushed = down;
    }

    public boolean transmitting() {
        return sending;
    }

    public float inputLevel() {
        return input.level();
    }

    public List<Integer> speaking() {
        talking.clear();

        for (Speaker speaker : speakers.values()) {
            if (time - speaker.heard < 0.3 && !speaker.muted) {
                talking.add(speaker.id);
            }
        }
        return talking;
    }

    public boolean speaking(int id) {
        Speaker speaker = speakers.get(id);
        return speaker != null && time - speaker.heard < 0.3 && !speaker.muted;
    }

    public void mute(int id, boolean on) {
        speaker(id).muted = on;
    }

    public boolean muted(int id) {
        Speaker speaker = speakers.get(id);
        return speaker != null && speaker.muted;
    }

    public void volume(int id, float gain) {
        speaker(id).gain = Math.max(0.0f, Math.min(gain, 4.0f));
    }

    public float kilobitsOut() {
        return rateOut * 8.0f / 1000.0f;
    }

    public float kilobitsIn() {
        return rateIn * 8.0f / 1000.0f;
    }

    public int concealed(int id) {
        Speaker speaker = speakers.get(id);
        return speaker == null ? 0 : speaker.jitter.concealed();
    }

    public long buffered(int id) {
        Speaker speaker = speakers.get(id);
        return speaker == null ? 0 : speaker.stream.buffered();
    }

    public void update(float dt, IntFunction<Vertex> where) {
        time += dt;
        capture();
        receive();
        play(where);

        if (time - rateAt >= 1.0) {
            float span = (float) (time - rateAt);
            rateOut = (bytesOut - lastOut) / span;
            rateIn = (bytesIn - lastIn) / span;
            lastOut = bytesOut;
            lastIn = bytesIn;
            rateAt = time;
        }
    }

    public void close() {
        microphone.stop();

        for (Speaker speaker : speakers.values()) {
            if (speaker.voice != null) {
                speaker.voice.stop();
            }
        }
        speakers.clear();
    }

    private void capture() {
        while (microphone.available() >= SpeechCodec.FRAME && microphone.take(frame, 0, SpeechCodec.FRAME)) {
            boolean speech = input.process(frame, 0, SpeechCodec.FRAME);
            boolean wanted = switch (mode) {
                case OFF -> false;
                case PUSH_TO_TALK -> pushed;
                case OPEN -> speech;
            };

            if (wanted && !sending) {
                encoder.reset();
                packed = 0;
            }
            if (!wanted && sending) {
                if (packed > 0) {
                    flush();
                }
                finish();
            }
            sending = wanted;

            if (wanted) {
                encode();
            }
            seq = (seq + 1) & 0xFFFF;
        }
    }

    private void encode() {
        if (packed == 0) {
            packet[0] = (byte) Mux.VOICE;
            packet[1] = (byte) UP;
            packet[2] = (byte) seq;
            packet[3] = (byte) (seq >>> 8);
            packet[4] = (byte) channel;
            packet[5] = 0;
            packetLength = 6;
        }

        int length = encoder.encode(frame, 0, packet, packetLength + 1);
        packet[packetLength] = (byte) length;
        packetLength += 1 + length;
        packed++;
        packet[5] = (byte) packed;

        if (packed == FRAMES_PER_PACKET) {
            flush();
        }
    }

    private void finish() {
        packet[0] = (byte) Mux.VOICE;
        packet[1] = (byte) UP;
        packet[2] = (byte) seq;
        packet[3] = (byte) (seq >>> 8);
        packet[4] = (byte) channel;
        packet[5] = 0;
        packet[6] = 0;

        for (int i = 0; i < 2; i++) {
            transport.send(server, packet, 7);
            bytesOut += 7;
        }
    }

    private void flush() {
        transport.send(server, packet, packetLength);
        bytesOut += packetLength;
        packed = 0;
    }

    private void receive() {
        int length;

        while ((length = transport.receive(incoming, from)) >= 0) {
            if (length < 8 || (incoming[0] & 0xFF) != Mux.VOICE || incoming[1] != DOWN) {
                continue;
            }

            bytesIn += length;
            int id = (incoming[2] & 0xFF) | (incoming[3] & 0xFF) << 8;
            int first = (incoming[4] & 0xFF) | (incoming[5] & 0xFF) << 8;
            int count = incoming[7] & 0xFF;
            Speaker speaker = speaker(id);

            if (count == 0) {
                speaker.jitter.end(first);
                continue;
            }

            speaker.heard = time;
            int at = 8;

            for (int i = 0; i < count && at < length; i++) {
                int size = incoming[at] & 0xFF;

                if (at + 1 + size > length) {
                    break;
                }
                speaker.jitter.push((first + i) & 0xFFFF, incoming, at + 1, size, time);
                at += 1 + size;
            }
        }
    }

    private void play(IntFunction<Vertex> where) {
        for (Speaker speaker : speakers.values()) {
            if (speaker.voice != null) {
                speaker.voice.volume(speaker.muted ? 0.0f : volume * speaker.gain);
                Vertex position = positional && where != null ? where.apply(speaker.id) : null;

                if (position != null) {
                    speaker.voice.at(position);
                }
            }

            int budget = 12;

            while (budget-- > 0 && speaker.stream.buffered() < speaker.stream.targetLead + SpeechCodec.FRAME) {
                int length = speaker.jitter.pop(popped);

                if (length == -2) {
                    if (speaker.was) {
                        speaker.decoder.reset();
                        speaker.was = false;
                    }
                    break;
                }

                speaker.was = true;
                speaker.decoder.decode(length < 0 ? null : popped[0], 0, Math.max(length, 0), decoded, 0);
                speaker.stream.write(decoded, 0, SpeechCodec.FRAME);
            }
        }
    }

    private Speaker speaker(int id) {
        Speaker speaker = speakers.get(id);

        if (speaker == null) {
            speaker = new Speaker(id);
            speakers.put(id, speaker);
        }
        return speaker;
    }
}
