package com.example.engine.anim;

import java.util.ArrayList;
import java.util.List;

public class Clip {
    public final String name;
    public boolean loop = true;
    public float speed = 1.0f;

    private final List<BoneTrack> tracks = new ArrayList<>();
    private float time;

    public Clip(String name) {
        this.name = name;
    }

    public BoneTrack track(String bone) {
        for (BoneTrack found : tracks) {
            if (found.bone.equals(bone)) {
                return found;
            }
        }

        BoneTrack track = new BoneTrack(bone);
        tracks.add(track);
        return track;
    }

    public float length() {
        float longest = 0.0f;

        for (BoneTrack track : tracks) {
            longest = Math.max(longest, track.length());
        }
        return longest;
    }

    public float time() {
        return time;
    }

    public Clip rewind() {
        time = 0.0f;
        return this;
    }

    public void update(Skeleton skeleton, float dt) {
        time += dt * speed;

        float total = length();

        if (total > 0.0f) {
            time = loop ? time % total : Math.min(time, total);
        }

        for (BoneTrack track : tracks) {
            Bone bone = skeleton.find(track.bone);

            if (bone != null) {
                bone.rotation = track.at(time);
            }
        }
    }
}
