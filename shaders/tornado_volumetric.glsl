// =============================================================================
// Volumetric Tornado — Shadertoy prototype (performance-oriented)
// Copy into Shadertoy Image tab. NOT integrated into Minecraft yet.
//
// COST ANALYSIS (before optimization)
// -----------------------------------
// 1) Nested self-shadow marches × full density  (~3–8× sample cost)  [LARGEST]
// 2) turbDensity: 6–9 FBM calls × N octaves × 8 hashes  [VERY LARGE]
// 3) Extra rim FBM + second ground-dust FBM per step     [LARGE]
// 4) High fixed step counts (80–120) with little skipping [LARGE]
// 5) Recomputing phase / height / invariants per sample  [MEDIUM]
// 6) atan + many trig ops every step                     [SMALL–MEDIUM]
//
// SHADERTOY OPTIMIZATIONS APPLIED (work here)
// -------------------------------------------
// A) Quality caps: Low24/2, Med40/3, High64/4, Ultra96/5
//    Impact: ~2–4× fewer primary samples vs prior High path.
// B) Early ray exit when opacity >= 0.98 (T < 0.02)
//    Impact: often 20–50% fewer steps on dense mature tornadoes.
// C) Cheap radial envelope test BEFORE noise (empty-space skip)
//    Impact: large when rays skim bounds / miss funnel; + adaptive long steps.
// D) Adaptive step size: long in empty / short in dense
//    Impact: same visual shell with fewer average steps.
// E) Low/Medium: NO shadow rays — approximate directional occlusion
//    Impact: removes nested marches entirely (~3–8× on lit samples).
// F) High/Ultra: at most 2 cheap shadow taps (1-octave density proxy)
//    Impact: keeps some self-shadow without full nested cost.
// G) Noise budget: 1 warp noise + 1–2 FBM max; reuse feature for albedo
//    Impact: ~5–8× less noise work per density sample.
// H) Invariants (phase, sun/amb, absorb scale, age palette) outside loop
//    Impact: small but free; lowers ALU per step.
// I) Single combined density path (funnel + dust) sharing helical noise
//    Impact: avoids duplicate noise stacks.
//
// MINECRAFT-ONLY / FUTURE (not available in Shadertoy)
// ----------------------------------------------------
// J) Half-res volume pass + depth-aware upsample (edge-aware bilateral /
//    nearest depth neighbor). Expect ~3–4× fill-rate win; see MC notes below.
// K) Precomputed 3D noise / tiled 2D noise atlas (sampler3D / Array)
//    Replace valueNoise/FBM hashes; big win on mobile/integrated GPUs.
// L) Temporal reprojection of volume buffer; stencil/AABB tile culling.
// =============================================================================

// -------- Shape / motion ----------------------------------------------------
const float uHeight       = 30.0;
const float uBaseRadius   = 0.65;
const float uTopRadius    = 11.0;
const float uDensity      = 1.2;     // independent density scale
const float uOpacity      = 1.0;     // independent opacity (absorb) scale
const float uSpinSpeed    = 1.35;
const float uLiftSpeed    = 2.2;
const float uBend         = 2.0;
const float uTurbulence   = 1.25;
const float uDustGain     = 1.0;
const float uSunElevation = 0.62;
const float uExposure     = 1.4;
const float uIntensity    = 1.0;

// -------- Color / aging (cheap; no extra noise/rays) ------------------------
// uAge drives the gray→brown→charcoal ramp (can differ from lifecycle shape).
const float uAge                 = -1.0; // <0 => follow lifecycle; else 0..1 manual
const float uDarkening           = 1.0;  // 0..2 darkens with age, keeps detail via feature
const vec3  uCondensationColor   = vec3(0.78, 0.80, 0.84); // early light gray
const vec3  uDustColor           = vec3(0.52, 0.42, 0.32); // dusty / brown bias
const float uDebrisLoad          = 1.0;  // dirt/dust amount (opacity+tint), ≠ lifecycle

// -------- Lifecycle preview -------------------------------------------------
const bool  uAnimateLifecycle  = true;
const float uLifecycleDuration = 60.0;
const float uLifecycleManual   = 0.55;

// Quality: 0=Low, 1=Medium, 2=High, 3=Ultra
const int   uQuality = 1;

// -------- Frame globals (set once / frame) ----------------------------------
float gLife, gAge;
float gHeightScale, gRadiusScale, gDensityScale, gTurbScale;
float gDustLife, gBendScale, gRope, gCondensation, gSpinScale, gLiftScale;
float gH;
vec3  gAgeAlbedo;          // base albedo from age ramp (no noise)
float gUseShadowRays;      // 0 = approx lighting, 1 = cheap shadow taps
float gPhase;              // HG phase along primary ray (invariant)
vec3  gSunDir, gSunCol, gAmbCol;

float saturate(float x) { return clamp(x, 0.0, 1.0); }
vec3  saturate(vec3 x)  { return clamp(x, 0.0, 1.0); }

mat2 rot2(float a) {
    float c = cos(a), s = sin(a);
    return mat2(c, -s, s, c);
}

float hash13(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.1, 0.2, 0.3));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float valueNoise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash13(i + vec3(0,0,0));
    float n100 = hash13(i + vec3(1,0,0));
    float n010 = hash13(i + vec3(0,1,0));
    float n110 = hash13(i + vec3(1,1,0));
    float n001 = hash13(i + vec3(0,0,1));
    float n101 = hash13(i + vec3(1,0,1));
    float n011 = hash13(i + vec3(0,1,1));
    float n111 = hash13(i + vec3(1,1,1));
    float n00 = mix(n000, n100, f.x);
    float n10 = mix(n010, n110, f.x);
    float n01 = mix(n001, n101, f.x);
    float n11 = mix(n011, n111, f.x);
    return mix(mix(n00, n10, f.y), mix(n01, n11, f.y), f.z);
}

// Hard-capped octaves (quality-driven). Impact: linear in octaves.
float fbm(vec3 p, int octaves) {
    float a = 0.5, s = 0.0, w = 0.0;
    // Unrolled bound 5 matches Ultra max
    for (int i = 0; i < 5; i++) {
        if (i >= octaves) break;
        s += a * valueNoise(p);
        w += a;
        p = p * 2.07 + vec3(17.1, 9.7, 3.3);
        a *= 0.5;
    }
    return s / max(w, 1e-3);
}

float getLifecycle(float timeSec) {
    if (uAnimateLifecycle) return fract(timeSec / max(uLifecycleDuration, 1.0));
    return saturate(uLifecycleManual);
}

void evalLifecycle(float life) {
    gLife = saturate(life);
    float form = 1.0 - smoothstep(0.10, 0.18, gLife);
    float inten = smoothstep(0.12, 0.22, gLife) * (1.0 - smoothstep(0.36, 0.46, gLife));
    float mature = smoothstep(0.36, 0.48, gLife) * (1.0 - smoothstep(0.74, 0.84, gLife));
    float diss = smoothstep(0.76, 0.86, gLife);

    gHeightScale = mix(0.30, 1.0, smoothstep(0.0, 0.28, gLife));
    gHeightScale = mix(gHeightScale, 0.55, smoothstep(0.82, 1.0, gLife));

    gRadiusScale = mix(0.22, 1.0, smoothstep(0.0, 0.42, gLife));
    gRadiusScale = mix(gRadiusScale, 0.12, smoothstep(0.80, 0.98, gLife));

    gDensityScale = mix(0.18, 1.05, smoothstep(0.0, 0.45, gLife));
    gDensityScale = mix(gDensityScale, 0.0, smoothstep(0.86, 1.0, gLife));

    gTurbScale = mix(0.25, 1.2, smoothstep(0.12, 0.50, gLife));
    gTurbScale = mix(gTurbScale, 0.55, smoothstep(0.80, 1.0, gLife));

    gDustLife = mix(0.04, 1.0, smoothstep(0.10, 0.42, gLife));
    gDustLife = mix(gDustLife, 0.05, smoothstep(0.80, 0.96, gLife));

    gBendScale = mix(0.35, 1.0, smoothstep(0.0, 0.55, gLife));
    gBendScale = mix(gBendScale, 2.4, smoothstep(0.78, 0.96, gLife));

    gRope = smoothstep(0.80, 0.95, gLife);
    gCondensation = saturate(form * 0.85 + (1.0 - inten - mature) * 0.15);
    gSpinScale = mix(0.55, 1.25, smoothstep(0.1, 0.5, gLife)) * mix(1.0, 0.7, diss);
    gLiftScale = mix(0.4, 1.2, smoothstep(0.05, 0.45, gLife)) * mix(1.0, 0.5, diss);

    float intenMul = mix(0.65, 1.0, saturate(uIntensity));
    gRadiusScale  *= mix(0.85, 1.2, saturate(uIntensity * 0.5));
    gDensityScale *= intenMul;
    gTurbScale    *= mix(0.8, 1.2, saturate(uIntensity));
    gSpinScale    *= mix(0.85, 1.25, saturate(uIntensity));
    gDensityScale *= 1.0 + 1e-4 * (form + inten + mature + diss);

    gH = uHeight * gHeightScale * mix(0.9, 1.15, saturate(uIntensity * 0.35));
    gAge = (uAge < 0.0) ? gLife : saturate(uAge);
}

// Age albedo ramp only (no noise). Keeps internal detail via later feature multiply.
vec3 evalAgeAlbedo(float age) {
    // light gray → dusty gray → brownish gray → dark brown → charcoal
    vec3 c0 = uCondensationColor;                         // early
    vec3 c1 = mix(uCondensationColor, uDustColor, 0.45);  // developing
    vec3 c2 = mix(uDustColor, vec3(0.42, 0.34, 0.26), 0.55); // mature
    vec3 c3 = vec3(0.28, 0.20, 0.14);                     // advanced
    vec3 c4 = vec3(0.14, 0.13, 0.12);                     // max maturity charcoal

    vec3 col;
    if (age < 0.25) {
        col = mix(c0, c1, age / 0.25);
    } else if (age < 0.50) {
        col = mix(c1, c2, (age - 0.25) / 0.25);
    } else if (age < 0.75) {
        col = mix(c2, c3, (age - 0.50) / 0.25);
    } else {
        col = mix(c3, c4, (age - 0.75) / 0.25);
    }

    // Debris load dirties toward uDustColor without flattening to black
    col = mix(col, uDustColor, saturate(uDebrisLoad * 0.28) * saturate(age + 0.15));
    // Darkening: scale toward charcoal but keep a floor so clouds stay readable
    float dark = saturate(uDarkening * age * 0.65);
    col = mix(col, col * vec3(0.35, 0.32, 0.30), dark);
    col = max(col, vec3(0.06)); // never fully black cone
    return col;
}

float funnelRadius(float h01) {
    float baseR = uBaseRadius * gRadiusScale;
    float topR  = uTopRadius * gRadiusScale;
    topR  = mix(topR, baseR * 1.8, gRope);
    baseR = mix(baseR, baseR * 0.55, gRope);
    float flare = mix(baseR, topR, h01 * h01);
    float bulge = sin(h01 * 3.14159) * (topR - baseR) * mix(0.10, 0.03, gRope);
    return max(0.04, flare + bulge);
}

vec2 funnelAxisOffset(float y, float t) {
    float h01 = saturate(y / max(gH, 1e-3));
    float amp = uBend * gBendScale * (0.2 + 0.8 * h01);
    float whip = 1.0 + gRope * 1.8;
    return amp * vec2(
        sin(t * 0.31 * whip + y * 0.11),
        cos(t * 0.27 * whip + y * 0.09 + gRope * 1.7)
    );
}

// OPT G: one warp sample + one detail FBM (optional micro). Impact: huge vs old turbDensity.
float turbFast(vec3 helical, float t, int octaves) {
    float turb = uTurbulence * gTurbScale;
    vec3 q = helical;
    q.y -= t * uLiftSpeed * gLiftScale * 0.12;
    // single scalar warp instead of 3-axis FBM warp
    float w = fbm(q * 0.65 + vec3(0.0, t * 0.05, 0.0), max(octaves - 1, 1));
    q += (w - 0.5) * (2.0 * turb);
    float big = fbm(q * 0.85, octaves);
    float billow = 1.0 - abs(big * 2.0 - 1.0);
    // micro detail only on High/Ultra (octaves >= 4)
    float fine = 0.0;
    if (octaves >= 4) {
        fine = fbm(helical * 2.6 - vec3(0.0, t * 0.45, 0.0), max(octaves - 2, 1));
    }
    return saturate(billow * 0.55 + big * 0.30 + fine * 0.25);
}

// Cheap envelope only — used for empty-space skipping (no noise).
// Returns: densProxy-ish envelope, and writes r,R,h01,spun for reuse.
float envelopeOnly(vec3 p, float t, out float r, out float R, out float h01, out vec2 spun, out float ang, out float spin) {
    r = 0.0; R = 0.0; h01 = 0.0; spun = vec2(0.0); ang = 0.0; spin = 0.0;
    if (p.y < -0.25 || p.y > gH + 0.6) return 0.0;

    vec2 axis = funnelAxisOffset(p.y, t);
    vec2 xz = p.xz - axis;
    h01 = saturate(p.y / max(gH, 1e-3));
    R = funnelRadius(h01);
    spin = uSpinSpeed * gSpinScale * (1.35 - 0.55 * h01);
    float a = t * spin + p.y * 0.55;
    spun = rot2(a) * xz;
    r = length(spun);
    // include dust skirt radius near ground for skip test
    float dustR = 0.0;
    if (p.y < 4.0) {
        dustR = mix(R * 2.2, uTopRadius * gRadiusScale * 0.85, 0.55);
        dustR *= mix(0.7, 1.3, saturate(uDebrisLoad * 0.5));
    }
    float maxR = max(R * 1.4, dustR);
    if (r > maxR) return 0.0;

    float wall = smoothstep(R * 1.05, R * 0.55, r) * smoothstep(R * 0.05, R * 0.28, r);
    float haze = 1.0 - smoothstep(R * 0.7, R * 1.4, r);
    float env = saturate(wall * 0.85 + haze * 0.35);
    // dust ring contribution (cheap)
    if (dustR > 0.0) {
        float radial = (1.0 - smoothstep(dustR * 0.15, dustR, r))
                     * smoothstep(dustR * 1.3, dustR * 0.55, r)
                     * exp(-p.y * 0.9);
        env = max(env, radial * 0.65 * gDustLife * saturate(uDebrisLoad));
    }
    ang = atan(spun.y, spun.x);
    return env;
}

// Full density using reused envelope fields. One noise feature out.
float sampleDensityFull(vec3 p, float t, int octaves, float env, float r, float R, float h01,
                        vec2 spun, float ang, float spin, out float feature, out float dustW) {
    feature = 0.0;
    dustW = 0.0;
    if (env <= 1e-4) return 0.0;

    vec3 helical = vec3(
        ang * 1.2 - t * spin * 0.85,
        p.y * 0.42 - t * uLiftSpeed * gLiftScale * 0.22,
        r * (2.3 / max(R, 0.15))
    );
    float n = turbFast(helical, t, octaves);
    feature = n;

    // Edge breakup from SAME feature (no extra FBM) — preserves irregular rim cheaply
    float edge = smoothstep(0.20, 0.52, n);
    float outer = smoothstep(R * 0.55, R * 1.05, r);
    float envN = env * mix(0.4, 1.0, edge);
    envN *= mix(1.0, edge, outer);

    float fill = mix(0.16, 0.5, 1.0 - gCondensation);
    float dFunnel = envN * (fill + uTurbulence * gTurbScale * n);
    dFunnel *= mix(1.0, saturate(n * 1.35) * edge, gRope);
    dFunnel *= uDensity * gDensityScale;

    // Ground dust: reuse n as clump signal (no second FBM stack)
    float dustAmt = gDustLife * uDustGain * saturate(uDebrisLoad);
    if (dustAmt > 1e-4 && p.y < 4.2) {
        float dustR = mix(funnelRadius(0.0) * 2.2, uTopRadius * gRadiusScale * 0.85, 0.55);
        dustR *= mix(0.7, 1.3, saturate(uDebrisLoad * 0.5));
        float radial = (1.0 - smoothstep(dustR * 0.15, dustR, r))
                     * smoothstep(dustR * 1.3, dustR * 0.55, r);
        float hFall = exp(-p.y * mix(1.0, 0.55, saturate(uDebrisLoad)));
        float lobes = 0.55 + 0.45 * sin(ang * 3.0 + t * uSpinSpeed * gSpinScale * 2.0 + n * 4.0);
        dustW = radial * hFall * (0.35 + 0.65 * n) * lobes * dustAmt;
        dustW *= mix(0.45, 1.3, saturate(uDebrisLoad)) * uDensity;
    }

    return max(dFunnel, 0.0) + max(dustW, 0.0);
}

// 1-octave proxy for optional High/Ultra shadow taps only
float densityProxy(vec3 p, float t) {
    float r, R, h01, ang, spin; vec2 spun;
    float env = envelopeOnly(p, t, r, R, h01, spun, ang, spin);
    if (env <= 1e-4) return 0.0;
    vec3 helical = vec3(ang - t * spin * 0.5, p.y * 0.35, r * 1.5);
    float n = fbm(helical, 1);
    return env * (0.25 + 0.75 * n) * uDensity * gDensityScale;
}

vec2 hitAABB(vec3 ro, vec3 rd, vec3 bmin, vec3 bmax) {
    vec3 inv = 1.0 / rd;
    vec3 t0 = (bmin - ro) * inv;
    vec3 t1 = (bmax - ro) * inv;
    vec3 tsm = min(t0, t1);
    vec3 tlg = max(t0, t1);
    return vec2(max(max(tsm.x, tsm.y), tsm.z), min(min(tlg.x, tlg.y), tlg.z));
}

vec3 skyColor(vec3 rd) {
    float h = saturate(rd.y * 0.5 + 0.5);
    vec3 col = mix(vec3(0.58, 0.50, 0.44), vec3(0.18, 0.26, 0.40), h);
    float sun = pow(saturate(dot(rd, gSunDir)), 220.0);
    col += vec3(1.0, 0.88, 0.6) * sun * 0.85;
    col *= mix(0.5, 1.0, saturate(1.0 - rd.y * 0.85));
    return col;
}

void qualitySettings(out int marchSteps, out float baseStep, out int noiseOctaves) {
    // Starting points from brief; slightly tuned for empty-space skip efficacy.
    if (uQuality <= 0) {      // Low
        marchSteps = 24; baseStep = 0.70; noiseOctaves = 2; gUseShadowRays = 0.0;
    } else if (uQuality == 1) { // Medium
        marchSteps = 40; baseStep = 0.52; noiseOctaves = 3; gUseShadowRays = 0.0;
    } else if (uQuality == 2) { // High
        marchSteps = 64; baseStep = 0.38; noiseOctaves = 4; gUseShadowRays = 1.0;
    } else {                    // Ultra
        marchSteps = 96; baseStep = 0.28; noiseOctaves = 5; gUseShadowRays = 1.0;
    }
}

// Approximate directional lighting (Low/Medium). Impact: replaces nested shadow march.
float approxOcclusion(float r, float R, float h01) {
    float into = saturate(1.0 - r / max(R, 1e-3)); // deeper in funnel → more occluded
    float height = mix(0.75, 1.0, h01);
    return mix(1.0, 0.42, into * 0.85) * height;
}

float cheapShadowTaps(vec3 p, float t) {
    // High/Ultra only: 2 taps with 1-octave proxy. Impact: << old 3–5 full marches.
    float s = 1.0;
    vec3 sp = p + gSunDir * 0.4;
    s *= exp(-densityProxy(sp, t) * 0.7);
    sp += gSunDir * 0.7;
    s *= exp(-densityProxy(sp, t) * 0.7);
    return mix(0.32, 1.0, saturate(s));
}

void mainImage(out vec4 fragColor, in vec2 fragCoord) {
    vec2 uv = (fragCoord - 0.5 * iResolution.xy) / iResolution.y;
    float t = iTime;

    evalLifecycle(getLifecycle(t));
    gAgeAlbedo = evalAgeAlbedo(gAge);

    int marchSteps; float baseStep; int noiseOctaves;
    qualitySettings(marchSteps, baseStep, noiseOctaves);

    // Camera
    vec3 ta = vec3(0.0, gH * 0.38, 0.0);
    float camDist = 42.0 + gH * 0.55;
    float camAng = 0.55 + t * 0.05;
    float camH = 0.18;
    vec3 ro = ta + vec3(sin(camAng) * camDist, gH * camH - ta.y * 0.15, cos(camAng) * camDist);
    if (iMouse.z > 0.0) {
        vec2 m = (iMouse.xy / iResolution.xy) * 2.0 - 1.0;
        camAng = m.x * 3.14159;
        camH = saturate(0.05 + m.y * 0.45);
        ro = ta + vec3(sin(camAng) * camDist, gH * camH, cos(camAng) * camDist);
    }
    vec3 ww = normalize(ta - ro);
    vec3 uu = normalize(cross(ww, vec3(0,1,0)));
    vec3 vv = cross(uu, ww);
    vec3 rd = normalize(uu * uv.x + vv * uv.y + ww * 1.55);

    // Invariants outside march loop (OPT H)
    gSunDir = normalize(vec3(0.55, uSunElevation, 0.32));
    gSunCol = vec3(1.0, 0.93, 0.78) * 1.75;
    gAmbCol = vec3(0.50, 0.56, 0.68) * 0.9;
    float g = 0.4;
    float cosT = dot(rd, gSunDir);
    gPhase = (1.0 - g * g) / max(pow(1.0 + g * g - 2.0 * g * cosT, 1.5), 1e-3);
    gPhase = mix(0.78, gPhase, 0.5);
    float absorbScale = mix(1.1, 1.65, 1.0 - gCondensation * 0.5) * uOpacity;

    float boundR = uTopRadius * gRadiusScale + uBend * gBendScale + 8.0 * mix(1.0, 1.25, saturate(uDebrisLoad));
    vec3 bmin = vec3(-boundR, -0.6, -boundR);
    vec3 bmax = vec3( boundR, gH + 3.0,  boundR);
    vec2 hit = hitAABB(ro, rd, bmin, bmax);

    vec3 color = skyColor(rd);
    if (hit.x < hit.y && hit.y > 0.0) {
        float t0 = max(hit.x, 0.0);
        float t1 = hit.y;
        float path = max(t1 - t0, 1e-3);
        // Ensure we can finish the segment with marchSteps, but prefer baseStep when smaller path
        float dt0 = max(baseStep, path / float(marchSteps));
        float dist = t0 + hash13(vec3(fragCoord, t)) * dt0 * 0.5; // decorrelate banding

        vec3 scatterCol = vec3(0.0);
        float transmittance = 1.0;
        const float EARLY_T = 0.02; // opacity 0.98

        for (int i = 0; i < 96; i++) {
            if (i >= marchSteps || dist > t1 || transmittance < EARLY_T) break;
            vec3 p = ro + rd * dist;

            float r, R, h01, ang, spin; vec2 spun;
            float env = envelopeOnly(p, t, r, R, h01, spun, ang, spin);

            // OPT C/D: empty-space skip with long step
            if (env <= 1e-4) {
                dist += dt0 * 2.2;
                continue;
            }

            float feature, dustW;
            float dens = sampleDensityFull(p, t, noiseOctaves, env, r, R, h01, spun, ang, spin, feature, dustW);

            float dt = dt0;
            if (dens < 0.01) {
                dt = dt0 * 1.8; // sparse cloud — stride forward
            } else if (dens > 0.35) {
                dt = dt0 * 0.7; // dense — shorter for stability
            }

            if (dens > 0.0007) {
                float shadow;
                if (gUseShadowRays > 0.5) {
                    shadow = cheapShadowTaps(p, t);
                } else {
                    shadow = approxOcclusion(r, max(R, 0.2), h01);
                }

                float ms = dens * 0.3 * (0.5 + 0.5 * feature);
                vec3 lighting = gAmbCol * (0.55 + 0.45 * h01);
                lighting += gSunCol * shadow * gPhase;
                lighting += gAmbCol * ms * (0.4 + 0.6 * shadow);

                // Color: age palette + feature detail (no extra noise)
                vec3 albedo = gAgeAlbedo;
                albedo = mix(albedo, uCondensationColor, gCondensation * 0.35 * (1.0 - saturate(gAge)));
                // Preserve internal structure: modulate, don't replace
                albedo *= 0.78 + 0.45 * feature;
                if (dustW > dens * 0.45) {
                    albedo = mix(albedo, uDustColor, 0.35 * saturate(uDebrisLoad));
                }
                // Soften darkening so charcoal never flattens to a solid cone
                albedo = mix(albedo, max(albedo, vec3(0.08)), 0.15);

                float absorb = exp(-dens * dt * absorbScale);
                scatterCol += transmittance * (1.0 - absorb) * (albedo * lighting);
                transmittance *= absorb;
            }

            dist += dt;
        }
        color = color * transmittance + scatterCol;
    }

    float groundHit = (0.0 - ro.y) / rd.y;
    if (rd.y < -0.002 && groundHit > 0.0) {
        vec3 gp = ro + rd * groundHit;
        float fog = exp(-0.0012 * groundHit * groundHit);
        vec3 gcol = vec3(0.20, 0.22, 0.16);
        float under = length(gp.xz - funnelAxisOffset(0.0, t));
        float dustR = uTopRadius * gRadiusScale * 0.9 * mix(0.8, 1.3, saturate(uDebrisLoad));
        gcol *= mix(0.3, 1.0, smoothstep(uBaseRadius * gRadiusScale, dustR, under));
        color = mix(color, gcol, fog * (1.0 - saturate(groundHit / 140.0)) * 0.4);
    }

    color = 1.0 - exp(-color * uExposure);
    color = pow(saturate(color), vec3(0.909));

    // Lifecycle / age readout
    vec2 quv = fragCoord / iResolution.xy;
    if (quv.y > 0.97 && quv.x < 0.25) {
        float marker = step(abs(quv.x / 0.25 - gAge), 0.01);
        color = mix(color, vec3(0.3, 1.0, 0.6), marker);
        color = mix(color, vec3(0.1, 0.15, 0.12), (1.0 - marker) * 0.35);
    }

    fragColor = vec4(color, 1.0);
}

/*
================================================================================
MINECRAFT FABRIC INTEGRATION NOTES (not implemented here)
================================================================================
Half-resolution volume pass + depth-aware upsample
-------------------------------------------------
1) Render tornado volume into a half-res RGBA16F buffer (color * coverage).
2) Also store view-depth / transmittance in alpha or a second RT.
3) Full-screen upsample:
     - Fetch 4 half-res neighbors
     - Compare scene depth (opaque G-buffer / terrain depth) vs volume depth
     - Reject samples that straddle depth discontinuities (edge-aware)
     - Blend remaining with bilateral weights on depth + screen distance
4) Composite over scene with (1 - T) * C + T * scene.
Expected impact: ~3–4× fewer volume pixels; major win for Fabric/Iris.

Precomputed noise textures
--------------------------
- Bake tiling 128³ (or 2D 256² pages) value-noise / Perlin into a GL texture.
- Replace valueNoise()/fbm() with textureLod samples (1–3 taps).
- Animate via UV scroll (lift/spin) instead of re-hashing.
Expected impact: large on Intel/AMD iGPU; often 2×+ in noise-bound paths.

Other MC opts
-------------
- Per-tornado AABB tile / stencil mask before march.
- Distance LOD: further twisters force Low/Medium preset.
- Temporal accumulate previous frame reprojected by wind velocity.
================================================================================
*/
