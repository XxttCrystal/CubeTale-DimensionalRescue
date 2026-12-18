package com.xxttcrystal.cube_tale_dimensional_rescue.client.styx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.EmpressBow;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.ClientSpellState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Matrix4f;
import java.util.Map;
import java.util.WeakHashMap;


public final class Styx {
    private static final Map<LivingEntity,Draw> poses=new WeakHashMap<>();
    public static void register(net.neoforged.bus.api.IEventBus bus,net.neoforged.fml.ModContainer container){
        Grip.init(bus,container);
        NeoForge.EVENT_BUS.addListener(Styx::tick);
        NeoForge.EVENT_BUS.addListener(FlightTrail::tick);
        NeoForge.EVENT_BUS.addListener(FlightTrail::leave);
        NeoForge.EVENT_BUS.addListener(WhiteScenes::draw);
        NeoForge.EVENT_BUS.addListener(WhiteScenes::tick);
        NeoForge.EVENT_BUS.addListener(WhiteScenes::shake);
        NeoForge.EVENT_BUS.addListener(Styx::firstPerson);
    }
    public static boolean marked(ItemStack item) {
        return item != null && item.is(RescueItems.EMPRESS_STYX);
    }
    static final class Draw {
        int last=-100, released=-100;
        float ticks;
        float rate = 1;
        boolean active;
        InteractionHand hand;
        float lastDraw;
        private int drawStart;
        private boolean spell;

        // Vanilla charge is capped at MAX_DRAW_DURATION by LivingChargeMixin.
        // Render time must continue through subsequent ticks, including fractional frames.
        float spin(LivingEntity owner,float part) {
            return spell ? DragonPose.age(owner,part) : Math.max(0,owner.tickCount-drawStart)+part;
        }
        final Grip.Motion mainMotion=new Grip.Motion(), offMotion=new Grip.Motion();
        void update(LivingEntity owner){
            // Map the 50-tick spell windup onto the supplied 20-tick animation without starting item use.
            var cast = ClientSpellState.marker(owner).orElse(null);
            if (cast != null && cast.spell() == WhiteMage.ARROW.get()) {
                if (!active || !spell) lastDraw = 0;
                spell = true;
                hand = InteractionHand.MAIN_HAND;
                last = owner.tickCount;
                rate = 20f / 50f;
                ticks = (float)cast.progressAt(owner.level().getGameTime(), 0) * rate;
                active = true;
                return;
            }
            rate = 1;
            if(owner.isUsingItem()){
                if(marked(owner.getUseItem())){
                    if(!active || spell || hand!=owner.getUsedItemHand()) {
                        lastDraw=0;
                        drawStart=owner.tickCount;
                    }
                    spell=false;
                    hand=owner.getUsedItemHand();
                    last=owner.tickCount;
                    ticks=owner.getTicksUsingItem();
                    active=true;
                } else {last=-100;released=-100;active=false;}
            }else if(active){
                active=false;released=owner.tickCount;
            }
        }
        float frame(LivingEntity e,float fraction,Stage model){
            if(active){
                float elapsed=ticks+fraction*rate;
                lastDraw=Math.min(1.36f,.12f+1.24f*elapsed/20f);
                // End all movement on the same tick that vanilla reaches full charge.
                return lastDraw;
            }
            float since=(e.tickCount-released+fraction)/20f;
            if(since<0||since>=.52f||ticks<3)return 0f;
            float drawn=lastDraw>0f?lastDraw:Math.min(1.36f,.12f+1.24f*ticks/20f);
            return model.releaseStart(drawn)+since;
        }
    }
    private static void tick(PlayerTickEvent.Post event){
        Player p=event.getEntity();
        if(!p.level().isClientSide())return;
        Draw d=poses.get(p);
        if(d==null&&!marked(p.getUseItem()))return;
        poses.computeIfAbsent(p,k->new Draw()).update(p);
    }
    static float spin(LivingEntity owner,float part) {
        Draw d=poses.computeIfAbsent(owner,key->new Draw());
        d.update(owner);
        return d.spin(owner,part);
    }

    public static boolean classify(AbstractArrow a) {
        return EmpressBow.isStyxArrow(a) || marked(a.getWeaponItem());
    }
    // Use the view matrix before vanilla stretches a flat bow along the depth axis.
    private static void firstPerson(RenderHandEvent e){
        Player owner=Minecraft.getInstance().player;
        if(owner==null)return;
        boolean dragon=DragonPose.active(owner);
        if(!dragon&&!marked(e.getItemStack()))return;
        if(dragon&&e.getHand()!=InteractionHand.MAIN_HAND){e.setCanceled(true);return;}
        if (Minecraft.getInstance().getCameraEntity()!=owner) { e.setCanceled(true); return; }
        Stage model=Stage.get();if(model==null)return;
        Draw d=poses.computeIfAbsent(owner,k->new Draw());d.update(owner);
        float part=e.getPartialTick();
        boolean mine=d.hand==e.getHand();
        float time=mine?d.frame(owner,part,model):0f;
        boolean using=mine&&d.active;
        float elapsed=owner.tickCount-d.released+part;
        float held=using?d.ticks+part*d.rate:0f;
        float rest=model.nockAt(0f);
        float nock=using?model.nockAt(d.lastDraw):rest;
        float draw=Mth.clamp((rest-nock)/(rest-model.nockAt(1.36f)),0f,1f);
        var motion=e.getHand()==InteractionHand.MAIN_HAND?d.mainMotion:d.offMotion;
        boolean right=(owner.getMainArm()==HumanoidArm.RIGHT)==(e.getHand()==InteractionHand.MAIN_HAND);
        float flip=right?1f:-1f;
        float swing=using?0f:Mth.sin((float)Math.PI*e.getSwingProgress());
        var window=Minecraft.getInstance().getWindow();
        float aspect=window.getWidth()/(float)Math.max(1,window.getHeight());
        // The durability update after firing must not trigger a second equip animation.
        boolean steady=dragon||mine&&marked(owner.getItemInHand(e.getHand()))&&(using||(d.ticks>=3&&elapsed<9));
        float equip=steady?0:e.getEquipProgress();
        Matrix4f mat=new Matrix4f(e.getPoseStack().last().pose());
        Grip.orient(mat,motion,owner.tickCount,part,held,draw,nock,flip,swing,equip,aspect,using);
        model.held(mat,e.getMultiBufferSource(),e.getPackedLight(),time,using,true,dragon,
                d.spin(owner,part));
        e.setCanceled(true);
    }
    public static boolean renderHand(LivingEntity owner,ItemStack item,ItemDisplayContext context,boolean left,PoseStack stack,MultiBufferSource buffers,int light){
        if(owner==null||!marked(item))return false;
        if(context!=ItemDisplayContext.THIRD_PERSON_LEFT_HAND&&context!=ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)return false;
        Stage model=Stage.get();if(model==null)return false;
        float part=Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        Draw d=poses.computeIfAbsent(owner,k->new Draw());d.update(owner);
        boolean main=left==(owner.getMainArm()==HumanoidArm.LEFT);
        boolean mine=d.hand==(main?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND);
        boolean using=mine&&d.active;
        float time=mine?d.frame(owner,part,model):0f;
        Matrix4f mat=new Matrix4f(stack.last().pose());
        float flip=left?-1:1;
        mat.translate(.012f*flip,.028f,.008f).rotateY(Mth.HALF_PI).rotateX(.052f*flip)
           .scale(.0405f,.0405f,.0405f*flip);
        model.held(mat,buffers,light,time,using,false,false,d.spin(owner,part));
        return true;
    }
    /** Dragonpiercer uses the same animated flying arrow, enlarged uniformly about its original pivot. */
    public static void renderGiant(PoseStack poses, MultiBufferSource buffers, int light, com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteBlade blade, float partial) {
        Stage model = Stage.get();
        if (model == null) return;
        float reveal = FlightTrail.reveal(blade,partial);
        if(reveal<=.001f)return;
        var mat=FlightTrail.dragon(new Matrix4f(poses.last().pose()),reveal);
        model.arrow(mat,buffers,light,blade.tickCount+partial,true,1,0);
    }
    public static boolean renderProjectile(AbstractArrow arrow,float partial,PoseStack poses,MultiBufferSource buffers,int light){
        if(!classify(arrow))return false;
        Stage model=Stage.get();if(model==null)return false;
        float reveal=arrow.isAddedToLevel()?FlightTrail.launchScale(arrow,partial):1f;
        if(reveal<.001f)return true; // Suppress the vanilla fallback as well as our mesh and glow.
        float yaw=Mth.rotLerp(partial,arrow.yRotO,arrow.getYRot())-90f;
        float pitch=Mth.rotLerp(partial,arrow.xRotO,arrow.getXRot());

        Matrix4f mat=new Matrix4f(poses.last().pose()).rotateY(yaw*Mth.DEG_TO_RAD).rotateZ(pitch*Mth.DEG_TO_RAD);
        float age=arrow.tickCount+partial;
        mat.scale(reveal*FlightTrail.SCALE,reveal*FlightTrail.SPAN,reveal*FlightTrail.SPAN)
           .translate(-FlightTrail.PIVOT,0,0);
        model.arrow(mat,buffers,light,age,false,FlightTrail.glow(arrow,partial),0);
        return true;
    }
}
