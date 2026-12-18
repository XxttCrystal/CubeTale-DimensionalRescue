package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.Queue;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import static com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage.*;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.*;

/** Same camera and gear across transitions. The second player logs in through the local server. */
final class VeilReview {
    private final Minecraft mc;
    private final WhiteChecks game;
    private final Consumer<Consumer<ServerPlayer>> server;
    private final BiConsumer<Boolean,String> check;
    private Peer other;
    private int tick;

    VeilReview(Minecraft mc,WhiteChecks game,Consumer<Consumer<ServerPlayer>> server,BiConsumer<Boolean,String> check) {
        this.mc=mc;
        this.game=game;
        this.server=server;
        this.check=check;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.bobView().set(false);
    }

    private void equip(ServerPlayer p) {
        p.setItemSlot(EquipmentSlot.MAINHAND,RescueItems.EMPRESS_STYX.toStack());
        p.setItemSlot(EquipmentSlot.OFFHAND,Items.SHIELD.getDefaultInstance());
        p.setItemSlot(EquipmentSlot.HEAD,Items.DIAMOND_HELMET.getDefaultInstance());
        p.setItemSlot(EquipmentSlot.CHEST,Items.DIAMOND_CHESTPLATE.getDefaultInstance());
        p.addEffect(new MobEffectInstance(MobEffects.GLOWING,480));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,480));
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION,480));
        p.getAttribute(ModAttributes.get("max_mana")).setBaseValue(600);
        Mana.set(p,500);
        SpellCaster.refresh(p,CharacterSkills.available(p));
    }

    void serverTick() {
        // EmbeddedChannel does not run ServerGamePacketListenerImpl's normal player tick.
        if(other!=null && other.player().isAlive()) other.player().doTick();
    }

    private void begin(ServerPlayer p,boolean roll) {
        check.accept(SpellCaster.cast(p,NIGHT,CastSource.PLAYER).succeeded() && p.hasEffect(Echo.DUSK)
                && !p.hasEffect(Echo.VEIL),"Dusk alone remains visible "+tick);
        // Roll callbacks are queued onto the next server tick.
        if(roll) { game.roll(p); return; }
        check.accept(SpellCaster.cast(p,ARROW,CastSource.PLAYER).succeeded(),"charge triggers veil");
        check.accept(p.hasEffect(Echo.VEIL) && !p.hasEffect(Echo.DUSK) && !p.isInvisible(),
                "server veil without vanilla invisibility "+tick);
    }

    private String inspect(String name,boolean self,boolean hidden) throws Exception {
        Player p=self?mc.player:mc.level.getPlayerByUUID(other.player().getUUID());
        if(p==null)throw new AssertionError("Missing peer");
        check.accept(WhitePassives.hidden(mc.player,p)==hidden && p.isInvisible()==hidden
                && p.isInvisibleTo(mc.player)==hidden,name+" client visibility");
        check.accept(p.getItemBySlot(EquipmentSlot.HEAD).is(Items.DIAMOND_HELMET)
                && p.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE)
                && p.getOffhandItem().is(Items.SHIELD) && !p.getMainHandItem().isEmpty(),
                name+" actual gear synchronized");
        // Check that player-owned effects are filtered but unrelated particles at the same point survive.
        try { inspectParticles(name,p,hidden); }
        catch (ReflectiveOperationException | RuntimeException e) {
            check.accept(false,name+" particle probe "+e);
        }
        return "veil-"+name;
    }

    private void inspectParticles(String name,Player p,boolean hidden) throws ReflectiveOperationException {
        boolean self=p==mc.player;
        var field=ParticleEngine.class.getDeclaredField("particlesToAdd");
        field.setAccessible(true);
        var queue=(Queue<?>)field.get(mc.particleEngine);
        Runnable emit=()->mc.particleEngine.createParticle(ParticleTypes.END_ROD,p.getX(),p.getY()+22,p.getZ(),0,0,0);
        int before=queue.size();
        VeilParticles.from(p,emit);
        int after=queue.size();
        emit.run();
        check.accept(after-before==(hidden?0:1) && queue.size()==after+1,name+" particle ownership");
        server.accept(viewer->{
            var target=self?viewer:other.player();
            VeilParticles.from(target,()->{
                boolean sent=viewer.serverLevel().sendParticles(viewer,ParticleTypes.ELECTRIC_SPARK,false,
                        target.getX(),target.getY()+22,target.getZ(),3,.1,.2,.1,.01);
                check.accept(sent!=hidden,name+" server effect packet");
            });
        });
    }

    String step() throws Exception {
        switch(++tick) {
            case 1 -> {
                mc.options.hideGui=true;
                server.accept(p->{
                    other=peer(p,"VeilPeer");
                    var peer=other.player();
                    try { CharacterSelection.setCharacter(peer,Characters.WHITE_MAGE,true); }
                    catch(Exception e) { throw new AssertionError(e); }
                    equip(peer);
                    move(peer,0,4,164,0);
                    move(p,0,0,0,10);
                });
            }
            case 12 -> camera(mc,-.65,1.54,1.32,0,1,4);
            case 33 -> { return inspect("visible",false,false); }
            case 36 -> server.accept(p->begin(other.player(),true));
            case 42 -> server.accept(p->{
                var peer=other.player();
                check.accept(peer.hasEffect(Echo.VEIL) && !peer.hasEffect(Echo.DUSK) && !peer.isInvisible(),
                        "roll callback grants veil without vanilla invisibility");
            });
            case 48 -> { return inspect("enemy",false,true); }
            case 54 -> server.accept(p->{
                var board=p.getScoreboard();
                var team=board.addPlayerTeam("veiltest");
                team.setSeeFriendlyInvisibles(true);
                board.addPlayerToTeam(other.player().getScoreboardName(),team);
                board.addPlayerToTeam(p.getScoreboardName(),team);
            });
            case 68 -> { return inspect("team-on",false,false); }
            case 72 -> server.accept(p->p.getTeam().setSeeFriendlyInvisibles(false));
            case 83 -> { return inspect("team-off",false,true); }
            case 88 -> server.accept(p->p.getScoreboard().removePlayerTeam(p.getTeam()));
            case 99 -> { return inspect("unteamed",false,true); }
            case 148 -> {
                server.accept(p->check.accept(!other.player().hasEffect(Echo.VEIL)
                        && !WhitePassives.hidden(p,other.player()),"100 tick veil expires and clears synced state"));
                return inspect("expired",false,false);
            }
            case 152 -> {
                server.accept(p->{
                    move(other.player(),18,4,0,0);
                    move(p,0,0,0,-4);
                    equip(p);
                });
                mc.setCameraEntity(mc.player);
                mc.options.hideGui=false;
            }
            case 168 -> { return inspect("first-before",true,false); }
            case 170 -> server.accept(p->begin(p,false));
            case 190 -> { return inspect("first-hidden",true,true); }
            case 193 -> {
                mc.options.hideGui=true;
                camera(mc,-2.85,1.67,.9,0,1,.32);
            }
            case 213 -> { return inspect("self-charging",true,true); }
            case 222 -> server.accept(p->check.accept(SpellCaster.release(p) && p.hasEffect(Echo.VEIL),
                    "release of the triggering cast preserves veil"));
            case 234 -> { return inspect("self-after-release",true,true); }
            case 237 -> server.accept(p->check.accept(SpellCaster.castChain(p,PETALS,CastSource.PLAYER).succeeded()
                    && !p.hasEffect(Echo.VEIL),"next deliberate cast reveals"));
            case 249 -> { return inspect("self-restored",true,false); }
            case 253 -> { mc.setCameraEntity(mc.player); mc.options.hideGui=false; }
            case 265 -> { return inspect("first-restored",true,false); }
        }
        return null;
    }
    boolean done(){return tick>=269;}
    void close(){if(other!=null)other.embedded().finishAndReleaseAll();}
}
