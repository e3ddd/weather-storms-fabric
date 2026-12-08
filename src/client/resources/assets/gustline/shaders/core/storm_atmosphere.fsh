#version 150

uniform sampler2D DiffuseDepthSampler;
uniform mat4 InvProjMat;
uniform vec2 StormScreenSize;
uniform float TimeSec;
uniform float StormFogStart;
uniform float StormFogEnd;
uniform float Density;
uniform vec3 StormFogColor;
uniform vec2 WindDir;

in vec2 texCoord;
out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(a, b, u.x) + (c - a) * u.y * (1.0 - u.x) + (d - b) * u.x * u.y;
}

float fbm(vec2 p) {
    return noise(p) * 0.55 + noise(p * 2.13) * 0.30 + noise(p * 4.27) * 0.15;
}

void main() {
    if (Density < 0.01) {
        discard;
    }

    float depth = texture(DiffuseDepthSampler, texCoord).r;
    vec2 wind = normalize(WindDir + vec2(0.001));
    vec2 drift = texCoord * StormScreenSize * 0.012 + wind * TimeSec * 3.2;
    float n = fbm(drift);
    float streak = fbm(texCoord * vec2(18.0, 3.0) + wind * TimeSec * 6.5);

    if (depth >= 0.9999) {
        float sky = Density * (0.18 + n * 0.16 + streak * 0.08);
        fragColor = vec4(StormFogColor * sky, sky);
        return;
    }

    vec4 ndc = vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = InvProjMat * ndc;
    view.xyz /= view.w;
    float dist = length(view.xyz);

    float fog = clamp((dist - StormFogStart) / max(0.001, StormFogEnd - StormFogStart), 0.0, 1.0);
    fog = fog * fog * (3.0 - 2.0 * fog);
    fog *= 0.72 + n * 0.38 + streak * 0.18;

    float alpha = clamp(fog * Density, 0.0, 0.94);
    fragColor = vec4(StormFogColor * alpha, alpha);
}
