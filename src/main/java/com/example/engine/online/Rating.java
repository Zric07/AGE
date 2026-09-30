package com.example.engine.online;

public final class Rating {
    public static final float START = 1500.0f;
    public static final float START_DEVIATION = 350.0f;
    public static final float MIN_DEVIATION = 40.0f;
    public static final float DRIFT = 35.0f;

    private static final double Q = Math.log(10.0) / 400.0;

    public float value = START;
    public float deviation = START_DEVIATION;

    public Rating() {
    }

    public Rating(float value, float deviation) {
        this.value = value;
        this.deviation = deviation;
    }

    public Rating age(float periods) {
        if (periods > 0.0f) {
            deviation = (float) Math.min(START_DEVIATION, Math.sqrt(deviation * deviation + DRIFT * DRIFT * periods));
        }
        return this;
    }

    public float expected(Rating other) {
        double g = g(Math.sqrt(deviation * deviation + other.deviation * other.deviation));
        return (float) (1.0 / (1.0 + Math.pow(10.0, -g * (value - other.value) / 400.0)));
    }

    public Rating after(Rating opponent, float score) {
        double g = g(opponent.deviation);
        double e = 1.0 / (1.0 + Math.pow(10.0, -g * (value - opponent.value) / 400.0));
        double d2 = 1.0 / (Q * Q * g * g * e * (1.0 - e));
        double inverse = 1.0 / (deviation * deviation) + 1.0 / d2;
        float newValue = (float) (value + Q / inverse * g * (score - e));
        float newDeviation = (float) Math.max(MIN_DEVIATION, Math.sqrt(1.0 / inverse));
        return new Rating(newValue, newDeviation);
    }

    public static Rating team(Rating... members) {
        if (members.length == 0) {
            return new Rating();
        }

        double value = 0.0;
        double spread = 0.0;

        for (Rating member : members) {
            value += member.value;
            spread += member.deviation * member.deviation;
        }
        return new Rating((float) (value / members.length), (float) Math.sqrt(spread / members.length));
    }

    public int shown() {
        return Math.round(value);
    }

    private static double g(double rd) {
        return 1.0 / Math.sqrt(1.0 + 3.0 * Q * Q * rd * rd / (Math.PI * Math.PI));
    }
}
