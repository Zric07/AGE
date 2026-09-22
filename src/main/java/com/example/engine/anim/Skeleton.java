package com.example.engine.anim;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Matrix;
import com.example.engine.scene.Skin;

public class Skeleton implements Skin {
    public static final int MAX_BONES = 32;

    private final List<Bone> bones = new ArrayList<>();
    private final Matrix[] world = new Matrix[MAX_BONES];
    private final float[] palette = new float[MAX_BONES * 16];

    public Bone add(String name, int parent) {
        if (bones.size() >= MAX_BONES) {
            throw new IllegalStateException("Ein Skelett fasst hoechstens " + MAX_BONES + " Knochen.");
        }
        if (parent >= bones.size()) {
            throw new IllegalArgumentException("Der Elternknochen muss vorher angelegt sein.");
        }

        Bone bone = new Bone(name, parent);
        bones.add(bone);
        return bone;
    }

    public int count() {
        return bones.size();
    }

    public Bone get(int index) {
        return bones.get(index);
    }

    public Bone find(String name) {
        for (Bone bone : bones) {
            if (bone.name.equals(name)) {
                return bone;
            }
        }
        return null;
    }

    public void bindPose() {
        pose();

        for (int i = 0; i < bones.size(); i++) {
            bones.get(i).inverseBind = Matrix.inverse(world[i]);
        }
    }

    public void pose() {
        for (int i = 0; i < bones.size(); i++) {
            Bone bone = bones.get(i);
            Matrix local = bone.local();

            world[i] = bone.parent < 0 ? local : world[bone.parent].multiply(local);
        }
    }

    public Matrix worldOf(int index) {
        return world[index];
    }

    @Override
    public int bones() {
        return bones.size();
    }

    @Override
    public long version() {
        return -1L;
    }

    @Override
    public float[] palette() {
        pose();

        for (int i = 0; i < bones.size(); i++) {
            Matrix skin = world[i].multiply(bones.get(i).inverseBind);
            System.arraycopy(skin.m, 0, palette, i * 16, 16);
        }

        return palette;
    }
}
