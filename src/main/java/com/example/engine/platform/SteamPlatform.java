package com.example.engine.platform;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import org.lwjgl.system.Library;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.SharedLibrary;
import org.lwjgl.system.libffi.FFIType;

public final class SteamPlatform extends Platform {
    private static final int CREATE_ITEM_RESULT = 3403;
    private static final int SUBMIT_ITEM_RESULT = 3404;
    private static final int INSTALLED = 4;

    private final SharedLibrary library;
    private final int appId;
    private final boolean restart;
    private final Map<String, Ffi.Function> calls = new LinkedHashMap<>();
    private final ByteBuffer scratch = MemoryUtil.memCalloc(2048);
    private final boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");

    private long stats;
    private long storage;
    private long ugc;
    private long friends;
    private long user;
    private long utils;
    private long apps;
    private Stats achievements;
    private RemoteStorage cloud;
    private Items workshop;
    private boolean closed;

    private SteamPlatform(SharedLibrary library, int appId, boolean restart) {
        this.library = library;
        this.appId = appId;
        this.restart = restart;
    }

    public static SteamPlatform start(int appId, Path dataFolder) {
        Path found = locate();

        if (found == null) {
            return null;
        }

        SharedLibrary library;

        try {
            library = Library.loadNative(SteamPlatform.class, "org.lwjgl", found.toAbsolutePath().toString());
        } catch (Throwable failure) {
            System.err.println("Steam-Bibliothek nicht ladbar: " + failure.getMessage());
            return null;
        }

        boolean installed = Boolean.getBoolean("agej.installiert");
        Ffi.Function restartCheck = Ffi.find(library, Ffi.BOOL, "SteamAPI_RestartAppIfNecessary", Ffi.UINT);

        if (installed && restartCheck != null && restartCheck.yes(appId)) {
            System.out.println("Spiel wird ueber Steam neu gestartet");
            return new SteamPlatform(library, appId, true);
        }

        if (!installed) {
            Path idFile = Paths.get("steam_appid.txt");

            try {
                if (!Files.exists(idFile)) {
                    Files.writeString(idFile, String.valueOf(appId), StandardCharsets.US_ASCII);
                }
            } catch (IOException failure) {
                System.err.println("steam_appid.txt nicht angelegt: " + failure.getMessage());
            }
        }

        SteamPlatform steam = new SteamPlatform(library, appId, false);
        String problem = steam.init();

        if (problem != null) {
            System.err.println("Steam nicht verfuegbar (" + problem + "), spiele ohne Steam weiter");
            library.free();
            return null;
        }

        System.out.println("Steam verbunden: " + steam.user());
        return steam;
    }

    private static Path locate() {
        String forced = System.getProperty("agej.steam.bibliothek");

        if (forced != null) {
            Path path = Paths.get(forced);
            return Files.isRegularFile(path) ? path : null;
        }

        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String name = os.contains("win") ? "steam_api64.dll" : os.contains("mac") ? "libsteam_api.dylib" : "libsteam_api.so";

        for (Path candidate : new Path[] { Paths.get(name), Paths.get("steam", name), Paths.get("lib", name) }) {
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private String init() {
        Ffi.Function initFlat = Ffi.find(library, Ffi.INT, "SteamAPI_InitFlat", Ffi.POINTER);

        if (initFlat != null) {
            MemoryUtil.memSet(scratch, 0);
            int result = (int) initFlat.call(MemoryUtil.memAddress(scratch));

            if (result != 0) {
                String reason = MemoryUtil.memUTF8(MemoryUtil.memAddress(scratch));
                return reason.isBlank() ? "Fehler " + result : reason;
            }
        } else {
            Ffi.Function old = Ffi.find(library, Ffi.BOOL, "SteamAPI_Init");

            if (old == null) {
                return "SteamAPI_Init fehlt";
            }
            if (!old.yes()) {
                return "Steam laeuft nicht oder App-ID unbekannt";
            }
        }

        stats = accessor("SteamAPI_SteamUserStats_v013", "SteamAPI_SteamUserStats_v012", "SteamAPI_SteamUserStats_v011");
        storage = accessor("SteamAPI_SteamRemoteStorage_v016", "SteamAPI_SteamRemoteStorage_v014");
        ugc = accessor("SteamAPI_SteamUGC_v021", "SteamAPI_SteamUGC_v020", "SteamAPI_SteamUGC_v018", "SteamAPI_SteamUGC_v017",
                "SteamAPI_SteamUGC_v016");
        friends = accessor("SteamAPI_SteamFriends_v017", "SteamAPI_SteamFriends_v015");
        user = accessor("SteamAPI_SteamUser_v023", "SteamAPI_SteamUser_v021", "SteamAPI_SteamUser_v020");
        utils = accessor("SteamAPI_SteamUtils_v010", "SteamAPI_SteamUtils_v009");
        apps = accessor("SteamAPI_SteamApps_v008");

        achievements = new Stats();
        cloud = new RemoteStorage();
        workshop = new Items();
        return null;
    }

    private long accessor(String... names) {
        Ffi.Function found = Ffi.first(library, Ffi.POINTER, names);
        return found == null ? 0L : found.call();
    }

    private Ffi.Function method(String name, FFIType result, FFIType... arguments) {
        Ffi.Function known = calls.get(name);

        if (known == null && !calls.containsKey(name)) {
            known = Ffi.find(library, result, name, arguments);
            calls.put(name, known);
        }
        return known;
    }

    private long invoke(long self, String name, FFIType result, FFIType[] types,
                        long... args) {
        if (self == 0L || closed) {
            return 0L;
        }

        Ffi.Function function = method(name, result, types);

        if (function == null) {
            return 0L;
        }

        long[] all = new long[args.length + 1];
        all[0] = self;
        System.arraycopy(args, 0, all, 1, args.length);
        return function.call(all);
    }

    private static FFIType[] types(FFIType... list) {
        return list;
    }

    @Override
    public boolean ownPopups() {
        return true;
    }

    @Override
    public boolean restarting() {
        return restart;
    }

    @Override
    public String name() {
        return "Steam";
    }

    @Override
    public String user() {
        return Ffi.read(invoke(friends, "SteamAPI_ISteamFriends_GetPersonaName", Ffi.POINTER, types(Ffi.POINTER)));
    }

    @Override
    public String userId() {
        return "steam:" + Long.toUnsignedString(invoke(user, "SteamAPI_ISteamUser_GetSteamID", Ffi.ULONG, types(Ffi.POINTER)));
    }

    @Override
    public String language() {
        String steam = Ffi.read(invoke(apps, "SteamAPI_ISteamApps_GetCurrentGameLanguage", Ffi.POINTER, types(Ffi.POINTER)));

        return switch (steam) {
            case "german" -> "de";
            case "english" -> "en";
            case "french" -> "fr";
            case "spanish" -> "es";
            case "italian" -> "it";
            case "polish" -> "pl";
            case "russian" -> "ru";
            default -> steam.isEmpty() ? Locale.getDefault().getLanguage() : steam;
        };
    }

    @Override
    public boolean steamDeck() {
        return super.steamDeck() || invoke(utils, "SteamAPI_ISteamUtils_IsSteamRunningOnSteamDeck", Ffi.BOOL, types(Ffi.POINTER)) != 0L;
    }

    public int appId() {
        return appId;
    }

    @Override
    public Achievements achievements() {
        return achievements;
    }

    @Override
    public Cloud cloud() {
        return cloud;
    }

    @Override
    public Workshop workshop() {
        return workshop;
    }

    @Override
    public void update(float dt) {
        if (closed || restart) {
            return;
        }

        Ffi.Function run = method("SteamAPI_RunCallbacks", Ffi.VOID);

        if (run != null) {
            run.call();
        }
        achievements.tick(dt);
        workshop.tick();
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }

        if (!restart && achievements != null) {
            achievements.store();
        }

        Ffi.Function shutdown = method("SteamAPI_Shutdown", Ffi.VOID);

        if (shutdown != null && !restart) {
            shutdown.call();
        }
        closed = true;
    }

    private boolean text(long self, String name, String value) {
        long pointer = Ffi.text(value);

        try {
            return invoke(self, name, Ffi.BOOL, types(Ffi.POINTER, Ffi.POINTER), pointer) != 0L;
        } finally {
            Ffi.free(pointer);
        }
    }

    final class Stats implements Achievements {
        private final Map<String, Integer> pendingUnlocks = new LinkedHashMap<>();
        private final List<Consumer<String>> listeners = new ArrayList<>();
        private final Map<String, Float> pendingStats = new LinkedHashMap<>();
        private boolean dirty;
        private float timer;
        private float retry;

        Stats() {
            invoke(stats, "SteamAPI_ISteamUserStats_RequestCurrentStats", Ffi.BOOL, types(Ffi.POINTER));
        }

        @Override
        public boolean unlock(String id) {
            if (unlocked(id)) {
                return false;
            }

            if (text(stats, "SteamAPI_ISteamUserStats_SetAchievement", id)) {
                dirty = true;
            } else {
                pendingUnlocks.put(id, 1);
            }

            for (Consumer<String> listener : listeners) {
                listener.accept(id);
            }
            return true;
        }

        @Override
        public boolean unlocked(String id) {
            long name = Ffi.text(id);
            long flag = MemoryUtil.nmemCalloc(1, 8);

            try {
                boolean ok = invoke(stats, "SteamAPI_ISteamUserStats_GetAchievement", Ffi.BOOL,
                        types(Ffi.POINTER, Ffi.POINTER, Ffi.POINTER), name, flag) != 0L;
                return ok && MemoryUtil.memGetByte(flag) != 0 || pendingUnlocks.containsKey(id);
            } finally {
                Ffi.free(name);
                Ffi.free(flag);
            }
        }

        @Override
        public void clear(String id) {
            pendingUnlocks.remove(id);

            if (text(stats, "SteamAPI_ISteamUserStats_ClearAchievement", id)) {
                dirty = true;
            }
        }

        @Override
        public void progress(String id, int current, int max) {
            long name = Ffi.text(id);

            try {
                invoke(stats, "SteamAPI_ISteamUserStats_IndicateAchievementProgress", Ffi.BOOL,
                        types(Ffi.POINTER, Ffi.POINTER, Ffi.UINT, Ffi.UINT), name, current, max);
            } finally {
                Ffi.free(name);
            }
        }

        @Override
        public void stat(String name, int value) {
            long text = Ffi.text(name);

            try {
                if (invoke(stats, "SteamAPI_ISteamUserStats_SetStatInt32", Ffi.BOOL, types(Ffi.POINTER, Ffi.POINTER, Ffi.INT),
                        text, value) != 0L) {
                    dirty = true;
                    pendingStats.remove(name);
                } else {
                    pendingStats.put(name, (float) value);
                }
            } finally {
                Ffi.free(text);
            }
        }

        @Override
        public void stat(String name, float value) {
            long text = Ffi.text(name);

            try {
                if (invoke(stats, "SteamAPI_ISteamUserStats_SetStatFloat", Ffi.BOOL, types(Ffi.POINTER, Ffi.POINTER, Ffi.FLOAT),
                        text, Float.floatToRawIntBits(value)) != 0L) {
                    dirty = true;
                }
            } finally {
                Ffi.free(text);
            }
        }

        @Override
        public int statInt(String name) {
            if (pendingStats.containsKey(name)) {
                return Math.round(pendingStats.get(name));
            }

            long text = Ffi.text(name);
            long value = MemoryUtil.nmemCalloc(1, 8);

            try {
                invoke(stats, "SteamAPI_ISteamUserStats_GetStatInt32", Ffi.BOOL, types(Ffi.POINTER, Ffi.POINTER, Ffi.POINTER), text, value);
                return MemoryUtil.memGetInt(value);
            } finally {
                Ffi.free(text);
                Ffi.free(value);
            }
        }

        @Override
        public float statFloat(String name) {
            long text = Ffi.text(name);
            long value = MemoryUtil.nmemCalloc(1, 8);

            try {
                invoke(stats, "SteamAPI_ISteamUserStats_GetStatFloat", Ffi.BOOL, types(Ffi.POINTER, Ffi.POINTER, Ffi.POINTER), text, value);
                return MemoryUtil.memGetFloat(value);
            } finally {
                Ffi.free(text);
                Ffi.free(value);
            }
        }

        @Override
        public void store() {
            if (dirty && invoke(stats, "SteamAPI_ISteamUserStats_StoreStats", Ffi.BOOL, types(Ffi.POINTER)) != 0L) {
                dirty = false;
            }
        }

        @Override
        public List<String> all() {
            return new ArrayList<>();
        }

        @Override
        public void onUnlock(Consumer<String> listener) {
            listeners.add(listener);
        }

        void tick(float dt) {
            timer += dt;
            retry += dt;

            if (retry > 1.0f && (!pendingUnlocks.isEmpty() || !pendingStats.isEmpty())) {
                retry = 0.0f;

                for (String id : new ArrayList<>(pendingUnlocks.keySet())) {
                    if (text(stats, "SteamAPI_ISteamUserStats_SetAchievement", id)) {
                        pendingUnlocks.remove(id);
                        dirty = true;
                    }
                }
                for (Map.Entry<String, Float> entry : new ArrayList<>(pendingStats.entrySet())) {
                    stat(entry.getKey(), Math.round(entry.getValue()));
                }
            }
            if (dirty && timer > 1.0f) {
                timer = 0.0f;
                store();
            }
        }
    }

    final class RemoteStorage implements Cloud {
        @Override
        public boolean enabled() {
            return invoke(storage, "SteamAPI_ISteamRemoteStorage_IsCloudEnabledForAccount", Ffi.BOOL, types(Ffi.POINTER)) != 0L
                    && invoke(storage, "SteamAPI_ISteamRemoteStorage_IsCloudEnabledForApp", Ffi.BOOL, types(Ffi.POINTER)) != 0L;
        }

        @Override
        public boolean write(String name, byte[] data) {
            long file = Ffi.text(name);
            ByteBuffer bytes = MemoryUtil.memAlloc(Math.max(1, data.length));

            try {
                bytes.put(data).flip();
                return invoke(storage, "SteamAPI_ISteamRemoteStorage_FileWrite", Ffi.BOOL,
                        types(Ffi.POINTER, Ffi.POINTER, Ffi.POINTER, Ffi.INT), file, MemoryUtil.memAddress(bytes), data.length) != 0L;
            } finally {
                Ffi.free(file);
                MemoryUtil.memFree(bytes);
            }
        }

        @Override
        public byte[] read(String name) {
            long file = Ffi.text(name);

            try {
                int size = (int) invoke(storage, "SteamAPI_ISteamRemoteStorage_GetFileSize", Ffi.INT, types(Ffi.POINTER, Ffi.POINTER), file);

                if (size <= 0) {
                    return exists(name) ? new byte[0] : null;
                }

                ByteBuffer bytes = MemoryUtil.memAlloc(size);

                try {
                    int read = (int) invoke(storage, "SteamAPI_ISteamRemoteStorage_FileRead", Ffi.INT,
                            types(Ffi.POINTER, Ffi.POINTER, Ffi.POINTER, Ffi.INT), file, MemoryUtil.memAddress(bytes), size);
                    byte[] out = new byte[Math.max(0, read)];
                    bytes.get(out);
                    return out;
                } finally {
                    MemoryUtil.memFree(bytes);
                }
            } finally {
                Ffi.free(file);
            }
        }

        @Override
        public boolean exists(String name) {
            return text(storage, "SteamAPI_ISteamRemoteStorage_FileExists", name);
        }

        @Override
        public boolean delete(String name) {
            return text(storage, "SteamAPI_ISteamRemoteStorage_FileDelete", name);
        }

        @Override
        public long modified(String name) {
            long file = Ffi.text(name);

            try {
                return invoke(storage, "SteamAPI_ISteamRemoteStorage_GetFileTimestamp", Ffi.LONG, types(Ffi.POINTER, Ffi.POINTER), file);
            } finally {
                Ffi.free(file);
            }
        }

        @Override
        public List<String> files() {
            List<String> names = new ArrayList<>();
            int count = (int) invoke(storage, "SteamAPI_ISteamRemoteStorage_GetFileCount", Ffi.INT, types(Ffi.POINTER));
            long size = MemoryUtil.nmemCalloc(1, 8);

            try {
                for (int i = 0; i < count; i++) {
                    names.add(Ffi.read(invoke(storage, "SteamAPI_ISteamRemoteStorage_GetFileNameAndSize", Ffi.POINTER,
                            types(Ffi.POINTER, Ffi.INT, Ffi.POINTER), i, size)));
                }
            } finally {
                Ffi.free(size);
            }
            return names;
        }
    }

    final class Items implements Workshop {
        private final List<Job> jobs = new ArrayList<>();

        private final class Job {
            final Publish what;
            final Upload upload = new Upload();
            long call;
            long handle;

            Job(Publish what) {
                this.what = what;
            }
        }

        @Override
        public boolean available() {
            return ugc != 0L;
        }

        @Override
        public List<Item> installed() {
            List<Item> items = new ArrayList<>();
            int count = (int) invoke(ugc, "SteamAPI_ISteamUGC_GetNumSubscribedItems", Ffi.UINT, types(Ffi.POINTER, Ffi.BOOL), 0);

            if (count <= 0) {
                return items;
            }

            long ids = MemoryUtil.nmemCalloc(count, 8);
            long size = MemoryUtil.nmemCalloc(1, 8);
            long stamp = MemoryUtil.nmemCalloc(1, 8);
            long folder = MemoryUtil.nmemCalloc(1, 1024);

            try {
                int got = (int) invoke(ugc, "SteamAPI_ISteamUGC_GetSubscribedItems", Ffi.UINT,
                        types(Ffi.POINTER, Ffi.POINTER, Ffi.UINT, Ffi.BOOL), ids, count, 0);

                for (int i = 0; i < got; i++) {
                    long id = MemoryUtil.memGetLong(ids + i * 8L);
                    long state = invoke(ugc, "SteamAPI_ISteamUGC_GetItemState", Ffi.UINT, types(Ffi.POINTER, Ffi.ULONG), id);

                    if ((state & INSTALLED) == 0) {
                        invoke(ugc, "SteamAPI_ISteamUGC_DownloadItem", Ffi.BOOL, types(Ffi.POINTER, Ffi.ULONG, Ffi.BOOL), id, 0);
                        continue;
                    }

                    boolean ok = invoke(ugc, "SteamAPI_ISteamUGC_GetItemInstallInfo", Ffi.BOOL,
                            types(Ffi.POINTER, Ffi.ULONG, Ffi.POINTER, Ffi.POINTER, Ffi.UINT, Ffi.POINTER),
                            id, size, folder, 1024, stamp) != 0L;

                    if (ok) {
                        Path path = Paths.get(MemoryUtil.memUTF8(folder));
                        items.add(new Item(id, title(path, id), path, MemoryUtil.memGetInt(stamp) & 0xFFFFFFFFL));
                    }
                }
            } finally {
                Ffi.free(ids);
                Ffi.free(size);
                Ffi.free(stamp);
                Ffi.free(folder);
            }
            return items;
        }

        private String title(Path folder, long id) {
            Path about = folder.resolve("mod.txt");

            try {
                if (Files.isRegularFile(about)) {
                    String first = Files.readAllLines(about, StandardCharsets.UTF_8).stream().findFirst().orElse("");
                    return first.isBlank() ? "Workshop " + id : first.trim();
                }
            } catch (IOException unreadable) {
                return "Workshop " + id;
            }
            return "Workshop " + id;
        }

        @Override
        public Upload publish(Publish what) {
            Job job = new Job(what);

            if (what.id != 0L) {
                job.upload.id = what.id;
                submit(job);
            } else {
                job.call = invoke(ugc, "SteamAPI_ISteamUGC_CreateItem", Ffi.ULONG, types(Ffi.POINTER, Ffi.UINT, Ffi.INT), appId, 0);
                job.upload.state = job.call == 0L ? Upload.State.FAILED : Upload.State.CREATING;
                job.upload.message = job.call == 0L ? "Workshop nicht erreichbar" : "lege Eintrag an ...";
            }

            if (!job.upload.finished()) {
                jobs.add(job);
            }
            return job.upload;
        }

        void tick() {
            for (Job job : new ArrayList<>(jobs)) {
                if (job.upload.state == Upload.State.CREATING) {
                    ByteBuffer result = result(job.call, CREATE_ITEM_RESULT, windows ? 24 : 16);

                    if (result == null) {
                        continue;
                    }

                    int code = result.getInt(0);
                    job.upload.id = result.getLong(windows ? 8 : 4);
                    job.upload.agreementNeeded = result.get(windows ? 16 : 12) != 0;

                    if (code != 1) {
                        failed(job, "Anlegen fehlgeschlagen (Steam-Fehler " + code + ")");
                        continue;
                    }
                    submit(job);
                } else if (job.upload.state == Upload.State.UPLOADING) {
                    long processed = MemoryUtil.nmemCalloc(2, 8);

                    try {
                        invoke(ugc, "SteamAPI_ISteamUGC_GetItemUpdateProgress", Ffi.INT,
                                types(Ffi.POINTER, Ffi.ULONG, Ffi.POINTER, Ffi.POINTER), job.handle, processed, processed + 8);
                        long total = MemoryUtil.memGetLong(processed + 8);

                        if (total > 0) {
                            job.upload.progress = MemoryUtil.memGetLong(processed) / (float) total;
                        }
                    } finally {
                        Ffi.free(processed);
                    }

                    ByteBuffer result = result(job.call, SUBMIT_ITEM_RESULT, 16);

                    if (result == null) {
                        continue;
                    }

                    int code = result.getInt(0);
                    job.upload.agreementNeeded |= result.get(4) != 0;

                    if (code != 1) {
                        failed(job, "Hochladen fehlgeschlagen (Steam-Fehler " + code + ")");
                        continue;
                    }

                    job.upload.progress = 1.0f;
                    job.upload.state = Upload.State.DONE;
                    job.upload.message = job.upload.agreementNeeded
                            ? "hochgeladen - bitte die Workshop-Vereinbarung auf Steam annehmen" : "hochgeladen";
                    jobs.remove(job);
                }
            }
        }

        private void submit(Job job) {
            Publish what = job.what;
            long handle = invoke(ugc, "SteamAPI_ISteamUGC_StartItemUpdate", Ffi.ULONG, types(Ffi.POINTER, Ffi.UINT, Ffi.ULONG),
                    appId, job.upload.id);

            if (handle == 0L) {
                failed(job, "Aktualisierung nicht moeglich");
                return;
            }

            job.handle = handle;
            set(handle, "SteamAPI_ISteamUGC_SetItemTitle", what.title);
            set(handle, "SteamAPI_ISteamUGC_SetItemDescription", what.description);
            set(handle, "SteamAPI_ISteamUGC_SetItemContent", what.folder.toAbsolutePath().toString());

            if (what.preview != null) {
                set(handle, "SteamAPI_ISteamUGC_SetItemPreview", what.preview.toAbsolutePath().toString());
            }

            invoke(ugc, "SteamAPI_ISteamUGC_SetItemVisibility", Ffi.BOOL, types(Ffi.POINTER, Ffi.ULONG, Ffi.INT), handle, what.visibility);
            tags(handle, what.tags);

            long note = Ffi.text(what.note);

            try {
                job.call = invoke(ugc, "SteamAPI_ISteamUGC_SubmitItemUpdate", Ffi.ULONG, types(Ffi.POINTER, Ffi.ULONG, Ffi.POINTER), handle, note);
            } finally {
                Ffi.free(note);
            }

            job.upload.state = job.call == 0L ? Upload.State.FAILED : Upload.State.UPLOADING;
            job.upload.message = job.call == 0L ? "Hochladen nicht gestartet" : "lade hoch ...";
        }

        private void set(long handle, String name, String value) {
            long text = Ffi.text(value);

            try {
                invoke(ugc, name, Ffi.BOOL, types(Ffi.POINTER, Ffi.ULONG, Ffi.POINTER), handle, text);
            } finally {
                Ffi.free(text);
            }
        }

        private void tags(long handle, List<String> tags) {
            if (tags == null || tags.isEmpty()) {
                return;
            }

            long[] texts = new long[tags.size()];
            long array = MemoryUtil.nmemCalloc(tags.size(), 8);
            long holder = MemoryUtil.nmemCalloc(1, 16);

            try {
                for (int i = 0; i < texts.length; i++) {
                    texts[i] = Ffi.text(tags.get(i));
                    MemoryUtil.memPutAddress(array + i * 8L, texts[i]);
                }
                MemoryUtil.memPutAddress(holder, array);
                MemoryUtil.memPutInt(holder + 8, texts.length);
                invoke(ugc, "SteamAPI_ISteamUGC_SetItemTags", Ffi.BOOL, types(Ffi.POINTER, Ffi.ULONG, Ffi.POINTER, Ffi.BOOL),
                        handle, holder, 0);
            } finally {
                for (long text : texts) {
                    Ffi.free(text);
                }
                Ffi.free(array);
                Ffi.free(holder);
            }
        }

        private void failed(Job job, String message) {
            job.upload.state = Upload.State.FAILED;
            job.upload.message = message;
            jobs.remove(job);
        }

        private ByteBuffer result(long call, int expected, int size) {
            long failed = MemoryUtil.nmemCalloc(1, 8);

            try {
                if (invoke(utils, "SteamAPI_ISteamUtils_IsAPICallCompleted", Ffi.BOOL, types(Ffi.POINTER, Ffi.ULONG, Ffi.POINTER),
                        call, failed) == 0L) {
                    return null;
                }

                MemoryUtil.memSet(scratch, 0);
                boolean ok = invoke(utils, "SteamAPI_ISteamUtils_GetAPICallResult", Ffi.BOOL,
                        types(Ffi.POINTER, Ffi.ULONG, Ffi.POINTER, Ffi.INT, Ffi.INT, Ffi.POINTER),
                        call, MemoryUtil.memAddress(scratch), size, expected, failed) != 0L;

                if (!ok || MemoryUtil.memGetByte(failed) != 0) {
                    scratch.putInt(0, 2);
                }
                return scratch;
            } finally {
                Ffi.free(failed);
            }
        }
    }
}
