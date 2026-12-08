// Shared volumetric tornado helpers (Minecraft core shader include)

float t_saturate(float x) { return clamp(x, 0.0, 1.0); }
vec3  t_saturate3(vec3 x) { return clamp(x, 0.0, 1.0); }

mat2 t_rot2(float a) {
    float c = cos(a), s = sin(a);
    return mat2(c, -s, s, c);
}

float t_hash13(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.1, 0.2, 0.3));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float t_valueNoise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = t_hash13(i + vec3(0,0,0));
    float n100 = t_hash13(i + vec3(1,0,0));
    float n010 = t_hash13(i + vec3(0,1,0));
    float n110 = t_hash13(i + vec3(1,1,0));
    float n001 = t_hash13(i + vec3(0,0,1));
    float n101 = t_hash13(i + vec3(1,0,1));
    float n011 = t_hash13(i + vec3(0,1,1));
    float n111 = t_hash13(i + vec3(1,1,1));
    float n00 = mix(n000, n100, f.x);
    float n10 = mix(n010, n110, f.x);
    float n01 = mix(n001, n101, f.x);
    float n11 = mix(n011, n111, f.x);
    return mix(mix(n00, n10, f.y), mix(n01, n11, f.y), f.z);
}

float t_fbm(vec3 p, int octaves) {
    float a = 0.5, s = 0.0, w = 0.0;
    for (int i = 0; i < 5; i++) {
        if (i >= octaves) break;
        s += a * t_valueNoise(p);
        w += a;
        p = p * 2.07 + vec3(17.1, 9.7, 3.3);
        a *= 0.5;
    }
    return s / max(w, 1e-3);
}

vec2 t_hitAABB(vec3 ro, vec3 rd, vec3 bmin, vec3 bmax) {
    vec3 inv = 1.0 / rd;
    vec3 t0 = (bmin - ro) * inv;
    vec3 t1 = (bmax - ro) * inv;
    vec3 tsm = min(t0, t1);
    vec3 tlg = max(t0, t1);
    return vec2(max(max(tsm.x, tsm.y), tsm.z), min(min(tlg.x, tlg.y), tlg.z));
}
