#version 150
uniform float ManaTime;
uniform float ManaFill;
uniform float Spectral;
uniform float Afterglow;
in vec2 texCoord;
out vec4 fragColor;

float grain(vec2 p) {
    return fract(sin(dot(p, vec2(41.7, 79.3))) * 7359.44);
}
void main() {
    vec2 p = floor(texCoord * vec2(6.0,76.0));
    float h = (75.5-p.y)/76.0;
    float n = grain(p);
    float flow = 0.5 + 0.5*sin(p.y*.32 + p.x*.43 + ManaTime*2.8);
    vec3 base = mix(vec3(.08,.22,.29),vec3(.16,.10,.32),Spectral);
    vec3 shine = mix(vec3(.31,.97,.78),vec3(.69,.52,1.),Spectral);
    float mixLevel = clamp(.28 + .36*h + .27*flow + .18*n,0.,1.);
    vec3 color = mix(base,shine,mixLevel);
    // Stagger the carved eyes and open mouths in the drifting sand.
    float scroll = p.y + floor(ManaTime*3.);
    float row = mod(scroll,15.);
    float x = abs(p.x-2.5+(mod(floor(scroll/15.),2.)-.5));
    float face = smoothstep(.24,.86,flow);
    if ((x==1. && (row==3. || row==4.)) || (x==0. && row>=6. && row<=8.))
        color = mix(color,base*.45,.52+.42*face);
    if ((x==2. && row>=3. && row<=5.) || (x<2. && row==2.))
        color += .12*face;
    color *= p.x==0. ? 1.26 : (p.x==5. ? .67 : 1.);
    if (h>ManaFill) {
        float fade = clamp((Afterglow-h)/max(.013,Afterglow-ManaFill),0.,1.);
        if (n>fade) discard;
        fragColor=vec4(mix(shine,vec3(1.),n),.24+.64*fade);
    } else {
        float crest=1.-smoothstep(.0,.036,abs(h-ManaFill));
        fragColor=vec4(min(color+crest*.28,vec3(1.)),1.);
    }
}
