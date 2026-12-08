#version 150

#moj_import <gustline:tornado_lib.glsl>

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 InvProjMat;
uniform vec3 CameraPos;
uniform vec3 TornadoPos;
uniform vec2 ScreenSize;
uniform sampler2D DiffuseDepthSampler;
uniform float TimeSec;
uniform float Life01;
uniform float Age01;
uniform float Height;
uniform float BaseRadius;
uniform float TopRadius;
uniform float Density;
uniform float Opacity;
uniform float Intensity;
uniform float DebrisLoad;
uniform float Darkening;
uniform int Quality;

in vec3 localPos;
in vec3 worldPos;

out vec4 fragColor;

float gHeightScale, gRadiusScale, gDensityScale, gTurbScale;
float gBendScale, gRope, gCondensation, gSpinScale, gLiftScale;
float gH, gUseShadowRays;
vec3 gAgeAlbedo;
vec3 gSunDir, gSunCol, gAmbCol;
float gPhase;

const float uSpinSpeed = 1.35;
const float uLiftSpeed = 2.2;
const float uBend = 2.0;
const float uTurbulence = 1.55;
const vec3 uCondensationColor = vec3(0.58, 0.60, 0.63);
const vec3 uFunnelDark = vec3(0.34, 0.35, 0.37);

void evalLifecycle(float life) {
    float L = t_saturate(life);
    float form = 1.0 - smoothstep(0.10, 0.18, L);
    float inten = smoothstep(0.12, 0.22, L) * (1.0 - smoothstep(0.36, 0.46, L));
    float mature = smoothstep(0.36, 0.48, L) * (1.0 - smoothstep(0.74, 0.84, L));
    float diss = smoothstep(0.76, 0.86, L);

    gHeightScale = mix(0.30, 1.0, smoothstep(0.0, 0.28, L));
    gHeightScale = mix(gHeightScale, 0.55, smoothstep(0.82, 1.0, L));
    gRadiusScale = mix(0.22, 1.0, smoothstep(0.0, 0.42, L));
    gRadiusScale = mix(gRadiusScale, 0.12, smoothstep(0.80, 0.98, L));
    gDensityScale = mix(0.18, 1.05, smoothstep(0.0, 0.45, L));
    gDensityScale = mix(gDensityScale, 0.0, smoothstep(0.86, 1.0, L));
    gTurbScale = mix(0.25, 1.2, smoothstep(0.12, 0.50, L));
    gTurbScale = mix(gTurbScale, 0.55, smoothstep(0.80, 1.0, L));
    gBendScale = mix(0.35, 1.0, smoothstep(0.0, 0.55, L));
    gBendScale = mix(gBendScale, 2.4, smoothstep(0.78, 0.96, L));
    gRope = smoothstep(0.80, 0.95, L);
    gCondensation = t_saturate(form * 0.85 + (1.0 - inten - mature) * 0.15);
    gSpinScale = mix(0.55, 1.25, smoothstep(0.1, 0.5, L)) * mix(1.0, 0.7, diss);
    gLiftScale = mix(0.4, 1.2, smoothstep(0.05, 0.45, L)) * mix(1.0, 0.5, diss);

    float intenMul = mix(0.65, 1.0, t_saturate(Intensity));
    gRadiusScale *= mix(0.85, 1.2, t_saturate(Intensity * 0.5));
    gDensityScale *= intenMul;
    gTurbScale *= mix(0.8, 1.2, t_saturate(Intensity));
    gSpinScale *= mix(0.85, 1.25, t_saturate(Intensity));
    gH = Height * gHeightScale * mix(0.9, 1.15, t_saturate(Intensity * 0.35));
}

vec3 evalAgeAlbedo(float age) {
    vec3 c0 = uCondensationColor;
    vec3 c1 = mix(uCondensationColor, uFunnelDark, 0.55);
    vec3 c2 = mix(uFunnelDark, vec3(0.40, 0.41, 0.43), 0.45);
    vec3 c3 = vec3(0.26, 0.27, 0.29);
    vec3 c4 = vec3(0.16, 0.17, 0.18);
    vec3 col;
    if (age < 0.25) col = mix(c0, c1, age / 0.25);
    else if (age < 0.50) col = mix(c1, c2, (age - 0.25) / 0.25);
    else if (age < 0.75) col = mix(c2, c3, (age - 0.50) / 0.25);
    else col = mix(c3, c4, (age - 0.75) / 0.25);
    col = mix(col, uFunnelDark, t_saturate(DebrisLoad * 0.22) * t_saturate(age + 0.15));
    float dark = t_saturate(Darkening * age * 0.55);
    col = mix(col, col * vec3(0.42, 0.43, 0.45), dark);
    return max(col, vec3(0.08));
}

float funnelRadius(float h01) {
    float baseR = BaseRadius * gRadiusScale;
    float topR = TopRadius * gRadiusScale;
    topR = mix(topR, baseR * 1.8, gRope);
    baseR = mix(baseR, baseR * 0.55, gRope);
    float flare = mix(baseR, topR, h01 * h01);
    float bulge = sin(h01 * 3.14159) * (topR - baseR) * mix(0.10, 0.03, gRope);
    return max(0.04, flare + bulge);
}

vec2 funnelAxisOffset(float y, float t) {
    float h01 = t_saturate(y / max(gH, 1e-3));
    float amp = uBend * gBendScale * (0.2 + 0.8 * h01);
    float whip = 1.0 + gRope * 1.8;
    return amp * vec2(sin(t * 0.31 * whip + y * 0.11), cos(t * 0.27 * whip + y * 0.09 + gRope * 1.7));
}

float turbFast(vec3 helical, float t, int octaves) {
    float turb = uTurbulence * gTurbScale;
    vec3 q = helical;
    q.y -= t * uLiftSpeed * gLiftScale * 0.12;
    float w = t_fbm(q * 0.55 + vec3(0.0, t * 0.05, 0.0), max(octaves - 1, 1));
    q += (w - 0.5) * (2.4 * turb);
    float big = t_fbm(q * 0.72, octaves);
    float billow = 1.0 - abs(big * 2.0 - 1.0);
    float fine = 0.0;
    if (octaves >= 3) {
        fine = t_fbm(helical * 2.35 - vec3(0.0, t * 0.45, 0.0), max(octaves - 2, 1));
    }
    // Large-scale breakup for voids / cloud chunks instead of a smooth fill
    float chunks = t_fbm(helical * 0.28 + vec3(t * 0.03, 0.0, t * 0.02), max(octaves - 1, 1));
    float voids = smoothstep(0.28, 0.62, chunks);
    return t_saturate((billow * 0.42 + big * 0.28 + fine * 0.30) * mix(0.35, 1.15, voids));
}

float envelopeOnly(vec3 p, float t, out float r, out float R, out float h01, out vec2 spun, out float ang, out float spin) {
    r = 0.0; R = 0.0; h01 = 0.0; spun = vec2(0.0); ang = 0.0; spin = 0.0;
    if (p.y < 0.0 || p.y > gH + 0.6) return 0.0;
    vec2 axis = funnelAxisOffset(p.y, t);
    vec2 xz = p.xz - axis;
    h01 = t_saturate(p.y / max(gH, 1e-3));
    R = funnelRadius(h01);
    spin = uSpinSpeed * gSpinScale * (1.35 - 0.55 * h01);
    float a = t * spin + p.y * 0.55;
    spun = t_rot2(a) * xz;
    r = length(spun);
    if (r > R * 1.25) return 0.0;
    float wall = smoothstep(R * 1.08, R * 0.48, r) * smoothstep(R * 0.04, R * 0.32, r);
    float haze = 1.0 - smoothstep(R * 0.72, R * 1.18, r);
    float env = t_saturate(wall * 0.78 + haze * 0.18);
    ang = atan(spun.y, spun.x);
    return env;
}

float sampleDensityFull(vec3 p, float t, int octaves, float env, float r, float R, float h01,
                        float ang, float spin, out float feature) {
    feature = 0.0;
    if (env <= 1e-4) return 0.0;
    vec3 helical = vec3(ang * 1.35 - t * spin * 0.85, p.y * 0.38 - t * uLiftSpeed * gLiftScale * 0.22, r * (2.5 / max(R, 0.15)));
    float n = turbFast(helical, t, octaves);
    feature = n;
    float edge = smoothstep(0.18, 0.58, n);
    float outer = smoothstep(R * 0.48, R * 1.05, r);
    float envN = env * mix(0.22, 1.0, edge);
    envN *= mix(1.0, edge * edge, outer * 0.85);
    // Hollow core + thinner fill so the funnel reads as layered volume, not a solid cone
    float core = smoothstep(R * 0.08, R * 0.34, r);
    float fill = mix(0.07, 0.31, 1.0 - gCondensation) * core;
    float dFunnel = envN * (fill + uTurbulence * gTurbScale * n * 0.85);
    dFunnel *= mix(1.0, t_saturate(n * 1.45) * edge, gRope);
    dFunnel *= Density * gDensityScale * 1.0;
    return max(dFunnel, 0.0);
}

float densityProxy(vec3 p, float t) {
    float r, R, h01, ang, spin; vec2 spun;
    float env = envelopeOnly(p, t, r, R, h01, spun, ang, spin);
    if (env <= 1e-4) return 0.0;
    float n = t_fbm(vec3(ang - t * spin * 0.5, p.y * 0.35, r * 1.5), 1);
    return env * (0.25 + 0.75 * n) * Density * gDensityScale;
}

void qualitySettings(out int marchSteps, out float baseStep, out int noiseOctaves) {
    if (Quality <= 0) { marchSteps = 24; baseStep = 0.70; noiseOctaves = 2; gUseShadowRays = 0.0; }
    else if (Quality == 1) { marchSteps = 40; baseStep = 0.52; noiseOctaves = 3; gUseShadowRays = 0.0; }
    else if (Quality == 2) { marchSteps = 64; baseStep = 0.38; noiseOctaves = 4; gUseShadowRays = 1.0; }
    else { marchSteps = 96; baseStep = 0.28; noiseOctaves = 5; gUseShadowRays = 1.0; }
}

float approxOcclusion(float r, float R, float h01) {
    float into = t_saturate(1.0 - r / max(R, 1e-3));
    return mix(1.0, 0.42, into * 0.85) * mix(0.75, 1.0, h01);
}

float cheapShadowTaps(vec3 p, float t) {
    float s = 1.0;
    vec3 sp = p + gSunDir * 0.4;
    s *= exp(-densityProxy(sp, t) * 0.7);
    sp += gSunDir * 0.7;
    s *= exp(-densityProxy(sp, t) * 0.7);
    return mix(0.32, 1.0, t_saturate(s));
}

float sceneDepthDistance() {
    vec2 uv = gl_FragCoord.xy / max(ScreenSize, vec2(1.0));
    float depth = texture(DiffuseDepthSampler, uv).r;
    // Reconstruct view-space position from depth (camera at origin)
    vec4 clip = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = InvProjMat * clip;
    view.xyz /= max(abs(view.w), 1e-5);
    return length(view.xyz);
}

void main() {
    float t = TimeSec;
    evalLifecycle(Life01);
    gAgeAlbedo = evalAgeAlbedo(t_saturate(Age01));

    int marchSteps; float baseStep; int noiseOctaves;
    qualitySettings(marchSteps, baseStep, noiseOctaves);

    // World-space ray: tornado-local frame is Camera/Tornado world positions
    vec3 ro = CameraPos - TornadoPos;
    vec3 rd = normalize(localPos - ro);

    gSunDir = normalize(vec3(0.45, 0.72, 0.28));
    gSunCol = vec3(0.86, 0.88, 0.92) * 1.05;
    gAmbCol = vec3(0.42, 0.45, 0.50) * 0.85;
    float g = 0.35;
    float cosT = dot(rd, gSunDir);
    gPhase = (1.0 - g * g) / max(pow(1.0 + g * g - 2.0 * g * cosT, 1.5), 1e-3);
    gPhase = mix(0.72, gPhase, 0.42);
    float absorbScale = mix(0.75, 1.15, 1.0 - gCondensation * 0.5) * Opacity;

    float boundR = TopRadius * gRadiusScale + uBend * gBendScale + 1.5;
    vec3 bmin = vec3(-boundR, 0.0, -boundR);
    vec3 bmax = vec3(boundR, gH + 1.5, boundR);
    vec2 hit = t_hitAABB(ro, rd, bmin, bmax);

    if (hit.x >= hit.y || hit.y <= 0.0) {
        discard;
    }

    float t0 = max(hit.x, 0.0);
    float t1 = hit.y;
    // Clamp march to nearest opaque scene geometry (terrain/trees/buildings)
    float sceneDist = sceneDepthDistance();
    t1 = min(t1, sceneDist);
    if (t0 >= t1) {
        discard;
    }

    float path = max(t1 - t0, 1e-3);
    float dt0 = max(baseStep, path / float(marchSteps));
    float dist = t0 + t_hash13(localPos * 17.0 + vec3(t)) * dt0 * 0.5;

    vec3 scatterCol = vec3(0.0);
    float transmittance = 1.0;
    float firstHit = -1.0;
    const float EARLY_T = 0.02;

    for (int i = 0; i < 96; i++) {
        if (i >= marchSteps || dist > t1 || transmittance < EARLY_T) break;
        vec3 p = ro + rd * dist;
        float r, R, h01, ang, spin; vec2 spun;
        float env = envelopeOnly(p, t, r, R, h01, spun, ang, spin);
        if (env <= 1e-4) {
            dist += dt0 * 2.2;
            continue;
        }
        float feature;
        float dens = sampleDensityFull(p, t, noiseOctaves, env, r, R, h01, ang, spin, feature);
        float dt = dens < 0.01 ? dt0 * 1.8 : (dens > 0.35 ? dt0 * 0.7 : dt0);
        if (dens > 0.0007) {
            if (firstHit < 0.0) firstHit = dist;
            float shadow = gUseShadowRays > 0.5 ? cheapShadowTaps(p, t) : approxOcclusion(r, max(R, 0.2), h01);
            float ms = dens * 0.3 * (0.5 + 0.5 * feature);
            vec3 lighting = gAmbCol * (0.55 + 0.45 * h01);
            lighting += gSunCol * shadow * gPhase;
            lighting += gAmbCol * ms * (0.4 + 0.6 * shadow);
            vec3 albedo = gAgeAlbedo;
            albedo = mix(albedo, uCondensationColor, gCondensation * 0.18 * (1.0 - t_saturate(Age01)));
            albedo *= 0.70 + 0.38 * feature;
            albedo = mix(albedo, max(albedo, vec3(0.10)), 0.10);
            float absorb = exp(-dens * dt * absorbScale);
            scatterCol += transmittance * (1.0 - absorb) * (albedo * lighting);
            transmittance *= absorb;
        }
        dist += dt;
    }

    if (firstHit < 0.0) {
        discard;
    }
    float alpha = 1.0 - transmittance;
    alpha = t_saturate(alpha * 0.92);
    if (alpha < 0.02) {
        discard;
    }

    vec3 color = 1.0 - exp(-scatterCol * 1.05);
    color = pow(t_saturate3(color), vec3(0.95));

    vec3 hitLocal = ro + rd * firstHit;
    vec4 clip = ProjMat * ModelViewMat * vec4(hitLocal, 1.0);
    float ndcZ = clip.z / max(abs(clip.w), 1e-5);
    gl_FragDepth = ndcZ * 0.5 + 0.5;

    fragColor = vec4(color * alpha, alpha);
}
