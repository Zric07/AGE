package com.example.engine.platform;

import java.nio.file.Path;
import java.util.List;

import com.example.engine.assets.Resources;

public interface Workshop {
    final class Item {
        public final long id;
        public final String title;
        public final Path folder;
        public final long updated;

        public Item(long id, String title, Path folder, long updated) {
            this.id = id;
            this.title = title;
            this.folder = folder;
            this.updated = updated;
        }
    }

    final class Upload {
        public enum State { PREPARING, CREATING, UPLOADING, DONE, FAILED }

        public volatile State state = State.PREPARING;
        public volatile long id;
        public volatile float progress;
        public volatile String message = "";
        public volatile boolean agreementNeeded;

        public boolean finished() {
            return state == State.DONE || state == State.FAILED;
        }
    }

    final class Publish {
        public Path folder;
        public String title = "";
        public String description = "";
        public Path preview;
        public List<String> tags = List.of();
        public int visibility;
        public String note = "";
        public long id;
    }

    boolean available();

    List<Item> installed();

    Upload publish(Publish what);

    default int mount() {
        int count = 0;

        for (Item item : installed()) {
            if (item.folder != null && Resources.mount(item.folder)) {
                count++;
            }
        }
        return count;
    }
}
