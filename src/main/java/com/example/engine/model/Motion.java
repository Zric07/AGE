package com.example.engine.model;

import java.util.ArrayList;
import java.util.List;

public abstract class Motion {
    abstract float duration(Animator animator);

    abstract boolean moves(Animator animator);

    static float sync(Animator animator, List<Motion> motions, int[] picked, float[] weights, int count) {
        float moving = 0.0f;
        float frequency = 0.0f;
        float duration = 0.0f;

        for (int k = 0; k < count; k++) {
            Motion motion = motions.get(picked[k]);
            float length = motion.duration(animator);
            duration += length * weights[k];

            if (motion.moves(animator)) {
                moving += weights[k];
                frequency += weights[k] / Math.max(length, 1e-4f);
            }
        }
        return moving > 0.0f ? moving / frequency : duration;
    }

    abstract void evaluate(Animator animator, float before, float now, Pose out);

    public static Motion clip(String name) {
        return new Clip(name, 1.0f);
    }

    public static Motion clip(String name, float speed) {
        return new Clip(name, speed);
    }

    public static Line line(String parameter) {
        return new Line(parameter);
    }

    public static Plane plane(String parameterX, String parameterY) {
        return new Plane(parameterX, parameterY);
    }

    static final class Clip extends Motion {
        final String name;
        final float speed;
        private Model.Motion found;
        private Model owner;

        Clip(String name, float speed) {
            this.name = name;
            this.speed = speed <= 0.0f ? 1.0f : speed;
        }

        Model.Motion motion(Animator animator) {
            if (owner != animator.model) {
                owner = animator.model;
                travel = -1.0f;
                found = owner.motions.get(name);

                if (found == null) {
                    System.err.println("Animation '" + name + "' gibt es nicht in " + owner.source + " - vorhanden: "
                            + owner.animations());
                }
            }
            return found;
        }

        @Override
        float duration(Animator animator) {
            Model.Motion motion = motion(animator);
            return motion == null || motion.duration <= 0.0f ? 1.0f : motion.duration / speed;
        }

        private float travel = -1.0f;

        @Override
        boolean moves(Animator animator) {
            Model.Motion motion = motion(animator);

            if (motion == null) {
                return false;
            }
            if (travel < 0.0f) {
                travel = animator.travel(motion);
            }
            return travel > 0.01f;
        }

        @Override
        void evaluate(Animator animator, float before, float now, Pose out) {
            Model.Motion motion = motion(animator);

            if (motion == null) {
                return;
            }
            float length = motion.duration;
            Motions.sample(motion, now * length, out);
            animator.extractRoot(motion, before * length, now * length, out);
        }
    }

    public static final class Line extends Motion {
        final String parameter;
        final List<Float> points = new ArrayList<>();
        final List<Motion> motions = new ArrayList<>();
        private final float[] weights = new float[2];
        private final int[] picked = new int[2];
        private Pose scratch;

        Line(String parameter) {
            this.parameter = parameter;
        }

        public Line add(float value, Motion motion) {
            int at = 0;

            while (at < points.size() && points.get(at) < value) {
                at++;
            }
            points.add(at, value);
            motions.add(at, motion);
            return this;
        }

        public Line add(float value, String clip) {
            return add(value, clip(clip));
        }

        private int pick(Animator animator) {
            float x = animator.get(parameter);
            int n = points.size();

            if (n == 1 || x <= points.get(0)) {
                picked[0] = 0;
                weights[0] = 1.0f;
                return 1;
            }
            if (x >= points.get(n - 1)) {
                picked[0] = n - 1;
                weights[0] = 1.0f;
                return 1;
            }
            int i = 0;

            while (points.get(i + 1) < x) {
                i++;
            }
            float t = (x - points.get(i)) / Math.max(points.get(i + 1) - points.get(i), 1e-6f);
            picked[0] = i;
            picked[1] = i + 1;
            weights[0] = 1.0f - t;
            weights[1] = t;
            return 2;
        }

        @Override
        float duration(Animator animator) {
            if (points.isEmpty()) {
                return 1.0f;
            }
            return sync(animator, motions, picked, weights, pick(animator));
        }

        @Override
        boolean moves(Animator animator) {
            for (Motion motion : motions) {
                if (motion.moves(animator)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        void evaluate(Animator animator, float before, float now, Pose out) {
            if (points.isEmpty()) {
                return;
            }
            int n = pick(animator);
            motions.get(picked[0]).evaluate(animator, before, now, out);

            if (n == 2 && weights[1] > 0.0f) {
                if (scratch == null) {
                    scratch = animator.pose();
                }
                scratch.copy(out);
                motions.get(picked[1]).evaluate(animator, before, now, scratch);
                Pose.mix(out, scratch, weights[1], out, null);
            }
        }
    }

    public static final class Plane extends Motion {
        final String parameterX;
        final String parameterY;
        final List<float[]> points = new ArrayList<>();
        final List<Motion> motions = new ArrayList<>();
        private float[] weights = new float[0];
        private Pose scratch;
        private Pose sum;

        Plane(String parameterX, String parameterY) {
            this.parameterX = parameterX;
            this.parameterY = parameterY;
        }

        public Plane add(float x, float y, Motion motion) {
            points.add(new float[] { x, y });
            motions.add(motion);
            return this;
        }

        public Plane add(float x, float y, String clip) {
            return add(x, y, clip(clip));
        }

        float[] weights(float px, float py) {
            int n = points.size();

            if (weights.length != n) {
                weights = new float[n];
            }

            float total = 0.0f;

            for (int i = 0; i < n; i++) {
                float[] pi = points.get(i);
                float w = 1.0f;

                for (int j = 0; j < n; j++) {
                    if (i == j) {
                        continue;
                    }
                    float[] pj = points.get(j);
                    float ex = pj[0] - pi[0];
                    float ey = pj[1] - pi[1];
                    float length = ex * ex + ey * ey;

                    if (length < 1e-9f) {
                        continue;
                    }
                    float h = 1.0f - ((px - pi[0]) * ex + (py - pi[1]) * ey) / length;
                    w = Math.min(w, Math.max(h, 0.0f));
                }
                weights[i] = w;
                total += w;
            }

            for (int i = 0; i < n; i++) {
                weights[i] = total > 0.0f ? weights[i] / total : (i == 0 ? 1.0f : 0.0f);
            }
            return weights;
        }

        @Override
        float duration(Animator animator) {
            float[] w = weights(animator.get(parameterX), animator.get(parameterY));
            int[] all = new int[w.length];

            for (int i = 0; i < all.length; i++) {
                all[i] = i;
            }
            float total = sync(animator, motions, all, w, w.length);
            return total > 0.0f ? total : 1.0f;
        }

        @Override
        boolean moves(Animator animator) {
            for (Motion motion : motions) {
                if (motion.moves(animator)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        void evaluate(Animator animator, float before, float now, Pose out) {
            float[] w = weights(animator.get(parameterX), animator.get(parameterY));

            if (scratch == null) {
                scratch = animator.pose();
                sum = animator.pose();
            }

            float taken = 0.0f;

            for (int i = 0; i < w.length; i++) {
                if (w[i] <= 0.001f) {
                    continue;
                }
                scratch.copy(out);
                motions.get(i).evaluate(animator, before, now, scratch);

                if (taken == 0.0f) {
                    sum.copy(scratch);
                } else {
                    Pose.mix(sum, scratch, w[i] / (taken + w[i]), sum, null);
                }
                taken += w[i];
            }
            if (taken > 0.0f) {
                out.copy(sum);
            }
        }
    }
}
