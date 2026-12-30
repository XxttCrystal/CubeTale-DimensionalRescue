#version 150

uniform float Beat;
uniform float Voice;
in vec2 texCoord;
out vec4 fragColor;

// Same six columns and 76 rows as the core gauge. A five-line glint moves through the fill.
void main() {
    vec2 pixel = floor(texCoord * vec2(6.0, 76.0));
    vec3 low  = vec3(.67, .28, .10);
    vec3 high = vec3(1., .87, .40);
    if (Voice > 1.5) {
        low = vec3(.58, .06, .23);
        high = vec3(1., .39, .35);
    } else if (Voice > .5) {
        low = vec3(.29, .13, .60);
        high = vec3(.81, .55, 1.);
    }
    float phase = pixel.y + floor(Beat * 12.) + floor(pixel.x * .5);
    float tone = .54 + .25 * (1. - pixel.y / 76.) + .16 * sin(phase * .24);
    vec3 base = mix(low, high, floor(tone * 6.) / 6.);
    float band = mod(phase, 36.);
    if (band < 10. && mod(band, 2.) == 0.) base = mix(base, vec3(1., .95, .84), .32);
    if (pixel.x == 1.) base = mix(base, vec3(1.), .3);
    if (pixel.x == 5.) base *= .69;
    fragColor = vec4(base, 1.);
}
