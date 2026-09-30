package com.example.engine.audio;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

import com.example.engine.assets.Resources;
import com.example.engine.math.Vertex;
import com.example.engine.world.Hit;
import com.example.engine.world.World;

public class Audio {
    private int silentBlocks;
    public static final int RATE = 44100;
    public static final int BLOCK = 512;
    public static final int MAX_VOICES = 256;
    public static final int MAX_AUDIBLE = 48;
    public static final float SPEED_OF_SOUND = 343.0f;
    public static final float TELEPORT = 150.0f;
    private static final int TAIL_BLOCKS = RATE * 4 / BLOCK;

    private static final float SILENT = 0.0004f;
    private static final float HEAD_DELAY = 0.00066f * RATE;
    private static final float CEILING = 0.95f;
    private static final float RELEASE = 1.0f - (float) Math.exp(-1.0 / (0.15 * RATE));
    private static final int OCCLUSION_RAYS = 16;
    private static final float TWO_PI = 6.2831853f;

    static final class Ear {
        final float x, y, z, fx, fy, fz, rx, ry, rz, vx, vy, vz;

        Ear(float x, float y, float z, float fx, float fy, float fz, float vx, float vy, float vz) {
            this.x = x;
            this.y = y;
            this.z = z;
            float length = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
            length = length < 1e-6f ? 1.0f : length;
            this.fx = fx / length;
            this.fy = fy / length;
            this.fz = fz / length;
            float rxRaw = -this.fz;
            float rzRaw = this.fx;
            float side = (float) Math.sqrt(rxRaw * rxRaw + rzRaw * rzRaw);
            this.rx = side < 1e-6f ? 1.0f : rxRaw / side;
            this.ry = 0.0f;
            this.rz = side < 1e-6f ? 0.0f : rzRaw / side;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
        }
    }

    static final class Room {
        final float size, damping, wet, underwater;

        Room(float size, float damping, float wet, float underwater) {
            this.size = size;
            this.damping = damping;
            this.wet = wet;
            this.underwater = underwater;
        }

        boolean same(Room o) {
            return o != null && o.size == size && o.damping == damping && o.wet == wet && o.underwater == underwater;
        }
    }

    private final Map<String, Sound> cache = new ConcurrentHashMap<>();
    private final Set<String> missing = ConcurrentHashMap.newKeySet();
    private final ConcurrentLinkedQueue<Voice> incoming = new ConcurrentLinkedQueue<>();
    private final CopyOnWriteArrayList<Music> musics = new CopyOnWriteArrayList<>();
    private final AtomicInteger live = new AtomicInteger();

    private final Voice[] voices = new Voice[MAX_VOICES];
    private int count;
    private final float[] scores = new float[MAX_VOICES];
    private final int[] order = new int[MAX_VOICES];

    private volatile float[] busVolume = { 1.0f, 1.0f, 1.0f, 1.0f, 1.0f };
    private volatile boolean[] busMuted = new boolean[Bus.values().length];
    private final float[] busGain = { 1.0f, 1.0f, 1.0f, 1.0f, 1.0f };
    private volatile float master = 1.0f;
    private volatile boolean gamePaused;
    private volatile boolean clearAll;
    private volatile Ear ear = new Ear(0, 0, 0, 0, 0, -1, 0, 0, 0);
    private volatile Room room;
    private Room outside = new Room(0.35f, 0.6f, 0.06f, 0.0f);

    private final float[] mix = new float[BLOCK * 2];
    private final float[] front = new float[BLOCK * 2];
    private final float[] murk = new float[6];
    private final float[] reverbIn = new float[BLOCK];
    private final Reverb reverb = new Reverb();
    private float roomSize = 0.35f;
    private float roomDamping = 0.6f;
    private float roomWet = 0.06f;
    private float underwater;
    private float duck = 1.0f;
    private boolean speaking;
    private float limiter = 1.0f;
    private float masterGain = 1.0f;

    private volatile int audibleCount;
    private volatile int virtualCount;
    private volatile float load;

    private final List<Voice> tracked = new ArrayList<>();
    private final Map<SoundSpot, Voice> spots = new HashMap<>();
    private final Set<SoundSpot> present = new HashSet<>();
    private int rayCursor;
    private long earMovedAt;
    private float earVx;
    private float earVy;
    private float earVz;

    private SourceDataLine line;
    private Thread thread;
    private Thread loader;
    private volatile boolean running;

    public Audio() {
        room = outside;
    }

    public boolean start() {
        if (running) {
            return line != null;
        }

        try {
            AudioFormat format = new AudioFormat(RATE, 16, 2, true, false);
            line = AudioSystem.getSourceDataLine(format);
            line.open(format, BLOCK * 4 * 4);
            line.start();
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException failure) {
            System.err.println("Kein Tonausgang: " + failure.getMessage());
            line = null;
        }

        SourceDataLine output = line;
        running = true;
        thread = new Thread(() -> pump(output), "Ton");
        thread.setDaemon(true);
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.start();

        loader = new Thread(this::feed, "Musikladen");
        loader.setDaemon(true);
        loader.start();
        return output != null;
    }

    public void stop() {
        running = false;

        for (Thread t : new Thread[] { thread, loader }) {
            if (t != null) {
                try {
                    t.join(300);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
        }
        thread = null;
        loader = null;

        if (line != null) {
            line.stop();
            line.close();
            line = null;
        }
    }

    public Sound load(String resource) {
        Sound known = cache.get(resource);

        if (known != null) {
            return known;
        }
        if (missing.contains(resource)) {
            return null;
        }

        try (InputStream in = Resources.open(resource)) {
            if (in == null) {
                System.err.println("Klang nicht gefunden: " + resource);
                missing.add(resource);
                return null;
            }

            Sound sound = Wav.decode(in.readAllBytes(), RATE);
            cache.put(resource, sound);
            return sound;
        } catch (Exception failure) {
            System.err.println("Klang nicht lesbar: " + resource + " (" + failure.getMessage() + ")");
            missing.add(resource);
            return null;
        }
    }

    public Voice play(Sound sound, float volume) {
        return play(sound, Bus.EFFECTS, volume);
    }

    public Voice play(Sound sound, Bus bus, float volume) {
        return start(voice(sound, bus, volume, false));
    }

    public Voice playAt(Sound sound, Vertex position, float volume) {
        Voice voice = voice(sound, Bus.EFFECTS, volume, false);
        return voice == null ? null : start(voice.at(position));
    }

    public Voice loop(Sound sound, float volume) {
        return start(voice(sound, Bus.AMBIENCE, volume, true));
    }

    public Voice loopAt(Sound sound, Vertex position, float volume) {
        Voice voice = voice(sound, Bus.AMBIENCE, volume, true);
        return voice == null ? null : start(voice.at(position));
    }

    public Voice voice(Sound sound, Bus bus, float volume, boolean loop) {
        if (sound == null || sound.samples.length == 0) {
            return null;
        }
        return new Voice(sound, bus, Math.max(volume, 0.0f), loop);
    }

    public Voice start(Voice voice) {
        if (voice == null) {
            return null;
        }

        voice.fade = voice.fadeIn > 0.0f ? 0.0f : 1.0f;
        voice.fadeStep = voice.fadeIn > 0.0f ? 1.0f / (voice.fadeIn * RATE) : 0.0f;
        live.incrementAndGet();
        incoming.add(voice);

        if (voice.positional) {
            tracked.add(voice);
        }
        return voice;
    }

    public Music music(String resource) {
        return new Music(this, resource);
    }

    public void playMusic(Music music, float fade) {
        for (Music other : musics) {
            if (other != music) {
                other.stop(fade);
            }
        }
        if (music != null) {
            music.start(fade);
        }
    }

    void attach(Music music) {
        musics.addIfAbsent(music);
    }

    public void volume(Bus bus, float value) {
        float[] next = busVolume.clone();
        next[bus.ordinal()] = Math.min(Math.max(value, 0.0f), 2.0f);
        busVolume = next;
    }

    public float volume(Bus bus) {
        return busVolume[bus.ordinal()];
    }

    public void mute(Bus bus, boolean on) {
        boolean[] next = busMuted.clone();
        next[bus.ordinal()] = on;
        busMuted = next;
    }

    public void master(float value) {
        master = Math.min(Math.max(value, 0.0f), 2.0f);
    }

    public float master() {
        return master;
    }

    public void pause(boolean on) {
        gamePaused = on;
    }

    public boolean paused() {
        return gamePaused;
    }

    public void acoustics(float size, float damping, float wet) {
        outside = new Room(clamp(size), clamp(damping), clamp(wet), 0.0f);
        room = outside;
    }

    public void stopAll() {
        clearAll = true;

        for (Music music : musics) {
            music.stop(0.05f);
        }
        for (Voice voice : spots.values()) {
            voice.stop();
        }
        spots.clear();
        tracked.clear();
    }

    public int playing() {
        return live.get();
    }

    public int audible() {
        return audibleCount;
    }

    public int virtual() {
        return virtualCount;
    }

    public float load() {
        return load;
    }

    public void listener(Vertex position, Vertex direction) {
        long now = System.nanoTime();
        Ear before = ear;

        if (earMovedAt != 0L) {
            float dt = (now - earMovedAt) / 1.0e9f;

            if (dt > 0.001f && dt < 0.5f) {
                float sx = (position.x - before.x) / dt;
                float sy = (position.y - before.y) / dt;
                float sz = (position.z - before.z) / dt;

                if (sx * sx + sy * sy + sz * sz > TELEPORT * TELEPORT) {
                    earVx = 0.0f;
                    earVy = 0.0f;
                    earVz = 0.0f;
                } else {
                    float blend = Math.min(dt * 10.0f, 1.0f);
                    earVx += (sx - earVx) * blend;
                    earVy += (sy - earVy) * blend;
                    earVz += (sz - earVz) * blend;
                }
            }
        }
        earMovedAt = now;
        ear = new Ear(position.x, position.y, position.z, direction.x, direction.y, direction.z, earVx, earVy, earVz);
    }

    public void update(World world, float dt) {
        Ear e = ear;
        Vertex here = new Vertex(e.x, e.y, e.z);

        tracked.removeIf(voice -> voice.finished);

        for (Voice voice : tracked) {
            if (voice.followed != null) {
                voice.at(voice.followed.center());
            }
        }

        if (world != null) {
            occlude(world, e);
            spots(world, here);
            room(world, here);
        }
    }

    private void occlude(World world, Ear e) {
        int total = tracked.size();

        for (int k = 0; k < Math.min(OCCLUSION_RAYS, total); k++) {
            rayCursor = (rayCursor + 1) % total;
            Voice voice = tracked.get(rayCursor);
            float dx = voice.x - e.x;
            float dy = voice.y - e.y;
            float dz = voice.z - e.z;
            float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

            if (distance < 0.5f || distance > voice.far) {
                voice.occlusionTarget = 0.0f;
                continue;
            }

            Vertex direction = new Vertex(dx / distance, dy / distance, dz / distance);
            Hit hit = world.raycast(new Vertex(e.x, e.y, e.z), direction, distance - 0.3f);
            voice.occlusionTarget = hit.hit ? 1.0f : 0.0f;
        }
    }

    private void spots(World world, Vertex here) {
        present.clear();
        present.addAll(world.sounds());

        Iterator<Map.Entry<SoundSpot, Voice>> it = spots.entrySet().iterator();

        while (it.hasNext()) {
            Map.Entry<SoundSpot, Voice> entry = it.next();
            SoundSpot spot = entry.getKey();
            boolean gone = !present.contains(spot) || !entry.getValue().playing()
                    || !spot.everywhere() && spot.position.subtract(here).length() > spot.range * 1.2f;

            if (gone) {
                entry.getValue().stop(0.4f);
                it.remove();
            } else {
                entry.getValue().volume(spot.volume);
            }
        }

        for (SoundSpot spot : world.sounds()) {
            if (spots.containsKey(spot)) {
                continue;
            }
            if (!spot.everywhere() && spot.position.subtract(here).length() > spot.range * 1.05f) {
                continue;
            }

            Sound sound = load(spot.sound);
            Voice voice = voice(sound, Bus.AMBIENCE, spot.volume, true);

            if (voice == null) {
                continue;
            }

            voice.fadeIn(0.5f);
            voice.cursor = Math.floorMod(spot.hashCode(), sound.samples.length);

            if (!spot.everywhere()) {
                voice.at(spot.position).range(Math.max(1.0f, spot.range * 0.12f), spot.range);
            }
            spots.put(spot, start(voice));
        }
    }

    private void room(World world, Vertex here) {
        ReverbZone best = null;

        for (ReverbZone zone : world.reverbs()) {
            if (zone.contains(here) && (best == null || zone.volume() < best.volume())) {
                best = zone;
            }
        }

        ReverbZone base = world.acoustics;
        float wet = best != null ? best.wet : base != null ? base.wet : outside.wet;
        float size = best != null ? best.size : base != null ? base.size : outside.size;
        float damping = best != null ? best.damping : base != null ? base.damping : outside.damping;
        float water = world.scene.waterAt(here) != null ? 1.0f : 0.0f;
        Room next = new Room(size, damping, wet, water);

        if (!next.same(room)) {
            room = next;
        }
    }

    public void fill(float[] target) {
        int frames = target.length / 2;
        int done = 0;

        while (done < frames) {
            int n = Math.min(BLOCK, frames - done);
            render(n);
            System.arraycopy(mix, 0, target, done * 2, n * 2);
            done += n;
        }
    }

    private void render(int frames) {
        Arrays.fill(mix, 0, frames * 2, 0.0f);
        Arrays.fill(front, 0, frames * 2, 0.0f);
        Arrays.fill(reverbIn, 0, frames, 0.0f);

        admit();

        if (count == 0 && musics.isEmpty()) {
            if (++silentBlocks > TAIL_BLOCKS) {
                audibleCount = 0;
                virtualCount = 0;
                return;
            }
        } else {
            silentBlocks = 0;
        }

        smooth(frames);

        Ear e = ear;
        int candidates = 0;
        boolean speech = false;

        for (int i = 0; i < count; i++) {
            Voice voice = voices[i];
            aim(voice, e);

            if (voice.audibility > SILENT) {
                order[candidates] = i;
                scores[candidates] = voice.audibility * (1.0f + Math.max(voice.priority, -0.9f));
                candidates++;
                speech |= voice.bus == Bus.SPEECH;
            }
        }
        speaking = speech;

        sort(candidates);
        int audible = Math.min(candidates, MAX_AUDIBLE);

        for (int i = 0; i < count; i++) {
            voices[i].benched = true;
        }
        for (int k = 0; k < audible; k++) {
            voices[order[k]].benched = false;
        }

        int virtuals = 0;

        for (int i = 0; i < count; i++) {
            Voice voice = voices[i];
            boolean held = paused(voice);

            if (!voice.benched) {
                if (!voice.real) {
                    begin(voice);
                }
                mixVoice(voice, frames, held);
            } else if (voice.real) {
                voice.targetLeft = 0.0f;
                voice.targetRight = 0.0f;
                voice.targetSend = 0.0f;
                mixVoice(voice, frames, held);
                voice.real = false;
            } else {
                if (!held) {
                    advance(voice, frames);
                }
                virtuals++;
            }
        }

        audibleCount = audible;
        virtualCount = virtuals;
        sweep();

        reverb.set(roomSize, roomDamping);
        reverb.process(reverbIn, mix, frames, roomWet * 3.0f);
        submerge(frames);

        float musicGain = busGain[Bus.MUSIC.ordinal()] * duck;

        for (Music music : musics) {
            music.mix(front, frames, musicGain);

            if (music.stream == null || music.stream.done) {
                musics.remove(music);
            }
        }

        for (int i = 0; i < frames * 2; i++) {
            mix[i] += front[i];
        }

        finish(frames);
    }

    private void submerge(int frames) {
        if (underwater < 0.001f && murk[0] == 0.0f && murk[3] == 0.0f) {
            return;
        }

        float c = 1.0f + (coefficient(450.0f) - 1.0f) * underwater;

        for (int i = 0; i < frames; i++) {
            for (int side = 0; side < 2; side++) {
                int m = side * 3;
                float x = mix[i * 2 + side];
                murk[m] += (x - murk[m]) * c;
                murk[m + 1] += (murk[m] - murk[m + 1]) * c;
                murk[m + 2] += (murk[m + 1] - murk[m + 2]) * c;
                mix[i * 2 + side] = murk[m + 2];
            }
        }

        if (underwater < 0.001f) {
            Arrays.fill(murk, 0.0f);
        }
    }

    private void admit() {
        if (clearAll) {
            clearAll = false;

            for (int i = 0; i < count; i++) {
                voices[i].stop(0.02f);
            }
        }

        Voice voice;

        while ((voice = incoming.poll()) != null) {
            if (count == MAX_VOICES) {
                int weakest = 0;

                for (int i = 1; i < count; i++) {
                    Voice a = voices[i];
                    Voice b = voices[weakest];

                    if (a.priority < b.priority || a.priority == b.priority && a.audibility < b.audibility) {
                        weakest = i;
                    }
                }

                if (voices[weakest].priority > voice.priority) {
                    voice.finished = true;
                    live.decrementAndGet();
                    continue;
                }

                voices[weakest].finished = true;
                live.decrementAndGet();
                voices[weakest] = voices[--count];
            }
            voices[count++] = voice;
        }
    }

    private void smooth(int frames) {
        float blend = 1.0f - (float) Math.exp(-frames / (0.05 * RATE));
        float[] volumes = busVolume;
        boolean[] muted = busMuted;

        for (int b = 0; b < busGain.length; b++) {
            float wanted = muted[b] ? 0.0f : volumes[b];
            busGain[b] += (wanted - busGain[b]) * blend;
        }

        float duckTarget = speaking ? 0.35f : 1.0f;
        float duckBlend = 1.0f - (float) Math.exp(-frames / ((duckTarget < duck ? 0.08 : 0.6) * RATE));
        duck += (duckTarget - duck) * duckBlend;

        Room r = room;
        float roomBlend = 1.0f - (float) Math.exp(-frames / (0.3 * RATE));
        roomSize += (r.size - roomSize) * roomBlend;
        roomDamping += (r.damping - roomDamping) * roomBlend;
        roomWet += (r.wet - roomWet) * roomBlend;
        underwater += (r.underwater - underwater) * (1.0f - (float) Math.exp(-frames / (0.1 * RATE)));
        masterGain += (master - masterGain) * blend;
    }

    private boolean paused(Voice voice) {
        return voice.paused || gamePaused && voice.bus != Bus.INTERFACE && voice.bus != Bus.MUSIC;
    }

    private void aim(Voice voice, Ear e) {
        if (voice.stopAfter >= 0.0f && voice.fadeStep >= 0.0f) {
            voice.fadeStep = -1.0f / (voice.stopAfter * RATE);
        }

        float bus = busGain[voice.bus.ordinal()];

        if (voice.bus == Bus.AMBIENCE) {
            bus *= duck;
        }

        float gain = voice.volume * bus;
        float left = 1.0f;
        float right = 1.0f;
        float cutoff = 20000.0f;
        float cutoffFar = 20000.0f;
        float send = 0.0f;
        float delayLeft = 0.0f;
        float delayRight = 0.0f;
        float doppler = 1.0f;
        boolean world = voice.bus != Bus.INTERFACE && voice.bus != Bus.MUSIC;

        if (voice.positional) {
            float dx = voice.x - e.x;
            float dy = voice.y - e.y;
            float dz = voice.z - e.z;
            float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float nx = 0.0f;
            float ny = 0.0f;
            float nz = 0.0f;

            if (distance > 1e-4f) {
                nx = dx / distance;
                ny = dy / distance;
                nz = dz / distance;
            }

            float near = voice.near;
            float far = voice.far;
            float falloff = distance <= near ? 1.0f : near / (near + (distance - near));
            falloff *= 1.0f - smoothstep(far * 0.75f, far, distance);

            voice.occlusion += (voice.occlusionTarget - voice.occlusion) * 0.12f;
            float blocked = voice.occlusion;

            float pan = nx * e.rx + ny * e.ry + nz * e.rz;
            float front = nx * e.fx + ny * e.fy + nz * e.fz;

            left = (float) Math.sqrt(Math.max(0.0f, 1.0f - 0.85f * pan));
            right = (float) Math.sqrt(Math.max(0.0f, 1.0f + 0.85f * pan));

            cutoff = 20000.0f / (1.0f + distance * 0.012f);
            cutoff *= 1.0f - 0.75f * Math.max(0.0f, -front);
            cutoff *= 1.0f - 0.9f * blocked;
            cutoffFar = cutoff * (1.0f - 0.7f * Math.abs(pan));

            gain *= falloff * (1.0f - 0.55f * blocked);
            send = 0.25f + 0.75f * smoothstep(0.0f, far * 0.5f, distance);

            float delay = Math.abs(pan) * HEAD_DELAY;
            delayLeft = pan > 0.0f ? delay : 0.0f;
            delayRight = pan < 0.0f ? delay : 0.0f;

            float c = SPEED_OF_SOUND;
            float towardListener = clampSpeed(e.vx * nx + e.vy * ny + e.vz * nz);
            float awaySource = clampSpeed(voice.vx * nx + voice.vy * ny + voice.vz * nz);
            doppler = Math.min(Math.max((c + towardListener) / (c + awaySource), 0.5f), 2.0f);
        } else if (world) {
            send = 0.15f;
        }

        if (world && underwater > 0.001f) {
            gain *= 1.0f - 0.2f * underwater;
            send += 0.4f * underwater;
        }

        boolean rightFar = delayRight > 0.0f;
        voice.targetLeft = gain * left;
        voice.targetRight = gain * right;
        voice.targetSend = world ? gain * send : 0.0f;
        voice.targetCoefLeft = coefficient(rightFar ? cutoff : cutoffFar);
        voice.targetCoefRight = coefficient(rightFar ? cutoffFar : cutoff);

        if (!voice.positional) {
            voice.targetCoefLeft = cutoff >= 19999.0f ? 1.0f : coefficient(cutoff);
            voice.targetCoefRight = voice.targetCoefLeft;
        }

        voice.targetDelayLeft = delayLeft;
        voice.targetDelayRight = delayRight;
        voice.doppler += (doppler - voice.doppler) * 0.3f;
        voice.step = voice.pitch * voice.doppler;
        voice.audibility = Math.max(voice.targetLeft, voice.targetRight)
                * Math.max(voice.fade, voice.fadeStep > 0.0f ? 0.05f : 0.0f);

        if (voice.fade <= 0.0f && voice.fadeStep < 0.0f) {
            voice.finished = true;
        }
    }

    private void begin(Voice voice) {
        boolean fresh = !voice.started;
        voice.started = true;
        voice.left = fresh ? voice.targetLeft : 0.0f;
        voice.right = fresh ? voice.targetRight : 0.0f;
        voice.send = fresh ? voice.targetSend : 0.0f;
        voice.lowLeft = 0.0f;
        voice.lowRight = 0.0f;
        voice.coefLeft = voice.targetCoefLeft;
        voice.coefRight = voice.targetCoefRight;
        voice.delayLeft = voice.targetDelayLeft;
        voice.delayRight = voice.targetDelayRight;
        Arrays.fill(voice.delay, 0.0f);
        voice.real = true;
    }

    private void mixVoice(Voice voice, int frames, boolean held) {
        if (held) {
            voice.targetLeft = 0.0f;
            voice.targetRight = 0.0f;
            voice.targetSend = 0.0f;

            if (voice.left < 1e-5f && voice.right < 1e-5f) {
                voice.left = 0.0f;
                voice.right = 0.0f;
                voice.send = 0.0f;
                return;
            }
        }

        float[] data = voice.sound.samples;
        int length = data.length;
        float[] delay = voice.delay;
        float[] out = voice.bus == Bus.INTERFACE ? front : mix;
        float[] wet = reverbIn;

        float inv = 1.0f / frames;
        float gl = voice.left;
        float gr = voice.right;
        float gs = voice.send;
        float dgl = (voice.targetLeft - gl) * inv;
        float dgr = (voice.targetRight - gr) * inv;
        float dgs = (voice.targetSend - gs) * inv;

        voice.coefLeft += (voice.targetCoefLeft - voice.coefLeft) * 0.5f;
        voice.coefRight += (voice.targetCoefRight - voice.coefRight) * 0.5f;
        float cl = voice.coefLeft;
        float cr = voice.coefRight;

        float dl = voice.delayLeft;
        float dr = voice.delayRight;
        float ddl = clampStep(voice.targetDelayLeft - dl, frames) * inv;
        float ddr = clampStep(voice.targetDelayRight - dr, frames) * inv;

        float lowL = voice.lowLeft;
        float lowR = voice.lowRight;
        float fade = voice.fade;
        float fadeStep = voice.fadeStep;
        double at = voice.cursor;
        double begun = at;
        double step = held ? 0.0 : voice.step;
        int write = voice.delayAt;
        boolean loop = voice.loop;
        int i = 0;

        for (; i < frames; i++) {
            int index = (int) at;

            if (index >= length) {
                if (!loop) {
                    voice.finished = true;
                    break;
                }
                at -= length;
                index = (int) at;
            }

            float blend = (float) (at - index);
            float a = data[index];
            float b = index + 1 < length ? data[index + 1] : loop ? data[0] : 0.0f;
            float x = (a + (b - a) * blend) * fade;

            if (fadeStep != 0.0f) {
                fade += fadeStep;

                if (fade >= 1.0f) {
                    fade = 1.0f;
                    fadeStep = 0.0f;
                } else if (fade <= 0.0f) {
                    fade = 0.0f;
                    voice.finished = true;
                }
            }

            delay[write] = x;
            float xl = tap(delay, write, dl);
            float xr = tap(delay, write, dr);
            write = (write + 1) & (Voice.DELAY - 1);

            lowL += (xl - lowL) * cl;
            lowR += (xr - lowR) * cr;

            out[i * 2] += lowL * gl;
            out[i * 2 + 1] += lowR * gr;
            wet[i] += (lowL + lowR) * 0.5f * gs;

            gl += dgl;
            gr += dgr;
            gs += dgs;
            dl += ddl;
            dr += ddr;
            at += step;

            if (voice.finished) {
                break;
            }
        }

        voice.cursor = at;

        if (voice.sound instanceof Stream stream) {
            stream.consumed(begun, at);
        }
        voice.left = voice.targetLeft;
        voice.right = voice.targetRight;
        voice.send = voice.targetSend;
        voice.delayLeft = dl;
        voice.delayRight = dr;
        voice.lowLeft = Math.abs(lowL) < 1e-20f ? 0.0f : lowL;
        voice.lowRight = Math.abs(lowR) < 1e-20f ? 0.0f : lowR;
        voice.fade = fade;
        voice.fadeStep = fadeStep;
        voice.delayAt = write;
    }

    private void advance(Voice voice, int frames) {
        double begun = voice.cursor;
        double at = voice.cursor + voice.step * frames;
        int length = voice.sound.samples.length;

        if (voice.fadeStep < 0.0f) {
            voice.fade += voice.fadeStep * frames;

            if (voice.fade <= 0.0f) {
                voice.finished = true;
            }
        } else if (voice.fadeStep > 0.0f) {
            voice.fade = Math.min(voice.fade + voice.fadeStep * frames, 1.0f);
        }

        if (at >= length) {
            if (voice.loop) {
                at %= length;
            } else {
                voice.finished = true;
            }
        }
        voice.cursor = at;

        if (voice.sound instanceof Stream stream) {
            stream.consumed(begun, at);
        }
    }

    private void sweep() {
        for (int i = 0; i < count; ) {
            if (voices[i].finished) {
                voices[i] = voices[--count];
                voices[count] = null;
                live.decrementAndGet();
            } else {
                i++;
            }
        }
    }

    private void sort(int n) {
        for (int i = 1; i < n; i++) {
            float score = scores[i];
            int index = order[i];
            int j = i - 1;

            while (j >= 0 && scores[j] < score) {
                scores[j + 1] = scores[j];
                order[j + 1] = order[j];
                j--;
            }
            scores[j + 1] = score;
            order[j + 1] = index;
        }
    }

    private void finish(int frames) {
        float gain = limiter;
        float level = masterGain;

        for (int i = 0; i < frames; i++) {
            float l = mix[i * 2] * level;
            float r = mix[i * 2 + 1] * level;
            float peak = Math.max(Math.abs(l), Math.abs(r));

            gain += (1.0f - gain) * RELEASE;

            if (peak * gain > CEILING) {
                gain = CEILING / peak;
            }

            mix[i * 2] = l * gain;
            mix[i * 2 + 1] = r * gain;
        }
        limiter = gain;
    }

    private void pump(SourceDataLine output) {
        float[] block = new float[BLOCK * 2];
        byte[] bytes = new byte[BLOCK * 4];
        int seed = 0x2545F491;
        long blockNanos = 1_000_000_000L * BLOCK / RATE;
        long next = System.nanoTime();

        while (running) {
            long begun = System.nanoTime();
            fill(block);
            load = (System.nanoTime() - begun) / (float) blockNanos;

            for (int i = 0; i < block.length; i++) {
                seed ^= seed << 13;
                seed ^= seed >>> 17;
                seed ^= seed << 5;
                float a = (seed & 0xFFFF) / 65536.0f;
                seed ^= seed << 13;
                seed ^= seed >>> 17;
                seed ^= seed << 5;
                float b = (seed & 0xFFFF) / 65536.0f;

                float value = block[i] * 32767.0f + (a - b);
                int sample = Math.round(Math.max(-32768.0f, Math.min(32767.0f, value)));
                bytes[i * 2] = (byte) sample;
                bytes[i * 2 + 1] = (byte) (sample >> 8);
            }

            if (output != null) {
                output.write(bytes, 0, bytes.length);
            } else {
                next += blockNanos;
                long wait = next - System.nanoTime();

                if (wait > 0) {
                    try {
                        Thread.sleep(wait / 1_000_000L, (int) (wait % 1_000_000L));
                    } catch (InterruptedException stopped) {
                        return;
                    }
                } else {
                    next = System.nanoTime();
                }
            }
        }
    }

    public void refill() {
        for (Music music : musics) {
            music.feed();
        }
    }

    private void feed() {
        while (running) {
            refill();

            try {
                Thread.sleep(15);
            } catch (InterruptedException stopped) {
                return;
            }
        }
    }

    private static float tap(float[] delay, int write, float samples) {
        if (samples <= 0.0f) {
            return delay[write];
        }

        int whole = (int) samples;
        float part = samples - whole;
        float a = delay[(write - whole) & (Voice.DELAY - 1)];
        float b = delay[(write - whole - 1) & (Voice.DELAY - 1)];
        return a + (b - a) * part;
    }

    private static float coefficient(float cutoff) {
        return 1.0f - (float) Math.exp(-TWO_PI * Math.max(cutoff, 20.0f) / RATE);
    }

    private static float clampStep(float delta, int frames) {
        float most = frames / 64.0f;
        return Math.max(-most, Math.min(most, delta));
    }

    private static float clampSpeed(float v) {
        return Math.max(-SPEED_OF_SOUND * 0.5f, Math.min(SPEED_OF_SOUND * 0.5f, v));
    }

    private static float smoothstep(float a, float b, float x) {
        float t = Math.min(Math.max((x - a) / (b - a), 0.0f), 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    private static float clamp(float v) {
        return Math.min(Math.max(v, 0.0f), 1.0f);
    }
}
