package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.Ampoule;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.Bingtang;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.GameRules;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

@EventBusSubscriber(modid=CharacterSmokeFixtures.MOD_ID, value=Dist.CLIENT)
public final class AmpouleReview {
    private final Minecraft mc;
    private final Consumer<Consumer<ServerPlayer>> server;
    private final BiConsumer<Boolean,String> check;
    private final ArrayDeque<CompletableFuture<Void>> frames = new ArrayDeque<>();
    private final Path output;
    private Husk enemy;
    private IceActiveSmoke.Peer peer;
    private PlayerTeam team;
    private int tick;
    private static final boolean STORY = Boolean.getBoolean("cubetale.medicStoryboard");
    private IceActiveSmoke.Peer second;

    public AmpouleReview(Minecraft mc, Consumer<Consumer<ServerPlayer>> server, BiConsumer<Boolean,String> check) throws Exception {
        this.mc=mc;
        this.server=server;
        this.check=check;
        output=Files.createDirectories(mc.gameDirectory.toPath().resolve(STORY ? "medic-story" : "ampoule"));
        mc.options.bobView().set(false);
        mc.options.fov().set(70);
        mc.options.enableVsync().set(false);
        mc.options.hideGui=false;
        server.accept(this::setup);
    }

    @SubscribeEvent public static void gui(RenderGuiEvent.Pre e) {
        if (Boolean.getBoolean("cubetale.ampouleReview")) e.setCanceled(true);
    }

    private void setup(ServerPlayer p) {
        var l=p.serverLevel();
        check.accept(Ampoule.gun(p.getInventory().getItem(0)) && p.getInventory().getItem(1)
                .is(RescueItems.ABYSSAL_CIRCULAR_SAW.get()),"gun and saw starter order");
        for(int slot=0;slot<2;slot++){
            var stack = p.getInventory().getItem(slot);
            stack.hurtAndBreak(5000,p,EquipmentSlot.MAINHAND);
            check.accept(!stack.isEmpty() && stack.has(DataComponents.UNBREAKABLE) && !stack.isDamageableItem()
                    && stack.getMaxStackSize()==1, "indestructible single stack " + slot);
        }
        check.accept(p.getInventory().getItem(1).is(net.minecraft.tags.ItemTags.SWORDS),"saw sword tag");
        Ampoule.issueMissing(p);
        check.accept(p.getInventory().getItem(2).isEmpty(),"no duplicate replacement");
        p.connection.teleport(.5,-60,.5,0,4);
        l.setDayTime(11800);
        for(int z=-6;z<=14;z++) for(int x=-9;x<=9;x++) {
            var tile=Math.abs(x)==2 ? Blocks.CYAN_TERRACOTTA : (x%4==0 || z%4==0 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE);
            l.setBlockAndUpdate(new BlockPos(x,-61,z),tile.defaultBlockState());
        }
        for(int y=-60;y<=-54;y++) for(int x=-9;x<=9;x++) {
            var wall = (Math.abs(x)%4==3 ? Blocks.POLISHED_DEEPSLATE : y==-57 ? Blocks.GRAY_CONCRETE : Blocks.CYAN_TERRACOTTA);
            if (y==-57 && Math.abs(x)%4==3) wall=Blocks.SEA_LANTERN;
            l.setBlockAndUpdate(new BlockPos(x,y,12),wall.defaultBlockState());
        }
        enemy=new Husk(EntityType.HUSK,l);
        enemy.setNoAi(true);
        enemy.setSilent(true);
        enemy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        enemy.setHealth(100);
        enemy.moveTo(.5,-60,8.5,180,0);
        l.addFreshEntity(enemy);
        peer=IceActiveSmoke.peer(p,"MedicAlly");
        team=p.getScoreboard().addPlayerTeam("ampoule");
        p.getScoreboard().addPlayerToTeam(p.getScoreboardName(),team);
        p.getScoreboard().addPlayerToTeam(peer.player().getScoreboardName(),team);
        peer.player().moveTo(7,-60,-6,180,0);
        peer.player().setHealth(5);
        if (STORY) {
            second = IceActiveSmoke.peer(p,"MedicTwo");
            p.getScoreboard().addPlayerToTeam(second.player().getScoreboardName(), team);
            team.setNameTagVisibility(net.minecraft.world.scores.Team.Visibility.NEVER);
            MedicStoryboard.set(p,peer.player(),second.player(),enemy);
        }
    }

    private void camera(double x,double y,double z,double towardsX,double towardsY,double towardsZ) {
        var cam=new ArmorStand(mc.level,x,y,z);
        double dx=towardsX-x, dz=towardsZ-z;
        float yaw=(float)Math.toDegrees(Math.atan2(-dx,dz));
        float pitch=(float)Math.toDegrees(Math.atan2(y-towardsY,Math.hypot(dx,dz)));
        cam.moveTo(x,y-cam.getEyeHeight(),z,yaw,pitch);
        cam.yHeadRot = cam.yHeadRotO = cam.yBodyRot = cam.yBodyRotO = yaw;
        cam.yRotO=yaw; cam.xRotO=pitch;
        mc.setCameraEntity(cam);
    }

    private void dominant(HumanoidArm side) {
        mc.options.mainHand().set(side);
        mc.player.setMainArm(side);
        server.accept(p -> p.setMainArm(side));
    }

    boolean step() {
        tick++;
        if (STORY) return story();
        switch(tick) {
            case 10 -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            case 16 -> mc.setScreen(null);
            case 32 -> mc.options.keyAttack.setDown(true);
            case 51 -> camera(-5.5,-58.1,1.8,.5,-58.8,4.1);
            case 73 -> {
                mc.options.keyAttack.setDown(false);
                server.accept(p -> {
                    check.accept(enemy.getHealth()<=84.01 && enemy.getHealth()>67,"auto fire and projectile factor once: "+enemy.getHealth());
                    check.accept(enemy.position().distanceToSqr(.5,-60,8.5)<1e-6,"no knockback: "+enemy.position());
                    check.accept(Ampoule.fire(p)==null && Mana.get(p)==Mana.max(p),"cooldown and free shot");
                    enemy.discard();
                    peer.player().moveTo(.5,-60,7.5,180,0);
                    peer.player().setHealth(5);
                });
            }
            case 78 -> server.accept(p -> {
                var inv = p.getInventory();
                inv.selected=1;
                check.accept(Ampoule.fire(p)==null,"saw cannot shoot");
                inv.selected=0;
                check.accept(Ampoule.fire(p)==null,"switch keeps cooldown");
            });
            case 87 -> mc.setCameraEntity(mc.player);
            case 97,132 -> server.accept(p -> {
                var shot=Ampoule.fire(p);
                check.accept(shot!=null && shot.hit()==Ampoule.Hit.ALLY,"ally beam");
                var aid = peer.player().getEffect(Bingtang.FIRST_AID);
                check.accept(aid != null,"attributed intervention");
                check.accept(aid != null && !aid.isVisible() && aid.showIcon() && aid.getDuration() == 160,
                        "intervention: no particles, eight seconds, HUD icon retained");
            });
            case 110 -> server.accept(p -> {
                check.accept(Math.abs(peer.player().getHealth()-8.6)<.01,"base heal times light: "+peer.player().getHealth());
                peer.player().setHealth(5);
            });
            case 117 -> camera(-5.3,-58.3,1.8,.5,-58.8,3.85);
            case 146 -> server.accept(p -> peer.player().moveTo(7,-60,-6,180,0));
            case 155 -> mc.setCameraEntity(mc.player);
            case 166 -> server.accept(p -> {
                var shot=Ampoule.fire(p);
                check.accept(shot!=null && shot.hit()==Ampoule.Hit.WALL && Math.abs(shot.end().z-12)<.01,"block impact");
            });
            case 168,169,170,171,172,173 -> {
                mc.player.setYRot((tick-167)*4f);
                mc.player.setXRot(4-(tick-167)*1.5f);
            }
            case 181 -> { mc.player.setYRot(0); mc.player.setXRot(4); }
            case 188 -> camera(-2.3,-58.6,1.7,.5,-58.8,1);
            case 199 -> server.accept(p -> {
                var shot=Ampoule.fire(p);
                check.accept(shot != null && shot.hit()==Ampoule.Hit.WALL,"repeat wall impact");
            });
            case 201,202,203,204,205,206 -> {
                int age = tick-200;
                server.accept(p -> p.connection.teleport(.5,-60,.5-.21*age,age*12,4-age*5));
            }
            case 216 -> server.accept(p -> p.connection.teleport(.5,-60,.5,0,4));
            case 226 -> { mc.setCameraEntity(mc.player); mc.player.getInventory().selected=1; }
            case 245,287 -> server.accept(p -> {
                check.accept(Math.abs(p.getAttributeValue(Attributes.ATTACK_DAMAGE)-8)<.001
                        && Math.abs(p.getAttributeValue(Attributes.ATTACK_SPEED)-1.2)<.001
                        && Math.abs(p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE)-3.5)<.001,"saw melee stats");
                p.swing(InteractionHand.MAIN_HAND,true);
            });
            case 269 -> camera(-3,-58.5,1.5,.5,-58.85,1);
            case 311 -> camera(.5,-58.5,4,.5,-58.85,.5);
            case 325 -> {
                mc.setCameraEntity(mc.player);
                server.accept(p -> {
                    p.setItemInHand(InteractionHand.OFF_HAND, p.getInventory().removeItemNoUpdate(0));
                });
            }
            case 341 -> camera(-3,-58.6,3,.5,-58.9,1);
            case 355 -> server.accept(p -> {
                var level = p.serverLevel();
                for (var hand : InteractionHand.values()) {
                    var item=p.getItemInHand(hand);
                    int x=hand==InteractionHand.MAIN_HAND ? -1 : 1;
                    var frame=new net.minecraft.world.entity.decoration.ItemFrame(level,new BlockPos(x,-59,11),net.minecraft.core.Direction.NORTH);
                    frame.setItem(item.copy(),false);
                    level.addFreshEntity(frame);
                    var drop = new net.minecraft.world.entity.item.ItemEntity(level,x+.5,-59.9,11,item.copy());
                    drop.setDeltaMovement(Vec3.ZERO);
                    level.addFreshEntity(drop);
                }
            });
            case 360 -> camera(.5,-59,8.5,.5,-59,12);
            case 388 -> {
                mc.setCameraEntity(mc.player);
                dominant(HumanoidArm.LEFT);
                server.accept(p -> {
                    check.accept(Ampoule.fire(p)==null,"offhand injector cannot shoot");
                    p.getInventory().setItem(0,p.getOffhandItem());
                    p.setItemInHand(InteractionHand.OFF_HAND,net.minecraft.world.item.ItemStack.EMPTY);
                });
            }
            case 401 -> camera(3.5,-58.5,1.5,.5,-58.85,1);
            case 412 -> { mc.setCameraEntity(mc.player); mc.player.getInventory().selected=0; }
            case 429 -> camera(2.9,-58.5,1.5,.5,-58.85,1);
            case 441 -> {
                mc.setCameraEntity(mc.player);
                dominant(HumanoidArm.RIGHT);
                server.accept(p -> {
                    p.setXRot(-45);
                    var miss = Ampoule.fire(p);
                    check.accept(miss != null && miss.hit()==Ampoule.Hit.MISS
                            && Math.abs(miss.start().distanceTo(miss.end())-32)<.001,"32 block miss");
                    check.accept(Ampoule.fire(p)==null,"miss consumes cooldown");
                    p.setXRot(4);
                    Ampoule.refresh(p);
                    peer.player().moveTo(.5,-60,5,180,0);
                    peer.player().setHealth(peer.player().getMaxHealth());
                    var full = Ampoule.fire(p);
                    check.accept(full!=null && full.hit()==Ampoule.Hit.ALLY
                            && peer.player().hasEffect(net.minecraft.world.effect.MobEffects.HEALTH_BOOST),"full ally and prevention");
                    var boost = peer.player().getEffect(net.minecraft.world.effect.MobEffects.HEALTH_BOOST);
                    check.accept(boost != null && !boost.isVisible() && boost.showIcon()
                                    && boost.getDuration() == 400 && boost.getAmplifier() == 1,
                            "prevention: no particles, twenty seconds of health boost II, HUD icon retained");
                    p.serverLevel().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(false,p.server);
                    p.kill();
                });
            }
            case 454 -> {
                check.accept(mc.player.isDeadOrDying(),"forced death");
                if (mc.player.isDeadOrDying()) mc.player.respawn();
            }
            case 482 -> {
                server.accept(p -> {
                    var inv = p.getInventory();
                    check.accept(p.isAlive() && inv.countItem(RescueItems.HORMONE_INJECTOR.get())==1
                            && inv.countItem(RescueItems.ABYSSAL_CIRCULAR_SAW.get())==1,"exactly one of each on respawn");
                });
                mc.setCameraEntity(mc.player);
                server.accept(p -> {
                    p.getScoreboard().removePlayerTeam(team);
                    p.server.getPlayerList().remove(peer.player());
                    peer.embedded().finishAndReleaseAll();
                });
                while(!frames.isEmpty()) frames.removeFirst().join();
                return true;
            }
        }
        if (tick>=10 && tick<=440) capture();
        return false;
    }

    private boolean story() {
        if (tick == 8) camera(.5,-56,-3.6,.5,-58.85,4.5);
        int t = tick-20;
        if (t >= MedicStoryboard.LENGTH) {
            mc.setCameraEntity(mc.player);
            server.accept(p -> {
                p.getScoreboard().removePlayerTeam(team);
                for (var extra : new IceActiveSmoke.Peer[]{peer,second}) {
                    p.server.getPlayerList().remove(extra.player());
                    extra.embedded().finishAndReleaseAll();
                }
            });
            while (!frames.isEmpty()) frames.removeFirst().join();
            check.accept(MedicStoryboard.drawn>0, "rendered preview geometry");
            return true;
        }
        if (t>=0) {
            if (t%80==0 || t==438 || t==502) server.accept(p ->
                    MedicStoryboard.scene(t,p,peer.player(),second.player(),enemy));
            if (t%80==0 && t<=400) {
                if (t==0 || t==320) camera(-1.22,-57.65,.3,.5,-58.84,4.5);
                else if (t==240) camera(.5,-54.0,-4.25,.5,-59.3,4.5);
                else camera(.5,-56.95,-2.65,.5,-58.84,4.5);
            }
            MedicStoryboard.tick=t;
            capture();
        }
        return false;
    }

    private void capture() {
        if (frames.size()>=6) frames.removeFirst().join();
        var image=Screenshot.takeScreenshot(mc.getMainRenderTarget());
        var file=output.resolve("%04d.png".formatted(tick));
        frames.add(CompletableFuture.runAsync(() -> {
            try (image) { image.writeToFile(file); }
            catch (Exception ex) { throw new IllegalStateException(ex); }
        }));
    }
}
