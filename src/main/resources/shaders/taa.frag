#version 330 core
in vec2 vUV;

uniform sampler2D uCurrent;
uniform sampler2D uHistory;
uniform sampler2D uDepth;
uniform sampler2D uVelocity;
uniform mat4  uReproject;
uniform vec2  uTexel;
uniform int   uMotion;
uniform int   uReset;

out vec4 FragColor;

vec3 toYCoCg(vec3 c) {
    return vec3(0.25 * c.r + 0.5 * c.g + 0.25 * c.b, 0.5 * c.r - 0.5 * c.b, -0.25 * c.r + 0.5 * c.g - 0.25 * c.b);
}

vec3 fromYCoCg(vec3 c) {
    return vec3(c.x + c.y - c.z, c.x + c.z, c.x - c.y - c.z);
}

vec3 tame(vec3 c) {
    return c / (1.0 + max(c.r, max(c.g, c.b)));
}

vec3 untame(vec3 c) {
    return c / max(1.0 - max(c.r, max(c.g, c.b)), 0.0001);
}

vec3 load(vec2 uv) {
    return toYCoCg(tame(max(texture(uCurrent, uv).rgb, vec3(0.0))));
}

vec3 history(vec2 uv) {
    vec2 size = 1.0 / uTexel;
    vec2 centre = floor(uv * size - 0.5) + 0.5;
    vec2 f = uv * size - centre;

    vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
    vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
    vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
    vec2 w3 = f * f * (-0.5 + 0.5 * f);

    vec2 w12 = w1 + w2;
    vec2 t12 = (centre + w2 / w12) * uTexel;
    vec2 t0 = (centre - 1.0) * uTexel;
    vec2 t3 = (centre + 2.0) * uTexel;

    vec3 sum = texture(uHistory, vec2(t12.x, t0.y)).rgb * (w12.x * w0.y)
             + texture(uHistory, vec2(t0.x, t12.y)).rgb * (w0.x * w12.y)
             + texture(uHistory, t12).rgb * (w12.x * w12.y)
             + texture(uHistory, vec2(t3.x, t12.y)).rgb * (w3.x * w12.y)
             + texture(uHistory, vec2(t12.x, t3.y)).rgb * (w12.x * w3.y);
    float weight = w12.x * w0.y + w0.x * w12.y + w12.x * w12.y + w3.x * w12.y + w12.x * w3.y;

    return max(sum / weight, vec3(0.0));
}

void main() {
    vec3 centre = load(vUV);
    vec3 sum = vec3(0.0);
    vec3 squares = vec3(0.0);
    float nearest = 1.0;
    vec2 nearestUV = vUV;

    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 uv = vUV + vec2(x, y) * uTexel;
            vec3 c = (x == 0 && y == 0) ? centre : load(uv);
            float depth = texture(uDepth, uv).r;

            sum += c;
            squares += c * c;

            if (depth < nearest) {
                nearest = depth;
                nearestUV = uv;
            }
        }
    }

    vec2 motion = uMotion == 1 ? texture(uVelocity, nearestUV).rg : vec2(1000.0);

    if (motion.x > 100.0) {
        vec4 before = uReproject * vec4(nearestUV * 2.0 - 1.0, nearest * 2.0 - 1.0, 1.0);
        motion = nearestUV - (before.xy / before.w * 0.5 + 0.5);
    }

    vec2 previous = vUV - motion;

    if (uReset == 1 || any(lessThan(previous, vec2(0.0))) || any(greaterThan(previous, vec2(1.0)))) {
        FragColor = vec4(untame(fromYCoCg(centre)), 1.0);
        return;
    }

    vec3 mean = sum / 9.0;
    vec3 sigma = sqrt(abs(squares / 9.0 - mean * mean));
    vec3 low = min(mean - sigma * 1.25, centre);
    vec3 high = max(mean + sigma * 1.25, centre);

    vec3 past = toYCoCg(tame(history(previous)));
    vec3 middle = 0.5 * (high + low);
    vec3 extent = 0.5 * (high - low) + 0.0001;
    vec3 offset = past - middle;
    vec3 reach = abs(offset / extent);
    float outside = max(reach.x, max(reach.y, reach.z));

    if (outside > 1.0) {
        past = middle + offset / outside;
    }

    float speed = length(motion / uTexel);
    float fresh = mix(0.08, 0.25, clamp(speed / 16.0, 0.0, 1.0));
    vec3 result = untame(fromYCoCg(mix(past, centre, fresh)));

    if (any(isnan(result)) || any(isinf(result))) {
        result = untame(fromYCoCg(centre));
    }

    FragColor = vec4(result, 1.0);
}
