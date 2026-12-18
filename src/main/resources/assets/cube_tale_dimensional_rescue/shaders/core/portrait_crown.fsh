#version 150
uniform sampler2D Sampler0;
uniform float Seconds;
uniform float Opacity;
in vec2 texCoord0;
out vec4 fragColor;
const float TAU=6.2831853;
float gauss(float d,float r){return exp(-d*d/(r*r));}
float star(vec2 p,float s){
    p=abs(p)/s;
    return exp(-length(p)*1.9)+.67*exp(-p.x*.37-p.y*6.)+.82*exp(-p.y*.26-p.x*6.);
}
float turn(float x){return fract(x+.5)-.5;}
float pulse(float phase,float when,float width){return gauss(turn(phase-when),width);}
float hash(vec2 p){return fract(sin(dot(p,vec2(13.31,84.33)))*4571.);}
void main(){
    // Packed mask: line, silhouette, narrow and wide glow. Sample across the pixel at small GUI sizes.
    vec2 st=texCoord0;
    vec2 p=st*vec2(941.,1160.);
    vec2 d=fwidth(st)*.25;
    vec4 m=.25*(texture(Sampler0,st+d)+texture(Sampler0,st-d)
              +texture(Sampler0,st+vec2(d.x,-d.y))+texture(Sampler0,st+vec2(-d.x,d.y)));
    float phase=(Seconds-2.4)/8.;
    float angle=phase*TAU;
    float fade=smoothstep(0.,.65,Seconds);
    float reveal=Seconds*695.-170.-p.y-.25*abs(p.x-496.);
    float show=smoothstep(-125.,65.,reveal);
    float front=gauss(reveal,74.);
    vec2 q=p-vec2(496,227);
    float r=length(q), u=atan(q.x,-q.y)/TAU;
    vec3 blue=vec3(.30,.56,1.);
    vec3 violet=vec3(.55,.33,1.);
    vec3 ice=vec3(.69,.90,1.);
    float shaft=clamp(dot(p-vec2(292,593),vec2(-272,541))/366665.,0.,1.);
    float blade=1.-smoothstep(18.,48.,length(p-mix(vec2(292,593),vec2(20,1134),shaft)));
    float sword=pulse(phase,.43+.25*shaft,.052)*blade;
    float wave=pulse(phase,.04+.59*length(q+vec2(0,180))/1200.,.073);
    float crown=pulse(phase,.04,.064);
    float brooch=pulse(phase,.22,.053);
    float gem=pulse(phase,.426,.046);
    float tail=pulse(phase,.69+.215*clamp((p.x-550.)/420.,0.,1.),.067)*smoothstep(460.,940.,p.y);
    float light=.52*wave+1.12*sword+tail+.82*front;
    float radius=164.+2.8*sin(angle);
    float surround=gauss(r,288.);
    // Track transmission separately so portal and nebula remain live under the figure.
    float transmission=1.-.51*surround*fade;
    vec3 bg=vec3(.015,.02,.052)*surround*fade;
    vec3 ornament=mix(blue,vec3(.80,.65,1.),.5+.5*sin(u*TAU+angle));
    float f=abs(turn(u));
    float arc=(1.-smoothstep(.28,.48,f))*smoothstep(.012,.046,f);
    float glyph=abs(turn(u*64.-phase));
    float ticks=(1.-smoothstep(.015,.082,glyph))*(1.-smoothstep(1.5,3.,abs(r-radius-6.)));
    float ring=gauss(r-radius,1.05)*.77+.23*gauss(r-radius,6.)+.4*ticks;
    ring+=gauss(r-radius-13.,.90)*smoothstep(.03,.1,f)*(1.-smoothstep(.134,.174,f))*.76;
    float mark=abs(abs(q.x)-radius);
    ring+=gauss(abs(q.y)*.59+mark-7.,1.35);
    float drift=angle+.9;
    vec3 sky=bg+fade*(ornament*(arc*ring*(.62+.3*cos(2.*TAU*u-drift))+.245*gauss(r,184.))
             +.08*violet*gauss(r-175.,45.));
    float shadow=m.g*smoothstep(-200.,30.,reveal);
    vec3 body=vec3(.011,.018,.061)+.115*bg+.04*violet*st.y+
        .052*blue*gauss(p.x-485.,110.)*gauss(p.y-280.,400.);
    vec2 grid=p/59.;
    float salt=hash(floor(grid));
    vec2 point=(fract(grid)-vec2(.15+.7*salt,.17+.62*fract(salt*91.)))*59.;
    body+=ice*(.35+.3*sin(angle*2.+salt*176.))*step(.52,salt)*gauss(length(point),1.08)*smoothstep(320.,810.,p.y);
    float train=smoothstep(546.,703.,p.x)*smoothstep(565.,990.,p.y);
    float sash=gauss(p.y-1330.+.58*p.x+27.*sin(.019*p.x+angle),54.);
    body+=train*mix(violet,blue,.34+.25*cos(angle))*(.09+.12*sash);
    vec2 lane=p/30.;
    float id=hash(floor(lane)+35.);
    vec2 speck=(fract(lane)-vec2(.13+.74*id,.19+.62*fract(88.*id)))*30.;
    body+=train*ice*(.24+sash*.65)*(.62+.38*sin(angle*2.+id*52.))*step(.22,id)
        *(gauss(length(speck),1.28)+step(.91,id)*star(speck,2.4));
    vec3 col=mix(sky,body,shadow);
    transmission*=mix(1.,.115,shadow);
    float hue=clamp(.47+(p.x-520.)*.00135+.25*sin(angle-4.*st.y)+.12*st.y,0.,1.);
    vec3 tone=mix(vec3(.36,.68,1.),vec3(.72,.51,1.),hue);
    tone=mix(tone,ice,.34*gauss(r,225.)+.24*blade);
    float strength=.90+.09*cos(angle*2.-p.y*.008);
    vec3 glow=mix(blue,violet,hue);
    col+=show*(glow*(m.b*1.08+m.a*.33)+m.a*.07*blue)*(.9+light);
    vec3 line=mix(tone*strength,vec3(1.0,1.18,1.34),clamp(.115+light,0.,1.));
    float ink=show*clamp(m.r*1.29,0.,1.);
    col=mix(col,line,ink);
    transmission*=1.-ink;
    col+=show*light*(.29*m.r+.38*m.b)*ice;
    vec2 pin=p-vec2(496,253);
    vec2 peak=p-vec2(493,58);
    vec2 handle=p-vec2(292,593);
    vec2 tip=p-vec2(21,1133);
    col+=show*(ice*(star(peak,6.)*(.53+1.86*crown)+star(pin,5.2)*(.56+1.43*brooch)
        +star(handle,5.)*(.59+2.4*gem)+star(tip,6.)*(.22+1.58*pulse(phase,.68,.05)))
        +blue*(gauss(length(peak),26.)*(.21+.62*crown)+gauss(length(pin),33.)*(.18+.31*brooch)
        +gauss(length(handle),24.)*(.19+.67*gem)));
    vec2 ray=mix(vec2(284,611),vec2(20,1134),clamp((fract(phase)-.43)/.25,0.,1.));
    col+=show*ice*star(p-ray,4.6)*smoothstep(.41,.45,fract(phase))*(1.-smoothstep(.665,.703,fract(phase)));
    float edge=min(min(p.x,941.-p.x),min(p.y,1160.-p.y));
    fragColor=vec4(col,1.-transmission)*Opacity*smoothstep(0.,16.,edge);
}
