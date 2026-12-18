#version 150
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform float Clock;
in vec3 direction;
out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * vec3(.1337,.1573,.1136));
    p += dot(p, p.yzx + 19.71);
    return fract((p.x+p.y)*p.z);
}

float field(vec3 p) {
    vec3 q = floor(p), t = smoothstep(vec3(0), vec3(1), fract(p));
    vec3 x = vec3(1,0,0), y = x.zxy, z = x.yzx;
    return mix(mix(mix(hash(q),hash(q+x),t.x),mix(hash(q+y),hash(q+y+x),t.x),t.y),
               mix(mix(hash(q+z),hash(q+z+x),t.x),mix(hash(q+z+y),hash(q+1.),t.x),t.y),t.z);
}

void main() {
    vec3 d = normalize(direction);
    vec3 p = d * 4.3 + vec3(.16*cos(6.283185*Clock),.16*sin(6.283185*Clock),3.7);
    float cloud = .56*field(p) + .28*field(2.15*p) + .12*field(5.1*p) + .04*field(11.*p);
    vec3 veil = vec3(.054,.019,.105) + smoothstep(.28,.8,cloud)*vec3(.27,.064,.39);
    vec2 uv = d.xy + vec2(.38,-.29)*d.z;
    vec3 color = veil + texture(Sampler0,uv).rgb * vec3(.13,.06,.26);
    // Project alternating planes to avoid a pinched pole. Integral UV drift wraps every 24k game ticks.
    for (int i=0; i<10; i++) {
        float n = float(i+1);
        float a = n*(2.12*n+.71);
        vec3 axis = i%3==0 ? d : (i%3==1 ? d.yzx : d.zxy);
        vec2 pos = mat2(cos(a),sin(a),-sin(a),cos(a))*axis.xy*(1.85-.13*n);
        float light = texture(Sampler1,pos + vec2(17./n,Clock*(n+2.))).r;
        light *= 1.6*smoothstep(.14,.70,abs(axis.z));
        color += light*mix(vec3(.035,.21,.24),vec3(.26,.12,.44),fract(.37*n));
    }
    fragColor = vec4(color,1.);
}
