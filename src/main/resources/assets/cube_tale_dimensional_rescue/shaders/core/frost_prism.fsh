#version 150

uniform float FrostTime;
in vec4 tint;
in vec2 uv;
out vec4 fragColor;

const vec3 snow = vec3(.92, .997, 1.);
const vec3 deep = vec3(.043, .119, .391);

float band(float x, float width) {
    return 1. - smoothstep(width * .42, width, abs(x));
}

float hash(vec2 p) {
    vec3 p3 = fract(p.xyx * vec3(.1031, .1030, .0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

// Facets share the same diagonal on both sides of a vertex. The light moves; the ice stays anchored.
vec2 fissure(vec2 p) {
    p.x += p.y * .38;
    vec2 cell = floor(p);
    vec2 f = fract(p);
    float diagonal = hash(cell) > .5 ? f.x - f.y : f.x + f.y - 1.;
    float tone = hash(cell + step(0., diagonal) * 13.);
    float d = min(abs(diagonal), min(min(f.x, 1. - f.x), min(f.y, 1. - f.y)));
    return vec2(tone, band(d, .035) * smoothstep(.33, .88, tone));
}

// Only radial position selects the colour bands. Motion, forks and taper belong to the mesh.
vec4 frostBlade(vec2 v, float kind) {
    float x = v.x, y = v.y;
    // Red is the interpolated energy of this angular sample, shared with the mesh and halo.
    float energy = tint.r;
    float start = smoothstep(0.,.093,x) * energy;
    vec3 violet = vec3(.62,.20,1.);
    vec3 blue = vec3(.105,.52,1.);
    if (kind > 8.5) {
        // Narrow halo outside the white lip. The solid wedge ends exactly at the strike radius.
        return vec4(mix(snow,blue,y), start*.57*exp(-3.*y)*(1.-smoothstep(.65,1.,y)));
    }
    if (!gl_FrontFacing) discard;
    float heat = smoothstep(.28,.82,x+.08*tint.g);
    float ice = smoothstep(.10,.95,y);
    float streak = band(y-.44,.040) + .72*band(y-.62,.017) + .61*band(y-.875,.020);
    vec3 pigment = mix(violet,blue,smoothstep(.26,.79,y));
    vec3 col = mix(vec3(.025,.043,.123),pigment,smoothstep(.06,.53,y+.24*heat));
    float rim = band(1.-y,.052+.045*heat);
    float sheen = smoothstep(.59,.92,x) * smoothstep(.13,.84,y);
    col = mix(col,snow,clamp(.39*streak + .22*ice*heat + .78*sheen + rim,0.,1.));
    col = mix(col,blue,.18*band(y-.73,.052));
    float alpha = clamp(.48+.39*ice+.27*heat+.24*streak+rim,0.,1.);
    if (kind > 7.5) {
        // Height on a real side wall, independent of view angle and screen resolution.
        float h = tint.b;
        vec3 side = mix(violet,blue,smoothstep(.04,.78,h));
        side = mix(side,snow,.85*band(h-.76,.18)+.24*y);
        col = mix(col,side,.87*band(h-.5,.7));
        alpha = max(alpha,.81);
    }
    // Withdraw violet first and let a thin, cooler cutting edge linger.
    float core = smoothstep(.1,.84,y);
    float pigmentAlpha = mix(smoothstep(.18,1.,energy),1.,core);
    return vec4(col * mix(.52,1.,energy), start*alpha*pigmentAlpha);
}


void main() {
    // U is split into disjoint two-unit intervals to keep all shapes in a single batch.
    float kind = floor((uv.x + .25) * .5);
    vec2 v = vec2(uv.x - 2. * kind, uv.y);
    vec2 p = 2. * v - 1.;
    float t = FrostTime;
    float a = 0.;
    vec3 c = tint.rgb;
    if (kind < .5) {
        vec2 veins = fissure(v * vec2(24., 3.2));
        float sweep = .5 + .5 * cos(21. * v.x - 8. * t + veins.x * 1.8);
        float rim = band(v.y - .78, .052 + .021 * sweep);
        float echo = band(v.y - .58 - sin(28. * v.x - 4. * t) * .035, .018);
        float glow = exp(-abs(v.y - .78) * 7.2);
        a = (rim + glow * .91 + echo * .65 + v.y * (.53 + .39 * veins.y))
            * smoothstep(.01, .19, v.y) * (1. - smoothstep(.815, 1., v.y));
        c = mix(deep, c, .28 + veins.x * .31 + sweep * .22);
        c = mix(c, snow, clamp(rim + .64 * veins.y + glow * .31, 0., 1.));
    } else if (kind < 2.5) {
        float s = sin(v.x * 19. - t * 2.) + .5 * sin(v.x * 42. + t * 3.);
        float curtain = .51 + .38 * cos(201. * v.x + s * 2. + t);
        float peak = .73 + .154 * s;
        float light = 1. - smoothstep(0., peak, v.y);
        a = light * (.47 + curtain * .54) + .4 * band(v.y - .035, .06);
        c = mix(deep, c, .86 - v.y * .53 + curtain * .16);
        c = mix(c, snow, band(v.y - .032,.086) * .82);
    } else if (kind < 3.5) {
        float r = length(p);
        float ray = 1. - smoothstep(0., .07, min(abs(p.x), abs(p.y)) * (1. + r * 8.));
        float sparkle = ray * (1. - smoothstep(.06, .98, r));
        a = sparkle + exp(-r * 4.6) * .74 + band(r,.137);
        c = mix(c, snow, clamp(sparkle + band(r,.25),0.,1.));
    } else if (kind < 4.5) {
        float core = band(p.y, .133);
        float spark = .78 + .22 * sin(v.x * 34. - t * 11.);
        a = (exp(-abs(p.y) * 4.7) * .97 + core) * spark;
        c = mix(c, snow, core);
    } else if (kind > 6.5) {
        vec4 blade = frostBlade(v,kind);
        c = blade.rgb;
        a = blade.a;
    } else if (kind > 5.5) {
        float edge = smoothstep(0., .38, v.x) * (1. - smoothstep(.68, 1., v.x));
        float y = p.y + .18 * sin(6.5 * v.x - 2.1 * t) + .08 * sin(12. * v.x - 3.3 * t);
        float w = .25 + .6 * pow(v.x, 2.);
        vec2 cell = floor(vec2(13. * v.x - 17. * t, y * 13.));
        float streak = smoothstep(.82, 1., hash(cell));
        float dust = (1. - smoothstep(.03, w, abs(y))) * (.17 + .21 * hash(cell));
        a = edge * (dust + streak * (1. - smoothstep(.1, .9, abs(y))) * .69
                + .46 * band(y + .07, .043) + .21 * band(y - .19, .024));
        c = mix(c, snow, .58 + .42 * streak);
    } else {
        vec2 veins = fissure(v * vec2(2.9,6.1));
        float ridge = max(band(p.x,.137), band(abs(p.x) - .957,.098));
        float shine = band(v.y - fract(t * .46), .19);
        c = mix(deep, c, .12 + .4 * v.y + .4 * veins.x);
        c = mix(c, snow, min(1., .67 * ridge + .28 * shine + .28 * veins.y + .45 * pow(v.y, 4.)));
        a = .7 + .24 * ridge + .32 * veins.y;
    }
    float opacity = clamp(a, 0., 1.) * tint.a;
    if (opacity < .012) discard;
    fragColor = vec4(c, opacity);
}
