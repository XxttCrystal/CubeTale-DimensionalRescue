package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.DeathKnell;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Six faceted sockets mark actual swings, including misses. Only one peak pays twice. */
final class KnellMeter {
    private static final ResourceLocation BELL = DimensionalRescue.id("textures/gui/spell/fun_knell.png");
    private static final Component ECHO = Component.translatable("fun.knell.echo");
    private static final Component LAST = Component.translatable("fun.knell.last");

    private KnellMeter() {}

    private static String number(double amount) {
        long tenths=Math.round(amount*10);
        return tenths%10==0 ? Long.toString(tenths/10) : tenths/10+"."+tenths%10;
    }

    static void draw(GuiGraphics g,Font font,List<Double> notes,int meterTop) {
        int count=notes.size();
        boolean ready=count==DeathKnell.TOLLS_BEFORE_LAST;
        String current=count==0 ? "·" : number(notes.getLast());
        String last=number(DeathKnell.payout(notes));
        int digits=Math.max(font.width(current),font.width(last));
        int width=Math.max(75,32+Math.max(font.width(ECHO),font.width(LAST))+digits);
        int x=g.guiWidth()-4-width, y=meterTop-47;
        // At the largest GUI scale, leave both rows of effect icons and the mask clear.
        if (y<54) { x-=45; y=54; }
        int right=x+width;
        int edge=ready ? 0xffb69aef : 0xff7160a1;
        g.fill(x+3,y-1,right-3,y+33,0xeb100d20);
        g.fill(x+1,y+1,right-1,y+31,0xeb100d20);
        g.fill(x,y+3,right,y+29,0xeb100d20);
        g.fillGradient(x+2,y+2,right-2,y+30,0xff302450,0xff16132c);
        g.fill(x+3,y,right-3,y+1,edge);
        g.fill(x+3,y+31,right-3,y+32,edge);
        for (int side : new int[]{-1,1}) {
            int end=side<0 ? x+1 : right-2;
            g.fill(end,y+3,end+1,y+29,edge);
            for (int i=1;i<3;i++) {
                int u=end-i*side;
                g.fill(u,y+3-i,u+1,y+4-i,edge);
                g.fill(u,y+28+i,u+1,y+29+i,edge);
            }
        }
        g.blit(BELL,x+5,y+4,0,0,16,16,16,16);
        g.drawString(font,ECHO,x+25,y+4,0xffc0ace8,false);
        g.drawString(font,current,right-5-font.width(current),y+4,0xfff5eaff,false);
        g.drawString(font,LAST,x+25,y+14,ready ? 0xffffdda1 : 0xffb5bcf5,false);
        g.drawString(font,last,right-5-font.width(last),y+14,ready ? 0xffffedb7 : 0xffe2eaff,false);
        int peak=count==0 || Collections.max(notes)==0 ? -1 : notes.indexOf(Collections.max(notes));
        for (int i=0;i<DeathKnell.TOLLS_BEFORE_LAST;i++) {
            int u=x+width/2+(2*i-5)*5;
            crystal(g,u,y+26,i<count,i==peak,i==count-1);
        }
    }

    private static void crystal(GuiGraphics g,int x,int y,boolean lit,boolean peak,boolean latest) {
        int rim=peak ? 0xffd29156 : lit ? 0xff9761de : 0xff594b7d;
        int face=peak ? 0xffffd48b : lit ? 0xffd1a6ff : 0xff241a3f;
        for (int i=-3;i<=3;i++) {
            int w=3-Math.abs(i);
            g.fill(x-w,y+i,x+w+1,y+i+1,rim);
            if (w>0) g.fill(x-w+1,y+i,x+w,y+i+1,face);
        }
        if (lit) {
            g.fill(x-1,y-1,x+1,y+1,peak ? 0xfffff3d8 : 0xfff4e6ff);
            g.fill(x,y+1,x+1,y+2,rim);
        }
        if (latest) g.fill(x-1,y+4,x+2,y+5,0xffffefff);
    }
}
