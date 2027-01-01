#version 150

uniform float SoulTime;
uniform sampler2D Sampler0;
in vec2 uv;
in vec4 tint;
out vec4 fragColor;

const float tau = 6.2831853;
const vec3 light = vec3(.95,1.,1.);
const vec3 ink = vec3(.042,.025,.116);
const vec3 frost = vec3(.21,1.,.84);
const vec3 brass = vec3(1.,.60,.105);
const vec3 moon = vec3(.86,.80,1.);
const vec3 dusk = vec3(.51,.34,.82);

// The lower bound on the footprint keeps narrow highlights continuous in shallow views.
float stroke(float d, float width) {
    float aa = clamp(.63*fwidth(d), .0007, .04);
    return 1.-smoothstep(width-aa,width+aa,abs(d));
}
float sat(float x) { return clamp(x,0.,1.); }
float sq(float v) { return v*v; }
float cell(float phase) { return abs(fract(phase+.5)-.5); }
float gleam(float d, float falloff) { return exp(-abs(d)*falloff); }

// x follows the sweep, y crosses the bevel from the dark spine to the edge.
// The cross section and separated tips come from the mesh; no view-dependent thickness.
vec4 crescent(int mode, float x, float y, float t) {
    float spectral = step(tint.g,tint.b)*step(tint.r,tint.b);
    float gold = step(.9,tint.r)*step(tint.b,.6);
    vec3 edge = tint.rgb;
    vec3 heart = mix(vec3(.008,.29,.58),vec3(.33,.045,.71),spectral);
    heart = mix(heart,vec3(.57,.14,.52),gold);
    float pulse = .5+.5*cos(20.*x-49.*t);
    float flash = pow(.5+.5*cos(9.*x-31.*t),6.);
    if (mode == 9) {
        return vec4(mix(light,edge,smoothstep(0.,.38,y)),.74*exp(-4.4*y)*(1.-smoothstep(.6,1.,y)));
    }
    if (mode == 10 || mode == 15) {
        // Fine filaments flow lengthwise, leaving the inside of the arc transparent.
        float s = 2.*x-1.;
        float path = y+.026*sin(13.*x-17.*t)+.011*sin(17.*x+13.*t);
        float ribbon = .5+.5*cos(7.*x+11.*t-2.*y);
        float silk = gleam(path-.092,24.)+.46*gleam(path-.19,37.);
        vec3 c = mix(heart,edge,.27+.36*ribbon+.29*silk);
        float value = (.27+.47*silk)*(1.-smoothstep(.015,.63-.23*s*s,y));
        if (mode == 15) {
            float gap = y-.345-.53*s*s;
            float echo = (.96+.15*ribbon)*(stroke(gap,.014)+.75*gleam(gap,15.));
            vec3 tail = mix(vec3(.48,.12,.96),brass,gold);
            c = mix(c,tail,smoothstep(.1,.59,y));
            c = mix(c,mix(edge,light,.53),sat(echo));
            value += (.68*echo+.33*gleam(gap-.097,9.))*(1.-smoothstep(.27,.64,abs(s)));
        }
        return vec4(c,value);
    }
    if (!gl_FrontFacing) discard;
    if (mode == 8 || mode == 17) {
        vec3 side = mix(ink,heart,smoothstep(.04,.78,y));
        side = mix(side,edge,.52*gleam(y-.71,5.)+.41*gleam(y-.17,12.));
        side = mix(side,light,sat(.75*stroke(y-.77,.058)+.31*flash+.55*smoothstep(.72,.98,abs(2.*x-1.))));
        side += edge*(.08+.18*gleam(y-.38,9.));
        // The internal facets meet at the fork. Fade their reflections in only as the gap opens.
        float exposure = mode==17 ? smoothstep(.47,.656,abs(2.*x-1.)) : 1.;
        return vec4(side,.98*exposure);
    }
    float heat = smoothstep(.30,.95,abs(2.*x-1.));
    float ridge = .51+.031*sin(11.*x+11.*t);
    float glint = .42*stroke(y-ridge,.017)+.36*stroke(y-.72,.01)+.53*stroke(y-.18,.012);
    float silk = sq(.5+.5*cos((y+.021*sin(20.*x-9.*t))*81.));
    vec3 c = mix(ink,heart,smoothstep(.025,.63,y));
    c = mix(c,edge,smoothstep(.37,.92,y));
    c *= .82+.14*pulse+.13*silk+.34*stroke(y-.54,.09);
    c = mix(c,light,sat(glint+.19*flash+(.28+.59*heat)*smoothstep(.32,.97,y)));
    c = mix(c,light,max(stroke(1.-y,.069+.024*pulse),.89*gleam(y-.92,11.)));
    c = mix(c,mix(edge,light,.82),smoothstep(.6,.86,abs(2.*x-1.))*(.35+.65*y));
    return vec4(c,.84+.16*smoothstep(.05,.51,y));
}

// A fluted surface with a lit rim, recessed bands and diamond-shaped reliefs.
// Height is continuous from the lip to the crown; the pattern survives pendulum rotation.
vec4 bell(float x, float y, float t) {
    float a = x*tau;
    float key = .5+.5*cos(a+1.23);
    float flute = .5+.5*cos(12.*a);
    float shine = pow(.5+.5*cos(3.*a+sin(17.*t)*.35),7.);
    float lip = stroke(y-.047,.038)+stroke(y-.858,.026)+stroke(y-.97,.035);
    float ridge = stroke(y-.135,.011)+stroke(y-.211,.014)+stroke(y-.741,.013);
    float bevel = gleam(y-.153,36.)+gleam(y-.725,35.);
    float h = abs(y-.45);
    float cut = cell(x*12.)*2.;
    float etch = stroke(cut*.68+4.5*h-.58,.044)+stroke(cut*.68+4.5*h-.82,.025);
    float pin = stroke(cut*.62+4.6*h,.21);
    float thread = stroke(1.-cut,.032)*smoothstep(.18,.3,y)*(1.-smoothstep(.62,.75,y));
    // Smoked indigo metal, with small traces of warm inlay left at the hour cuts.
    vec3 base = mix(vec3(.029,.018,.084),vec3(.135,.093,.265),key);
    base = mix(base,vec3(.39,.24,.56),sat(.43*shine+.19*flute+.37*bevel));
    base *= .62+.34*key+.22*shine+.12*flute;
    float trim = sat(lip+ridge+.86*etch+.61*thread);
    vec3 c = mix(base,mix(dusk,moon,.21+.71*shine),trim);
    c = mix(c,mix(vec3(.43,.73,.78),moon,flute),pin);
    c += vec3(.83,.59,.38)*(.16*bevel+.18*gleam(y-.06,36.)) + dusk*.12*shine;
    // This lathe winds inwards. The distant wall should not superimpose a second engraving.
    if (gl_FrontFacing) return vec4(mix(ink,base,.43),.21+.21*lip);
    return vec4(c,.80+.20*sat(trim+pin));
}

vec4 orbit(int kind, float x, float y, float t) {
    float a=tau*x;
    vec3 base=tint.rgb;
    float chase=pow(.5+.5*cos(4.*a-18.*t),4.);
    float rim=stroke(y-.93,.019)+.59*stroke(y-.82,.007);
    float outer=gleam(y-.93,15.);
    if (kind==12) {
        // Sixty minute cuts, twelve separate hour markers, a narrow braided inner band.
        float mark=cell(60.*x);
        float hour=cell(12.*x);
        float ticks=stroke(mark,.045)*stroke(y-.741,.057);
        float index=stroke(hour,.036)*stroke(y-.734,.103);
        float relief=stroke(3.4*hour+abs(y-.418)*3.25-.51,.045);
        float braid=stroke(y-.22-.073*abs(sin(24.*a)),.009);
        float ring=stroke(y-.175,.013)+stroke(y-.61,.009);
        float markings=sat(rim+ticks+index+ring+relief);
        vec3 c=mix(ink,base,.23+.44*outer+.14*chase);
        c=mix(c,mix(base,moon,.24+.54*chase),markings);
        return vec4(c,.88*markings+.18*outer+.32*braid+.115*stroke(y-.52,.395));
    }
    if (kind==13) {
        // Eight tapered currents winding inwards. A darker shelf separates the boundary from the floor.
        float lane=fract(8.*x-.34*y+.09*sin(4.*a+5.*t)+t*2./tau);
        float end=smoothstep(.08,.35,lane)*(1.-smoothstep(.78,.98,lane));
        float v=y-.4-.14*sin(tau*lane);
        float sweep=(stroke(v,.035*end)+.32*gleam(v,12.))*end;
        float crest=stroke(cell(32.*x-.83*y)-.32,.035)*stroke(y-.754,.065);
        float knot=stroke(3.4*cell(8.*x)+abs(y-.55)*1.77-.48,.032);
        float line=sat(rim+crest+.92*knot+stroke(y-.14,.011));
        vec3 c=mix(ink,base,sat(.43+line+sweep));
        return vec4(mix(c,light,.59*line*chase),.87*line+.76*sweep+.28*outer+.1*stroke(y-.52,.4));
    }
    float tick=stroke(cell(24.*x),.08)*stroke(y-.69,.091);
    float petal=stroke(y-.36-.22*abs(sin(4.*a)),.021);
    float glow=sat(rim+.73*tick+.72*petal+.8*stroke(y-.26,.018));
    return vec4(mix(base,light,.69*chase+.17*glow),glow+.27*outer);
}

// Single contact flare shared by the two mirror edges. The rays narrow and fade
// along their length instead of ending on the sides of a rectangular ribbon.
vec4 crossing(vec2 p) {
    vec2 q = p * vec2(1.,.78);
    float r = length(q);
    float width = max(0.,1.-r*1.29);
    float edge = abs(q.x)-.81*abs(q.y);
    float taper = 1.-smoothstep(.26,.77,r);
    float x = taper*(stroke(edge,.014*width)+.62*gleam(edge,29.+64.*r));
    float line = (1.-smoothstep(.21,1.,r))*(stroke(q.y,.005*width)+.72*gleam(q.y,48.));
    float lens = exp(-5.*abs(q.x)-19.*abs(q.y));
    float heart = abs(q.x)+.71*abs(q.y);
    float core = 1.-smoothstep(.027,.104,heart);
    vec3 split = mix(frost,vec3(.70,.42,1.),smoothstep(-.16,.16,q.x*q.y*2.));
    vec3 color = mix(split,light,sat(1.7*core+.78*lens+.27*line+.28*x));
    return vec4(color,sat(x+.94*line+1.6*core+.71*lens+.61*exp(-7.*r)));
}

void main() {
    int kind = int(floor((uv.x+.25)*.5));
    vec2 v = vec2(uv.x-2.*float(kind),uv.y);
    vec2 p = 2.*v-1.;
    float x=v.x, y=v.y, t=SoulTime;
    vec4 f = vec4(tint.rgb,1.);
    if (kind==1) {
        float core=stroke(p.y,.105);
        f.rgb=mix(f.rgb,light,.44*core);
        f.a=core*.6+gleam(p.y,4.9)*.96;
    } else if (kind==2) {
        float d=length(p);
        float rays=gleam(min(abs(p.x),abs(p.y))*(1.+d*7.),14.);
        f.rgb=mix(f.rgb,light,sat(1.-3.*d+.57*rays));
        f.a=(1.-smoothstep(.16,1.,d))*(rays+.86*exp(-4.7*d)+.6*stroke(d,.094));
    } else if (kind==3) {
        f.rgb=mix(f.rgb,light,.68*stroke(y-.91,.025));
        f.a=.79*stroke(y-.91,.021)+.92*gleam(y-.91,11.)+.49*stroke(y-.64,.009)
                +.21*pow(y,2.)*(.5+.5*sin(23.*tau*x-36.*t));
    } else if (kind==5) {
        float vein=stroke(y-.47,.033)+.62*stroke(y-.87,.021);
        float barbs=stroke(cell(9.*x-.75*abs(p.y)),.072)*smoothstep(.27,.81,abs(p.y));
        float sheen=gleam(y-.47,6.)+.57*gleam(y-.93,10.);
        f.rgb=mix(tint.rgb*.48,tint.rgb,.42+.49*x+.16*y);
        f.rgb=mix(f.rgb,light,sat(.48*sheen+.47*vein+.39*x*x));
        f.a=.52+.33*sheen+.26*vein-.41*barbs;
    } else if (kind==6) {
        f=bell(x,y,t);
    } else if ((kind>=7 && kind<=10) || kind==15 || kind==17) {
        f=crescent(kind,x,y,t);
        f.a*=smoothstep(.64,2.26,1./gl_FragCoord.w);
    } else if (kind==11) {
        float thread=sin(92.*x+sin(17.*x+9.*t)*3.-16.*t+4.*y);
        float crown=.53+.21*sin(20.*x+12.*t)+.12*thread;
        f.rgb=mix(tint.rgb,light,.61*gleam(y,14.)+.18*thread*thread);
        f.a=(.42+.22*thread+.24*sin(39.*x+5.*y-13.*t))*(1.-smoothstep(.0,crown+.19,y))+.52*gleam(y,23.);
    } else if (kind==16) {
        vec4 mask=texture(Sampler0,v);
        float wash=.5+.5*cos(10.*length(p)-23.*t);
        f.rgb=mix(tint.rgb*mask.r,light,(.28+.31*wash)*smoothstep(.81,.98,mask.r));
        f.a=mask.a*(.79+.21*wash);
    } else if (kind==20) {
        float r=abs(p.y);
        float line=stroke(r,.049)+.56*stroke(r,.13)*(1.-.62*x);
        float satellite=.52*stroke(r-.42-.14*x,.032)*(1.-x);
        float halo=gleam(r,3.55);
        f.rgb=mix(vec3(.83,.004,.072),vec3(1.,.086,.11),halo);
        f.rgb=mix(f.rgb,vec3(1.,.82,.66),sat(.76*line+.31*satellite)*pow(1.-x,.58));
        f.a=(1.-smoothstep(.72,1.,r))*pow(1.-x,.84)*(line+satellite+.88*halo+.09);
    } else if (kind==19) {
        // Eclipse's inner edge in motion. x is the age of the sample and y follows the hook.
        float front=1.-smoothstep(.0,.11,x);
        float taper=smoothstep(.0,.028,y)*(1.-smoothstep(.59,1.,y+.28*x));
        float tip=stroke(y-.075-.033*x,.021)+.47*gleam(y-.075-.033*x,32.);
        float silk=.74*stroke(y-.29-.055*x,.011)+.38*stroke(y-.47+.075*x,.009);
        float line=stroke(x-.021,.015)*(1.-smoothstep(.05,.83,y));
        float glow=gleam(y-.12,4.);
        vec3 red=mix(vec3(.46,.002,.053),vec3(1.,.025,.11),sat(1.-x+.17*glow));
        f.rgb=mix(red,vec3(1.,.46,.36),sat(.75*tip+.59*line+.39*silk+.16*front));
        f.a=taper*pow(max(1.-x,0.),1.35)*(.29+.46*glow+.44*front+tip+silk+line);
    } else if (kind==18) {
        f=crossing(p);
    } else if (kind==21) {
        // A translucent, depth-tested floor beneath the clock. Keep the terrain visible.
        float r=length(p);
        if (r>=1.) discard;
        float angle=atan(p.y,p.x+.000001);
        float strand=sin(6.*angle-10.*r+5.*t+.53*sin(3.*angle+8.*t));
        float fold=pow(.5+.5*strand,4.)*smoothstep(.17,.73,r);
        float tide=.5+.5*cos(18.*r-9.*t+.73*strand);
        vec3 shade=mix(vec3(.026,.018,.092),vec3(.18,.084,.275),.71*fold+.16*tide);
        float rim=smoothstep(.67,.91,r);
        f=vec4(shade,(.44+.21*rim+.12*fold)*(1.-smoothstep(.96,1.,r)));
    } else if (kind==22) {
        // Drifting hollow faces in a dark mist. UV height grows from the ragged hem upwards.
        float drift = .17*sin(7.*y+13.*t)+.08*cos(11.*y-19.*t);
        float side = abs(p.x+drift*(1.-y));
        float wisps = .5+.5*sin(17.*p.x+3.*sin(7.*y+17.*t)+11.*t);
        float hem = .06+.19*wisps;
        float hood = length(vec2(side*1.3,(y-.68)*3.15));
        float body = (1.-smoothstep(.33,.80,side))*smoothstep(hem,hem+.28,y)
                     *(1.-smoothstep(.6,.87,y));
        float face = 1.-smoothstep(.35,.70,hood);
        float socket = length(vec2((side-.18)*8.,(y-.71)*17.));
        float eyes = 1.-smoothstep(.33,.95,socket);
        float opening = 1.-smoothstep(.38,.96,length(vec2(side*8.,(y-.60)*14.)));
        vec3 ink = mix(tint.rgb*.21,tint.rgb,.65*wisps+.25*y);
        ink = mix(ink,vec3(.018,.022,.064),max(face,opening));
        f = vec4(mix(ink,vec3(.54,1.,.91),eyes),
                 max(.76*body,1.-smoothstep(.54,.92,hood)));
    } else if (kind==23) {
        float fold=sin(18.*y+sin(11.*x-8.*t)*2.+17.*t);
        float fray=smoothstep(.05,.31,x)*(1.-smoothstep(.53+.12*fold,1.,x));
        f=vec4(tint.rgb*(.80+.21*fold),fray*(1.-smoothstep(.33,1.,abs(p.y)))*.87);
    } else if (kind>=12) {
        f=orbit(kind,x,y,t);
    }
    float alpha=sat(f.a)*tint.a;
    if (alpha<.008) discard;
    fragColor=vec4(f.rgb,alpha);
}
