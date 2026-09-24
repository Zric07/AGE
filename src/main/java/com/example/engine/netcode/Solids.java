package com.example.engine.netcode;

public interface Solids {
    Solids NONE = new Solids() {
        public float floor(float x, float y, float z, float reach) {
            return y + reach >= 0.0f ? 0.0f : Float.NaN;
        }

        public void push(float[] position, float radius, float height) {
        }

        public float ray(float ox, float oy, float oz, float dx, float dy, float dz, float range) {
            return -1.0f;
        }
    };

    float floor(float x, float y, float z, float reach);

    void push(float[] position, float radius, float height);

    float ray(float ox, float oy, float oz, float dx, float dy, float dz, float range);
}
