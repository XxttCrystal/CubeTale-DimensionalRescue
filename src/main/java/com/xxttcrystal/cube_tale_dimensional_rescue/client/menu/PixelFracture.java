package com.xxttcrystal.cube_tale_dimensional_rescue.client.menu;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** The same integer mask controls both the mining-style cracks and the detachable chunks. */
final class PixelFracture {
    record Span(int x, int end, int y) {}
    record Crack(int x, int y, float at, boolean main, int shade) {}
    record Piece(float u,float v,float delay,float dx,float dy,float spin,float tilt,List<Span> spans) {}
    final int width, height;
    final List<Piece> parts = new ArrayList<>();
    final List<Crack> cracks = new ArrayList<>();

    PixelFracture(int w,int h) {
        height=112;
        width=Math.clamp(Math.round(w*height/(float)h),64,448);
        Random rng=new Random(0x43554245);
        for (int y=0;y<height;y+=19) {
            for (int x=0;x<width;x+=19) {
                float u=(x+1+rng.nextInt(Math.min(width-x,18)))/(float)width;
                float v=(y+1+rng.nextInt(Math.min(height-y,18)))/(float)height;
                piece(rng,u,v);
            }
        }
        for (int i=0;i<18;i++) piece(rng,.47f+(rng.nextFloat()-.5f)*.34f,.45f+(rng.nextFloat()-.5f)*.45f);
        int[] owner=new int[width*height];
        boolean[] seam=new boolean[owner.length];
        int root=0;
        float best=Float.MAX_VALUE;
        for (int y=0;y<height;y++) {
            int start=0;
            for (int x=0;x<width;x++) {
                int i=x+y*width;
                owner[i]=nearest(x,y);
                boolean left=x>0 && owner[i]!=owner[i-1];
                if (left) {
                    parts.get(owner[i-1]).spans.add(new Span(start,x,y));
                    start=x;
                }
                if (x==width-1) parts.get(owner[i]).spans.add(new Span(start,width,y));
                if (!left && !(y>0 && owner[i]!=owner[i-width])) continue;
                seam[i]=true;
                float radius=Math.abs(x-.47f*width)+Math.abs(y-.45f*height);
                if (radius<best) { best=radius; root=i; }
            }
        }
        propagate(seam,root,rng);
    }

    private void piece(Random rng,float u,float v) {
        float delay=.30f*(float)Math.hypot(u-.47f,v-.45f)+.135f*rng.nextFloat();
        parts.add(new Piece(u,v,delay,(u-.47f)*.48f+(rng.nextFloat()-.5f)*.32f,
                (v-.45f)*.38f-.36f*rng.nextFloat(),(rng.nextFloat()-.5f)*5,(rng.nextFloat()-.5f)*8,new ArrayList<>()));
    }

    private int nearest(int x,int y) {
        // Low-frequency offsets break up straight bisectors while keeping runs of 2–5 square pixels.
        float a=x+Math.round(1.75*Math.sin(y*.34+x*.12)+1.18*Math.cos(y*.54-x*.1));
        float b=y+Math.round(1.54*Math.sin(x*.29-y*.09)+1.03*Math.cos(x*.57+y*.13));
        float best=Float.MAX_VALUE;
        int selected=0;
        for (int j=0;j<parts.size();j++) {
            Piece p=parts.get(j);
            float dx=Math.abs(a-p.u*width),dy=Math.abs(b-p.v*height);
            float cost=dx*dx+dy*dy+4*(dx+dy);
            if (cost<best) { best=cost; selected=j; }
        }
        return selected;
    }

    // Walk along touching pixels. A few long paths break first, then shorter forks join them.
    private void propagate(boolean[] seam,int root,Random rng) {
        int[] queue=new int[seam.length],parent=new int[seam.length],depth=new int[seam.length];
        boolean[] primary=new boolean[seam.length];
        Arrays.fill(parent,-1);
        int size=1,max=1;
        queue[0]=root;
        parent[root]=root;
        for (int k=0;k<size;k++) {
            int i=queue[k],x=i%width,y=i/width;
            for (int dy=-1;dy<=1;dy++) for (int dx=-1;dx<=1;dx++) {
                if (x+dx<0 || x+dx>=width || y+dy<0 || y+dy>=height) continue;
                int j=i+dx+dy*width;
                if (!seam[j] || parent[j]>=0) continue;
                parent[j]=i;
                depth[j]=depth[i]+1;
                max=Math.max(max,depth[j]);
                queue[size++]=j;
            }
        }
        int last=-1;
        for (int i=0;i<seam.length;i++) {
            int x=i%width,y=i/width;
            if (parent[i]<0 || (x!=0 && y!=0 && x!=width-1 && y!=height-1)) continue;
            if (last>=0 && Math.abs(x-last%width)+Math.abs(y-last/width)<26) continue;
            last=i;
            for (int j=i;!primary[j];j=parent[j]) primary[j]=true;
        }
        for (int i=0;i<seam.length;i++) if (seam[i]) {
            int x=i%width,y=i/width;
            float at=parent[i]<0 ? .95f : (float)depth[i]/max;
            float when=primary[i] ? at*.76f : .15f+.82f*at;
            cracks.add(new Crack(x,y,when,primary[i],rng.nextInt(5)));
        }
    }
}
