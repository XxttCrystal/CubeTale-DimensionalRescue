#version 150
uniform vec2 CanvasSize;
uniform float Seconds;
uniform float NativeWindow;
uniform float LoadProgress;
uniform sampler2D Sampler0;
out vec4 fragColor;

float seed(vec2 cell) {
    vec3 mixed = fract(vec3(cell.xyx) * vec3(.1031,.1030,.0973));
    mixed += dot(mixed, mixed.yzx + 33.33);
    return fract((mixed.x + mixed.y) * mixed.z);
}
float dust(vec2 point) {
    vec2 cell = floor(point), blend = fract(point);
    blend = blend * blend * (3.0 - 2.0 * blend);
    return mix(mix(seed(cell),seed(cell+vec2(1,0)),blend.x),mix(seed(cell+vec2(0,1)),seed(cell+1.0),blend.x),blend.y);
}
float clouds(vec2 point) {
    float sum = 0.0, gain = .52;
    for (int octave=0; octave<5; octave++) { sum += gain*dust(point); point = mat2(1.64,-1.18,1.18,1.64)*point+9.72; gain *= .5; }
    return sum;
}
vec3 stars(vec2 point, float density, float salt, float threshold, float radius) {
    vec2 grid = point * density + salt, cell = floor(grid);
    float roll = seed(cell);
    if (roll < threshold) return vec3(0);
    vec2 delta = fract(grid) - (.2+.6*vec2(seed(cell+13.7),seed(cell-9.3)));
    float size = radius*(.6+.9*seed(cell+4.2));
    float distanceToStar=length(delta), aa=max(.007,density/CanvasSize.y);
    float core=1.0-smoothstep(size-aa,size+aa,distanceToStar);
    float bloom=exp(-distanceToStar*13.0/max(.3,12.0*size));
    float flare=0.0;
    if (roll>.97 && density<24.0) flare=.35*exp(-min(abs(delta.x),abs(delta.y))*145.0)*exp(-distanceToStar*8.0);
    vec3 tint=mix(vec3(.46,.66,1.0),vec3(1.0,.82,.68),seed(cell+2.4));
    return tint*(core*(.65+.32*roll)+bloom*.42+flare)*(.9+.1*sin(Seconds*.55+roll*280.0));
}
void main() {
    vec2 uv=vec2(gl_FragCoord.x,CanvasSize.y-gl_FragCoord.y)/CanvasSize;
    if (NativeWindow>.5) uv.y = gl_FragCoord.y / CanvasSize.y;
    float aspect=CanvasSize.x/CanvasSize.y;
    vec2 point=vec2(uv.x*aspect,uv.y);
    vec2 edgeDistance=min(uv,1.0-uv)*vec2(aspect,1.0);
    float nearEdge=min(edgeDistance.x,edgeDistance.y);
    float along=edgeDistance.x<edgeDistance.y?point.y:point.x;
    float cell=floor(along*76.0);
    float beat=Seconds*.56+seed(vec2(cell,1.2));
    float jag=mix(seed(vec2(cell,floor(beat))),seed(vec2(cell,floor(beat)+1.0)),smoothstep(.72,1.0,fract(beat)));
    float boundary=.022+floor(jag*4.0)*.007;
    if (nearEdge < boundary) {
        if (NativeWindow<.5) discard;
        vec3 portal=vec3(.008,.018,.036);
        for(int layer=0;layer<7;layer++){
            float depth=float(layer)+1.0;
            vec2 drift=mat2(.8,-.6,.6,.8)*point*(105.0+24.0*depth)+vec2(Seconds*.28/depth,depth*37.0);
            portal+=pow(seed(floor(drift)),16.0)*vec3(.055,.21,.235)*(1.0-.075*depth);
        }
        fragColor=vec4(portal,1.0); return;
    }
    vec2 flow=point+vec2(Seconds*.0011,0);
    float ridge=uv.y-(.89-.73*uv.x+.075*sin(uv.x*6.7));
    float warped=ridge+(clouds(flow*3.0+2.4)-.5)*.27;
    float belt=exp(-warped*warped*47.0);
    float lace=clouds(flow*11.0+clouds(flow*3.8)*2.9);
    float plume=belt*smoothstep(.26,.78,lace);
    float lane=exp(-abs(warped+.016*sin(point.x*15.0))*(40.0+18.0*lace));
    vec3 sky=vec3(.013,.019,.049)+clouds(flow*3.3)*vec3(.018,.024,.054);
    vec3 mist=mix(vec3(.10,.23,.40),vec3(.39,.16,.42),smoothstep(.16,.89,uv.x+.30*lace));
    sky+=mist*plume*(1.0-.60*lane)+vec3(.21,.26,.40)*belt*pow(lace,5.0);
    sky+=stars(flow,105.0,73.0,.43,.055)*(.38+.62*belt);
    sky+=stars(point+vec2(Seconds*.0018,0),45.0,29.0,.69,.040)*.78;
    sky+=stars(point+vec2(Seconds*.0028,0),13.0,11.0,.81,.020);
    sky*=mix(.66,1.0,smoothstep(.28,.72,uv.x));
    sky+=vec3(.09,.20,.32)*exp(-max(0.0,nearEdge-boundary)*340.0);
    if (NativeWindow>.5) {
        ivec2 labelSize=textureSize(Sampler0,0);
        vec2 origin=floor((CanvasSize-vec2(labelSize)-vec2(0.,12.))*.5);
        ivec2 labelPixel=ivec2(floor(uv*CanvasSize)-origin);
        if(all(greaterThanEqual(labelPixel,ivec2(0)))&&all(lessThan(labelPixel,labelSize))) sky=mix(sky,vec3(.83,.91,1.0),texelFetch(Sampler0,labelPixel,0).a);
        vec2 bar=(point-vec2(aspect*.5-.23,(origin.y+float(labelSize.y)+7.)/CanvasSize.y))/vec2(.46,.004);
        if(all(greaterThanEqual(bar,vec2(0)))&&all(lessThan(bar,vec2(1)))) {
            float barFill=LoadProgress<0.0?1.0-smoothstep(.035,.15,abs(bar.x-fract(Seconds*.22))):step(bar.x,LoadProgress);
            sky=mix(vec3(.12,.17,.28),vec3(.48,.71,.90),barFill);
        }
    }
    fragColor=vec4(sky,1.0);
}
