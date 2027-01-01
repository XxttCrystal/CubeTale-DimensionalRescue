package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xxttcrystal.cube_tale_dimensional_rescue.mixin.GhostLayerAccess;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;

/** Scoped to a hand pass, never the whole frame or the item stack. Both hands share the skin clock. */
public final class GhostHands implements MultiBufferSource {
    private final MultiBufferSource source;
    private final int tint;
    private final ResourceLocation skin;

    private GhostHands(MultiBufferSource source,int tint,ResourceLocation skin) {
        this.source=source;
        this.tint=tint;
        this.skin=skin;
    }

    public static MultiBufferSource wrap(MultiBufferSource source,LivingEntity actor) {
        if (source instanceof GhostHands || !(actor instanceof AbstractClientPlayer p)) return source;
        int tint=ReaperRenderer.apparitionTint(p);
        return tint==-1 ? source : new GhostHands(source,tint,p.getSkin().texture());
    }

    @Override public VertexConsumer getBuffer(RenderType type) {
        // Filled maps use text layers for the paper, pixels and decorations.
        if (type.format()==DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP)
            return new Fade(source.getBuffer(type),tint | 0xffffff);
        if (type.format()!=DefaultVertexFormat.NEW_ENTITY || type.mode()!=VertexFormat.Mode.QUADS
                || !(type instanceof GhostLayerAccess layer)) return source.getBuffer(type);
        var state=(GhostLayerAccess.State)(Object)layer.rescue$handState();
        var texture=((GhostLayerAccess.Texture)state.rescue$handTexture()).rescue$handLocation().orElse(null);
        if (texture==null) return source.getBuffer(type);
        // First-person bare hands, sleeves and Eclipse's custom palm geometry use the skin texture.
        boolean arm=skin.equals(texture);
        // Avoid blending both the front and back of flat baked items. Mirrored custom meshes
        // (including Eclipse on the left) and player sleeves still need their two-sided pass.
        var sink=source.getBuffer(TextureAtlas.LOCATION_BLOCKS.equals(texture)
                ? RenderType.entityTranslucentCull(texture) : RenderType.entityTranslucent(texture));
        var faded=new Fade(sink,arm ? tint : tint | 0xffffff);
        return arm ? GhostBody.firstPerson(faded) : faded;
    }

    private static final class Fade extends VertexConsumerWrapper {
        private final int tint;
        Fade(VertexConsumer out,int tint) { super(out); this.tint=tint; }

        @Override public VertexConsumer setColor(int r,int g,int b,int a) {
            parent.setColor(FastColor.ARGB32.multiply(FastColor.ARGB32.color(a,r,g,b),tint));
            return this;
        }

        @Override public void addVertex(float x,float y,float z,int color,float u,float v,int overlay,
                                        int light,float nx,float ny,float nz) {
            parent.addVertex(x,y,z,FastColor.ARGB32.multiply(color,tint),u,v,overlay,light,nx,ny,nz);
        }
    }
}
