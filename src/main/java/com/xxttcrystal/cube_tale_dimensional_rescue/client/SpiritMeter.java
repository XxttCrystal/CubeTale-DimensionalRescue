package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156;
import com.xxttcrystal.cube_tale_magic_lib.client.ManaHud;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

@EventBusSubscriber(modid=DimensionalRescue.MOD_ID,value=Dist.CLIENT)
public final class SpiritMeter {
    private record Soul(float born,float height,float side,float phase,boolean face,boolean spent,int color) {}
    private static final ArrayDeque<Soul> souls=new ArrayDeque<>();
    private static final Random random=new Random();
    private static ShaderInstance shader;
    private static java.util.UUID owner;
    private static long previous;
    private static float time, trail, value;
    private static boolean spectral;

    @SubscribeEvent public static void shaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),DimensionalRescue.id("spirit_meter"),
                DefaultVertexFormat.POSITION_TEX), loaded -> shader=loaded);
    }
    static void reset() {
        owner=null;
        souls.clear();
        previous=0;
        time=0;
    }
    static ManaHud.Meter render(GuiGraphics g,Player p,boolean ghost) {
        float next=ghost ? Fun10156.energy(p)/20f : Fun10156.spirit(p);
        long now=System.nanoTime();
        if (!p.getUUID().equals(owner) || now-previous>1_000_000_000L) {
            reset();
            owner=p.getUUID();
            value=trail=next;
            spectral=ghost;
            previous=now;
        }
        float dt=Math.min(.1f,(now-previous)*1.e-9f);
        previous=now;
        time+=dt;
        int color=ghost ? 0xffbea7fc : 0xff79efd0;
        if (ghost!=spectral || Math.abs(next-value)>=.95f) {
            boolean spent=next<value || spectral!=ghost;
            int count=spent ? Math.min(24,5+(int)(Math.abs(next-value)*.38f)) : 3;
            for (int i=0;i<count && souls.size()<48;i++) {
                float height=Mth.lerp(random.nextFloat(),value,next);
                souls.add(new Soul(time,height,(i%2==0 ? -1:1)*(4+random.nextFloat()*8),
                        random.nextFloat(),i%8==0,spent,color & 0xffffff));
            }
            if (ghost!=spectral) trail=next;
        }
        spectral=ghost;
        value=next;
        trail=Math.max(next,trail-(trail-next+12)*dt*3.8f);
        if (shader!=null) {
            shader.safeGetUniform("Spectral").set(ghost?1f:0f);
            shader.safeGetUniform("Afterglow").set(trail*.01f);
        }
        var meter=ManaHud.drawMeter(g,1,value*.01f,trail*.01f,time,shader,(int)Math.ceil(value),color);
        int x=meter.x()+6;
        // Small carved mask replaces the caption. Its expression follows the form.
        mask(g,x,meter.y()-7,0xff000000 | (ghost?0x473667:0x285463),color,ghost);
        souls.removeIf(s -> time-s.born>.82f);
        for (var soul:souls) {
            float age=(time-soul.born)/.82f;
            float drift=Mth.sin(age*3.14159f);
            int u=x+Math.round(soul.side*(soul.spent?drift:1-age)+Mth.sin(soul.phase*6+age*8)*1.7f);
            int v=meter.y()+79-Math.round(.76f*soul.height+age*(8+13*soul.phase));
            int alpha=(int)(231*(1-age));
            if (soul.face) mask(g,u,v,(alpha<<24)|0x30243f,(alpha<<24)|soul.color,ghost);
            else g.fillGradient(u,v,u+1,v+3,(alpha<<24)|soul.color,soul.color);
        }
        return meter;
    }

    private static void mask(GuiGraphics g,int x,int y,int dark,int light,boolean ghost) {
        g.fill(x-3,y-3,x+3,y+2,dark);
        g.fill(x-2,y+2,x+2,y+3,dark);
        g.fill(x-2,y-4,x+2,y-3,light);
        g.fill(x-4,y-2,x-3,y+1,light);
        g.fill(x+3,y-2,x+4,y+1,light);
        g.fill(x-3,y+1,x-2,y+3,light);
        g.fill(x+2,y+1,x+3,y+3,light);
        g.fill(x-2,y-2,x-1,y,light);
        g.fill(x+1,y-2,x+2,y,light);
        g.fill(x-1,y+1,x+1,y+(ghost?3:2),light);
    }
}
