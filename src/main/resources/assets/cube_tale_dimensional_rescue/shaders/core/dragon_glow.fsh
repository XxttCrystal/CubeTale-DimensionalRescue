#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform float GameTime;

in float vertexDistance;
in vec4 vertexColor;
in vec4 rawColor;
in vec4 lightMapColor;
in vec4 overlayColor;
in vec2 texCoord0;
in vec3 localPos;
in vec3 viewPosition;
in vec3 viewNormal;

out vec4 fragColor;

float traceStrength(vec3 rgb) {
    ivec3 ink = ivec3(rgb * 255.0 + 0.5);
    if (ink == ivec3(58, 35, 110)) return 0.12;
    if (ink == ivec3(83, 46, 146)) return 0.31;
    if (ink == ivec3(112, 62, 182)) return 0.50;
    if (ink == ivec3(147, 84, 218)) return 0.69;
    if (ink == ivec3(185, 116, 254)) return 0.88;
    return 0.0;
}

vec3 pulseTrace(vec3 ink, vec2 pixel, float strength) {
    bool innerWing = pixel.x < 21.0 && pixel.y >= 42.0;
    bool outerWing = pixel.x >= 42.0 && ((pixel.y >= 42.0 && pixel.y < 63.0) || pixel.y >= 73.0);
    float travel = mod(pixel.y, 32.0) / 32.0;
    if (innerWing || outerWing) travel = (pixel.x - (outerWing ? 21.0 : 0.0)) / 42.0;
    float crest = pow(0.5 + 0.5 * cos(6.2831853 * (travel - GameTime * 600.0)), 7.0);
    return min(vec3(1.0), ink * (0.78 + 0.18 * strength) + vec3(112, 126, 82) / 255.0 * strength * crest);
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.1) {
        discard;
    }

    // Standard world-lit shading for dark dragon-scale & Netherite-toned metal plates
    vec3 litRgb = tex.rgb * vertexColor.rgb * ColorModulator.rgb * lightMapColor.rgb;

    // Detect purple crystal / Ender Dragon energy pixels by violet-magenta chroma:
    // Dark metal ramp has (b - g) <= 0.15; purple crystal ramp has (b - g) >= 0.37 or bright lilac core (b > 0.85, r > 0.85).
    ivec2 atlasSize = textureSize(Sampler0, 0);
    bool dragonArmorAtlas = atlasSize == ivec2(64, 96);
    if (dragonArmorAtlas || atlasSize == ivec2(64, 32)) {
        float strength = traceStrength(tex.rgb);
        if (strength > 0.0) {
            vec2 pixel = floor(texCoord0 * vec2(atlasSize)) + 0.5;
            vec3 glow = pulseTrace(tex.rgb, pixel, strength) * rawColor.rgb * ColorModulator.rgb;
            fragColor = linear_fog(vec4(mix(overlayColor.rgb, glow, overlayColor.a), tex.a),
                                   vertexDistance, FogStart, FogEnd, FogColor);
            return;
        }
    }
    float violetChroma = max(tex.b, tex.r * 0.85) - tex.g;
    float coreBright = smoothstep(0.78, 0.96, min(tex.r, tex.b)) * step(0.10, tex.b - tex.g * 0.88);
    float purpleMask = dragonArmorAtlas ? 0.0
            : clamp(max(smoothstep(0.20, 0.34, violetChroma) * smoothstep(0.28, 0.48, tex.b), coreBright), 0.0, 1.0);

    // Subtle Dragon Roar boost encoded via rawColor.a == ~254/255 (0.996): default 1.0 = normal, < 0.998 = roar awakened!
    float roarBoost = (rawColor.a > 0.98 && rawColor.a < 0.998) ? 1.38 : 1.0;

    // Continuous time from Minecraft's GameTime uniform (cycles 0..1 every 20 minutes = 1200s)
    float t = GameTime * 1200.0;

    //View-space Fresnel for crystalline Ender edge sheen
    float nLen = length(viewNormal);
    float vLen = length(viewPosition);
    vec3 n = nLen > 0.0001 ? (viewNormal / nLen) : vec3(0.0, 0.0, 1.0);
    vec3 v = vLen > 0.0001 ? (-viewPosition / vLen) : vec3(0.0, 0.0, 1.0);
    float fresnel = pow(clamp(1.0 - abs(dot(n, v)), 0.0, 1.0), 2.2);

    // Flowing Ender-amethyst GLSL shimmer wave across 3D model coordinates
    float phase = localPos.y * 5.5 + (localPos.x + localPos.z) * 3.8 - t * 3.4;
    float wave1 = 0.5 + 0.5 * sin(phase);
    float wave2 = 0.5 + 0.5 * sin(phase * 1.85 - localPos.x * 6.0 + t * 5.1);
    float glint = smoothstep(0.62, 0.98, wave1) * 0.55 + pow(wave2, 6.0) * 0.45;
    float breath = 0.90 + 0.10 * sin(t * 2.6 + localPos.y * 2.0);

    // Fullbright emissive base + subtle pearlescent orchid/lilac GLSL shimmer on purple regions
    vec3 shimmerTint = mix(vec3(0.76, 0.34, 0.98), vec3(0.99, 0.84, 1.00), glint);
    vec3 emissiveRgb = tex.rgb * ColorModulator.rgb * (0.94 * breath + 0.14 * roarBoost)
                     + shimmerTint * ((0.13 * glint + 0.11 * fresnel) * roarBoost);

    // Subtle dark-metal Ender rim sheen when awakened in Dragon Roar form
    if (roarBoost > 1.1) {
        litRgb += vec3(0.16, 0.05, 0.26) * (fresnel * (0.35 + 0.35 * wave1)) * (1.0 - purpleMask);
    }

    vec3 finalRgb = mix(litRgb, clamp(emissiveRgb, 0.0, 1.0), purpleMask);
    finalRgb = mix(overlayColor.rgb, finalRgb, overlayColor.a);

    fragColor = linear_fog(vec4(finalRgb, tex.a * ColorModulator.a), vertexDistance, FogStart, FogEnd, FogColor);
}
