#version 150

uniform sampler2D Sampler0;
uniform float FrostTime;
in vec4 tint;
in vec2 uv;
out vec4 fragColor;

void main() {
    bool chain = uv.x > 1.5;
    vec2 pixel = uv - vec2(chain ? 2. : 0., 0.);
    vec4 texel = texture(Sampler0, pixel);
    if (texel.a < .02) discard;
    vec3 c;
    if (chain) {
        // Keep resource-pack link profiles and light/dark bands. Only tint and lift the metal highlights.
        float value = dot(texel.rgb, vec3(.22,.68,.10));
        float shine = .08 * pow(.5 + .5*cos(pixel.y * 6.283185 - FrostTime * 12.), 4.);
        c = texel.rgb * tint.rgb + tint.rgb * (.11 + value * .87 + shine);
    } else {
        vec2 center = pixel - .5;
        float scan = .55 + .45 * cos(FrostTime * 3. - length(center) * 20.);
        c = mix(texel.rgb, tint.rgb * texel.rgb, .36);
        c += texel.rgb * (.18 + .16 * scan);
    }
    fragColor = vec4(c, texel.a * tint.a);
}
