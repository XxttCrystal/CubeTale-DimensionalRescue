package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.IceEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.SilverRenderer;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.FrostWeather;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceSkills;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.FrostGuard;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceFx;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellIndicator;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastSource;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.effect.ColdEffects;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.*;

/** Isolated Silver Ash showcase and damage checks. All scenery is confined to the disposable test save. */
final class SilverSmoke {
    private final BiConsumer<Boolean,String> verify;
    static int cutsHeard;
    int shot = 100;
    private long entered = -1, age;
    private int camera = -1;
    private final Set<String> taken = new HashSet<>();
    private final List<String> shots = new ArrayList<>();
    private final List<Float> attached = new ArrayList<>(), sweep = new ArrayList<>();
    private Mob target, side;
    private FrostGuard guard;
    private boolean aliveNearExpiry;
    private ItemEntity dropped;
    private boolean attacking;
    private float physical;
    private ItemStack sword;

    SilverSmoke(BiConsumer<Boolean,String> verify) { this.verify = verify; }
    private void check(boolean ok, String text) { verify.accept(ok, "silver " + shot + " " + text); }
    private void picture(int tick, String name) {
        if (age >= tick && taken.add(name)) shots.add("active-silver-" + name);
    }
    private void next(ServerPlayer p) {
        // The client can read the new shot before the next server tick recomputes its age.
        entered = p.level().getGameTime();
        age = 0;
        shot++;
    }

    void hit(LivingDamageEvent.Post event) {
        if (!attacking) return;
        var source = event.getSource();
        if (source.is(DamageTypes.FREEZE)) {
            if (event.getEntity() == target) attached.add(event.getOriginalDamage());
            if (event.getEntity() == side) sweep.add(event.getOriginalDamage());
        } else if (source.is(DamageTypes.PLAYER_ATTACK) && event.getEntity() == target) physical = event.getOriginalDamage();
    }

    List<String> client(Minecraft mc) {
        if (camera != shot) {
            camera = shot;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = shot != 102 && shot != 103 && shot != 105 && shot != 109 && shot != 113 && shot != 115;
            switch (shot) {
                case 100 -> {
                    mc.gui.getChat().clearMessages(false);
                    check(com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.FrostPrism.ready(),"frost prism shader");
                    check(SilverRenderer.ready(), "uploaded mesh and both clips decoded");
                    var model = mc.getItemRenderer().getModel(RescueItems.SILVER_ASH.toStack(),mc.level,mc.player,0);
                    check(model.isCustomRenderer(), "custom renderer bound");
                    var sound = mc.getSoundManager().getSoundEvent(IceFx.SLASH_SOUND.getId());
                    check(sound != null && sound.getWeight() > 0, "slash audio resolved");
                    var rule = IceSkills.SLASH.get().targetRule(mc.player,0);
                    check(rule.indicators().stream().anyMatch(i -> i.shape() == SpellIndicator.Shape.CONE
                            && i.radius() == 7.5f && i.width() == 180), "client 7.5 block semicircle");
                    camera(mc,-2.85,1.31,.99, -.28,.87,.75);
                }
                case 101 -> camera(mc,-1.79,1.26,1.12, -.3,.81,.79);
                case 102 -> {
                    mc.gui.getChat().clearMessages(false);
                    mc.setCameraEntity(mc.player);
                }
                case 104 -> camera(mc,-3.41,1.75,3.27, 0,1.08,.65);
                case 106 -> camera(mc,-2.74,1.54,.67, -.27,.93,.58);
                case 107 -> camera(mc,-1.30,1.1,.84, -.26,.89,.78);
                case 108 -> camera(mc,.82,.49,.74, 0,.33,1.67);
                case 110 -> {
                    mc.setScreen(null);
                    camera(mc,-6.4,7.77,9.12, 0,1,2.16);
                }
                case 111 -> camera(mc,-.45,1.31,-8.45, 0,1.24,3.4);
                case 116 -> camera(mc,-3.4,1.76,2.34, -.16,1.07,.5);
                case 117 -> camera(mc,-1.43,1.06,.28, -.26,.90,.53);
                case 118 -> camera(mc,2.6,1.29,2.85, -.09,.99,.67);
                case 119 -> camera(mc,-8.9,11.9,3.4, -1.5,1,3.4);
                case 112 -> camera(mc,8.5,4.16,9.35, -.05,1.08,3.4);
                case 114 -> camera(mc,8.5,4.16,9.35, -.05,1.08,3.4);
                default -> mc.setCameraEntity(mc.player);
            }
        }
        if (shot == 119 && age >= 28 && taken.add("clean-finish"))
            check(!com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.IceScenes.posing(mc.player),
                    "cut pose released");
        if (shot == 109 && age >= 6 && mc.screen == null) mc.setScreen(new InventoryScreen(mc.player));
        if (shot == 112 && age > 47 && taken.add("snow-started"))
            check(FrostWeather.active(mc.level), "client squall during the five-second freeze");
        if (shot == 114 && age > 47 && taken.add("snow-ended"))
            check(!FrostWeather.active(mc.level) && !mc.level.isRaining(), "squall expires with vanilla weather unchanged");
        if (shot == 103) {
            double progress = Math.min(1,age/34.0);
            mc.player.setYRot((float) (-95 * Math.sin(progress * Math.PI)));
            mc.player.setXRot((float) (6 + 23 * Math.sin(progress * 2 * Math.PI)));
        }
        if (shot == 116) {
            double progress = Math.clamp((age-3)/43.0,0,1);
            mc.player.setYRot((float)(-68*Math.sin(progress*Math.PI*2)));
            mc.player.setYBodyRot(mc.player.getYRot());
            mc.player.setXRot((float)(13*Math.sin(progress*Math.PI*2)));
        }
        var out = List.copyOf(shots);
        shots.clear();
        return out;
    }

    private void refresh(ServerPlayer p) {
        SpellCaster.refresh(p, CharacterSkills.available(p));
        Mana.setWithOverflow(p, 420);
    }

    private void slash(ServerPlayer p) {
        refresh(p);
        check(SpellCaster.cast(p, IceSkills.SLASH, CastSource.PLAYER).succeeded(), "sword slash resolves");
    }

    boolean tick(ServerPlayer p, ServerPlayer ally) {
        if (entered < 0) entered = p.level().getGameTime();
        age = p.level().getGameTime() - entered;
        var world = p.serverLevel();
        switch (shot) {
            case 100 -> {
                if (sword == null) {
                    move(ally,-10,12,180,0);
                    move(p,0,0,0,4);
                    p.removeAllEffects();
                    p.setHealth(p.getMaxHealth());
                    p.setAbsorptionAmount(0);
                    check(p.getInventory().countItem(RescueItems.SILVER_ASH.get()) == 1, "no duplicate on role changes");
                    var bag = p.getInventory();
                    for (int i = 0; i < bag.getContainerSize(); i++) {
                        if (bag.getItem(i).is(RescueItems.SILVER_ASH)) { sword = bag.removeItemNoUpdate(i); break; }
                    }
                    p.setItemInHand(InteractionHand.MAIN_HAND,sword);
                    p.inventoryMenu.broadcastChanges();
                    refresh(p);
                    check(Math.abs(ModAttributes.value(p,"water_damage_resistance")-.65)<1e-6, "65% water resistance");
                    check(Math.abs(ModAttributes.value(p,"fire_damage_resistance")-.40)<1e-6, "40% fire resistance");
                }
                picture(39, "side");
                picture(104, "idle");
                if (age < 115) break;
                double damage = p.getAttributeValue(Attributes.ATTACK_DAMAGE), speed = p.getAttributeValue(Attributes.ATTACK_SPEED);
                check(Math.abs(damage-9)<1e-5 && Math.abs(speed-1.53)<1e-5, "7.5 x 1.20 and 1.8 x .85: " + damage + "/" + speed);
                next(p);
            }
            case 101 -> {
                picture(8, "detail");
                picture(31, "flow");
                if (age >= 43) next(p);
            }
            case 102 -> {
                picture(11, "first");
                if (age >= 35) next(p);
            }
            case 103 -> {
                picture(21, "turn");
                if (age < 37) break;
                move(p,0,0,0,3);
                target = dummy(p,0,1.96);
                side = dummy(p,.84,1.98);
                next(p);
            }
            case 104 -> {
                if (age >= 14 && taken.add("attack")) {
                    attacking = true;
                    p.swing(InteractionHand.MAIN_HAND,true);
                    p.attack(target);
                    attacking = false;
                }
                picture(17,"swing");
                picture(19,"swing-end");
                if (age < 34) break;
                check(Math.abs(physical-9)<.02, "primary player_attack " + physical);
                check(attached.size()==2 && attached.contains(4f) && attached.stream().anyMatch(v -> Math.abs(v-1.8)<.01),
                        "one flat ice hit and one Cold Edge " + attached);
                check(!sweep.contains(4f), "sweep never receives the weapon component " + sweep);
                check(target.hasEffect(IceEffects.BITE), "native passive applied");
                int before = attached.size();
                target.setInvulnerable(true);
                attacking = true;
                p.attack(target);
                attacking = false;
                check(attached.size()==before, "cancelled primary has no extra hit");
                side.discard();
                target.discard();
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.setItemInHand(InteractionHand.OFF_HAND, sword);
                next(p);
            }
            case 105 -> {
                picture(18,"left");
                if (age < 29) break;
                p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
                p.setItemInHand(InteractionHand.MAIN_HAND,sword);
                world.setWeatherParameters(0,400,true,false);
                next(p);
            }
            case 106 -> {
                picture(83,"rain");
                if (age < 98) break;
                world.setWeatherParameters(600,0,false,false);
                for (int y=-60;y<=-59;y++) for (int x=-1;x<=1;x++) for (int z=-1;z<=2;z++)
                    world.setBlock(new BlockPos(x,y,z), Blocks.WATER.defaultBlockState(),Block.UPDATE_CLIENTS);
                next(p);
            }
            case 107 -> {
                picture(17,"water");
                if (age < 30) break;
                for (int y=-59;y>=-60;y--) for (int x=-10;x<=10;x++) for (int z=-10;z<=10;z++) {
                    var pos = new BlockPos(x,y,z);
                    if (world.getBlockState(pos).is(Blocks.WATER))
                        world.setBlock(pos, Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
                }
                move(p,0,0,0,5);
                p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                p.removeEffect(IceEffects.SHIELD);
                dropped = new ItemEntity(world,.5,-59.78,2.17,sword.copy());
                dropped.setDeltaMovement(Vec3.ZERO);
                dropped.setNeverPickUp();
                world.addFreshEntity(dropped);
                next(p);
            }
            case 108 -> {
                picture(8,"drop");
                picture(25,"drop2");
                if (age < 36) break;
                dropped.discard();
                p.setItemInHand(InteractionHand.MAIN_HAND,sword);
                next(p);
            }
            case 109 -> {
                picture(12,"inventory");
                if (age < 19) break;
                if (FrostStudio.ENABLED) p.server.tickRateManager().setTickRate(10);
                move(p,0,0,0,2);
                target = dummy(p,-.87,3.65);
                side = dummy(p,2.85,2.45);
                next(p);
            }
            case 110,111 -> {
                int delay = shot == 110 ? 42 : 16;
                if (age >= delay && taken.add("slash" + shot)) {
                    Mob edge = dummy(p,0,7.58), beyond = dummy(p,0,8.21);
                    slash(p);
                    check(edge.hasEffect(ColdEffects.CHILL) && !beyond.hasEffect(ColdEffects.CHILL),
                            "hit box just in 7.5 included, outside excluded");
                    edge.discard();
                    beyond.discard();
                }
                picture(delay+2,"draw" + shot);
                picture(delay+4,"cut" + shot);
                picture(delay+33,"settle" + shot);
                if (age < delay+36) break;
                check(target.hasEffect(ColdEffects.CHILL) && side.hasEffect(ColdEffects.CHILL), "both sides hit");
                if (shot == 111) {
                    if (FrostStudio.ENABLED) p.server.tickRateManager().setTickRate(20);
                    move(p,0,0,0,4);
                    move(ally,0,7,180,0);
                    ally.removeAllEffects();
                    refresh(p);
                }
                next(p);
            }
            case 112 -> {
                if (age >= 16 && taken.add("pact")) check(SpellCaster.cast(p,IceSkills.PACT,CastSource.PLAYER).succeeded(), "pact cast");
                picture(54,"blizzard");
                if (age < 73) break;
                check(target.hasEffect(ColdEffects.FROZEN) && p.hasEffect(IceEffects.EDGE), "snow accompanies freeze");
                next(p);
            }
            case 113 -> {
                picture(14, "blizzard-first");
                if (age >= 28) next(p);
            }
            case 114 -> {
                picture(19,"blizzard-late");
                picture(54,"clear");
                if (age >= 58) {
                    check(!target.hasEffect(ColdEffects.FROZEN) && target.hasEffect(ColdEffects.CHILL), "freeze ended, chill remains");
                    target.discard();
                    side.discard();
                    p.removeAllEffects();
                    move(ally,10,11,180,0);
                    move(p,0,0,0,9);
                    if (FrostStudio.ENABLED) p.server.tickRateManager().setTickRate(10);
                    next(p);
                }
            }
            case 115 -> {
                if (age >= 15 && taken.add("first-slash")) slash(p);
                picture(18,"first-cut");
                picture(20,"first-follow");
                if (age < 51) break;
                if (FrostStudio.ENABLED) p.server.tickRateManager().setTickRate(20);
                next(p);
            }
            case 116 -> {
                picture(12,"pivot");
                picture(24,"pivot2");
                if (age >= 50) {
                    p.removeEffect(IceEffects.SHIELD);
                    move(p,0,0,0,3);
                    next(p);
                }
            }
            case 117 -> {
                picture(18,"grip");
                if (age >= 28) next(p);
            }
            case 118 -> {
                picture(14,"reverse");
                if (age >= 31) {
                    check(p.getMainHandItem().is(RescueItems.SILVER_ASH), "starter still equipped");
                    move(p,0,0,0,0);
                    p.removeEffect(IceEffects.SHIELD);
                    if (FrostStudio.ENABLED) p.server.tickRateManager().setTickRate(10);
                    next(p);
                }
            }
            case 119 -> {
                // A clear field lets us check the silhouette and separation of the two crescents.
                picture(10,"rend-idle");
                if (age >= 14 && taken.add("clean-slash")) slash(p);
                picture(16,"rend-open");
                picture(20,"rend");
                picture(24,"rend-hold");
                // At 16 ticks the first end is gone and the late sampling region has not started fading.
                picture(30,"rend-fade");
                picture(35,"rend-tip");
                picture(39,"rend-glints");
                picture(48,"rend-clear");
                if (age >= 52) {
                    check(cutsHeard == 4, "one audio cue per slash: " + cutsHeard);
                    refresh(p);
                    check(SpellCaster.cast(p,IceSkills.COMMAND,CastSource.PLAYER).succeeded(), "guard cast");
                    guard = world.getEntitiesOfClass(FrostGuard.class,p.getBoundingBox().inflate(4)).getFirst();
                    check(Math.abs(guard.getAttributeValue(Attributes.MOVEMENT_SPEED)-.325)<1e-6, "guard moves at 0.325");
                    p.server.tickRateManager().setTickRate(60);
                    next(p);
                }
            }
            case 120 -> {
                if (age >= 755 && age < 800) aliveNearExpiry = !guard.isRemoved() && guard.isAlive();
                if (age >= 802) {
                    p.server.tickRateManager().setTickRate(20);
                    check(aliveNearExpiry && guard.isRemoved() && guard.tickCount == 800,
                            "40 second lifetime, ticks=" + guard.tickCount);
                    return true;
                }
            }
        }
        return false;
    }
}
