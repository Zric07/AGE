package com.example.engine.model;

import com.example.engine.math.Quat;

final class Motions {
    private Motions() {
    }

    static void sample(Model.Motion motion, float time, Pose out) {
        for (Model.Channel channel : motion.channels) {
            if (channel.path == Model.WEIGHTS) {
                if (channel.node < out.morphs.length) {
                    float[] target = out.morphs[channel.node];
                    Actor.value(channel, target.length, time, target, 0);
                }
                continue;
            }

            int width = channel.path == Model.ROTATION ? 4 : 3;
            int offset = channel.node * 10 + (channel.path == Model.TRANSLATION ? 0 : channel.path == Model.ROTATION ? 3 : 7);
            Actor.value(channel, width, time, out.joints, offset);

            if (width == 4) {
                Quat.normalize(out.joints, offset);
            }
        }
    }

    static Model.Channel channel(Model.Motion motion, int node, int path) {
        for (Model.Channel channel : motion.channels) {
            if (channel.node == node && channel.path == path) {
                return channel;
            }
        }
        return null;
    }
}
