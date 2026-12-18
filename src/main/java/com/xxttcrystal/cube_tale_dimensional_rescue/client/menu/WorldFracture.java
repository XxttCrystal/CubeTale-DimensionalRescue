package com.xxttcrystal.cube_tale_dimensional_rescue.client.menu;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.joml.Matrix4f;

/** The server keeps ticking normally. Only the image of the loading sky breaks away. */
@EventBusSubscriber(modid=DimensionalRescue.MOD_ID,value=Dist.CLIENT)
public final class WorldFracture {
    private static WorldFracture current;
    private PixelFracture mask;
    private final long start=Util.getMillis();
    private float growth, elapsed;
    private long last;
    private TextureTarget image;

    public static void loading(GuiGraphics gui, int progress) {
        if (current==null || current.last!=0) reset(new WorldFracture());
        long age=Util.getMillis()-current.start;
        float actual=Mth.clamp(progress/100f,0,1);
        float target=.48f*(1-(float)Math.exp(-age/1250f))+.48f*actual;
        current.growth=Math.max(current.growth,Math.min(age/1150f,target));
        EndMargin.paint(gui);
        current.render(gui,0);
        var font=Minecraft.getInstance().font;
        String percent=Math.round(actual*100)+"%";
        gui.drawString(font,percent,gui.guiWidth()-font.width(percent)-12,gui.guiHeight()-18,0xffcceaff);
    }

    private static void reset(WorldFracture next) {
        if (current!=null && current.image!=null) {
            current.image.destroyBuffers();
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
        current=next;
    }

    @SubscribeEvent public static void open(ScreenEvent.Opening event) {
        if (event.getNewScreen()!=null && !(event.getNewScreen() instanceof ReceivingLevelScreen)) reset(null);
    }

    @SubscribeEvent public static void receiving(ScreenEvent.Render.Pre event) {
        if (current==null || !(event.getScreen() instanceof ReceivingLevelScreen)) return;
        event.setCanceled(true);
        loading(event.getGuiGraphics(),100);
    }

    @SubscribeEvent public static void reveal(RenderGuiEvent.Post event) {
        var mc=Minecraft.getInstance();
        if (current==null || mc.screen!=null || mc.level==null || mc.player==null || mc.getOverlay()!=null) return;
        long now=Util.getMillis();
        float dt=current.last==0 ? 0 : Math.min(.08f,(now-current.last)*.001f);
        current.last=now;
        if (current.growth<1) current.growth=Math.min(1,current.growth+dt*2.1f);
        else current.elapsed+=dt;
        if (current.elapsed>1.24f || mc.options.screenEffectScale().get()<=0) { reset(null); return; }
        var gui=event.getGuiGraphics();
        if (current.image==null) {
            gui.flush();
            var target=mc.getMainRenderTarget();
            try {
                current.image=new TextureTarget(target.width,target.height,true,Minecraft.ON_OSX);
                current.image.bindWrite(true);
                EndMargin.paint(gui);
                gui.flush();
            } finally {
                target.bindWrite(true);
            }
        }
        current.render(gui,current.elapsed);
    }

    private void render(GuiGraphics gui,float time) {
        gui.flush();
        var previous=RenderSystem.getShader();
        int texture=RenderSystem.getShaderTexture(0);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            var pose=gui.pose().last().pose();
            float w=gui.guiWidth(),h=gui.guiHeight();
            if (mask==null) mask=new PixelFracture(gui.guiWidth(),gui.guiHeight());
            if (image!=null) {
                RenderSystem.setShaderTexture(0,image.getColorTextureId());
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                var faces=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
                for (var s:mask.parts) {
                    float t=Math.max(0,time-s.delay());
                    var transform=new Matrix4f(pose).translate(w*(s.u()+s.dx()*t),h*(s.v()+s.dy()*t+2.32f*t*t),0)
                            .rotateZ(s.spin()*t).rotateX(s.tilt()*t).translate(-s.u()*w,-s.v()*h,0);
                    int light=(int)(255-96*Math.abs(Math.sin(s.tilt()*t)));
                    for (var run:s.spans()) {
                        float left=(float)run.x()/mask.width,right=(float)run.end()/mask.width;
                        float top=(float)run.y()/mask.height,bottom=(float)(run.y()+1)/mask.height;
                        vertex(faces,transform,left,top,w,h,light);
                        vertex(faces,transform,right,top,w,h,light);
                        vertex(faces,transform,right,bottom,w,h,light);
                        vertex(faces,transform,left,bottom,w,h,light);
                    }
                }
                BufferUploader.drawWithShader(faces.buildOrThrow());
            }
            if (time>.16f) return;
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            var lines=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            float fade=1-time/.16f;
            var grid=new Matrix4f(pose).scale(w/mask.width,h/mask.height,1);
            for (int layer=0;layer<3;layer++) for (var crack:mask.cracks) {
                float age=growth-crack.at();
                if (age<0) continue;
                int x=crack.x(), y=crack.y(), shade=crack.shade();
                boolean lit=age<.047f || (growth>.92f && shade==1);
                if (layer==0) {
                    if (crack.main() || lit) pixel(lines,grid,x-1,y-1,3,0x6658ee,fade*(lit?.22f:.10f));
                } else if (layer==1) {
                    pixel(lines,grid,x,y+1,1,0x07051b,fade*.88f);
                    if (crack.main() && shade!=0) pixel(lines,grid,x-1,y,1,0x5863bc,fade*.88f);
                } else {
                    int rgb=lit ? 0xedffff : crack.main() ? (shade<2 ? 0x8fbdff : 0xc2eeff)
                            : (shade<2 ? 0x5c559e : 0x768cd2);
                    pixel(lines,grid,x,y,1,rgb,fade*(crack.main() || lit ? 1 : .79f));
                }
            }
            var mesh=lines.build();
            if (mesh!=null) BufferUploader.drawWithShader(mesh);
        } finally {
            RenderSystem.setShaderTexture(0,texture);
            RenderSystem.setShader(() -> previous);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    private static void vertex(BufferBuilder buf, Matrix4f transform,float u,float v,float w,float h,int light) {
        buf.addVertex(transform,w*u,h*v,0).setUv(u,1-v).setColor(light,light,255,255);
    }

    private static void pixel(BufferBuilder buf,Matrix4f pose,int x,int y,int size,int rgb,float alpha) {
        int color=((int)(alpha*255)<<24)|rgb;
        buf.addVertex(pose,x,y,0).setColor(color);
        buf.addVertex(pose,x+size,y,0).setColor(color);
        buf.addVertex(pose,x+size,y+size,0).setColor(color);
        buf.addVertex(pose,x,y+size,0).setColor(color);
    }
}
