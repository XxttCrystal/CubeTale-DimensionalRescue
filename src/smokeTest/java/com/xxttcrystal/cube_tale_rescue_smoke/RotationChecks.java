package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives.Weapon;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.ThreefoldRotation;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.RelicSalvo;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class RotationChecks {
    private final BiConsumer<String,Boolean> check;
    private ServerPlayer player;
    private Cow front, rear, ally, blocked, flank, far;
    private final List<Cow> herd = new ArrayList<>();
    private long start;
    private double spearStartZ;
    private boolean observedDashStep;
    volatile Throwable failure;
    volatile boolean done;
    volatile String capture;
    RotationChecks(BiConsumer<String,Boolean> check) { this.check=check; }
    private void near(String label,double value,double expect) { check.accept(label+": "+value,Math.abs(value-expect)<.001); }
    private boolean cast() { return SpellCaster.cast(player,ThreefoldRotation.SKILL,CastSource.PLAYER).succeeded(); }
    private boolean salvo() { return SpellCaster.cast(player,RelicSalvo.SKILL,CastSource.PLAYER).succeeded(); }
    private int charges() { return SpellCaster.charges(player,ThreefoldRotation.SKILL).current(); }
    private void role(String id) { player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2),id); }
    private Cow cow(double dx,double dz) {
        var entity=EntityType.COW.create(player.serverLevel());
        entity.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200); entity.setHealth(200); entity.setNoAi(true); entity.setNoGravity(true);
        entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);entity.moveTo(20.5+dx,-60,20.5+dz); player.serverLevel().addFreshEntity(entity); herd.add(entity); return entity;
    }
    private void face(float yaw) { player.connection.teleport(20.5,-60,20.5,yaw,3); player.setYHeadRot(yaw); }
    private void wall(int dx,int dz,boolean solid) { for (int height=0;height<3;height++)player.serverLevel().setBlockAndUpdate(new BlockPos(20+dx,-60+height,20+dz),(solid?Blocks.STONE:Blocks.AIR).defaultBlockState()); }
    void start(ServerPlayer owner) {
        player=owner;
        check.accept("rotation unavailable outside selected role",!cast());
        role("character set "+Characters.STARIVER+" force"); face(0);
        check.accept("first fixed Stariver slot grants production skill",CharacterSkills.available(player).getFirst()==ThreefoldRotation.SKILL.get());
        player.getAttribute(ModAttributes.get("mana_regen")).setBaseValue(0);
        player.getInventory().setItem(player.getInventory().selected, new ItemStack(Items.STICK));
        Mana.set(player,34);
        check.accept("low mana rotates nothing and spends no layer",!cast() && charges()==3 && StariverPassives.weapon(player).orElseThrow()==Weapon.SPEAR && !StariverPassives.guarded(player));
        check.accept("failed cast keeps unrelated main hand; initial skill 1 previews next sword",player.getMainHandItem().is(Items.STICK) && ThreefoldRotation.SKILL.get().targetRule(player,0).indicators().getFirst().shape()==SpellIndicator.Shape.CONE);
        Mana.set(player,45);
        check.accept("skill 2 from unrelated hand starts shared cycle with spear and draws sword",salvo() && StariverPassives.hasEffect(player,Weapon.SPEAR) && player.getMainHandItem().is(RescueItems.GALE_SWORD) && charges()==3);
        StariverPassives.switchTo(player,Weapon.SPEAR);
        Mana.set(player,200);
        front=cow(0,3.4);rear=cow(0,-3.4);ally=cow(2,2);blocked=cow(-2.8,2.8);flank=cow(2.6,3.9);far=cow(1.4,7.9);
        wall(-1,1,true);
        var board=player.getScoreboard(); var team=board.addPlayerTeam("rotation_ally"); board.addPlayerToTeam(player.getScoreboardName(),team);board.addPlayerToTeam(ally.getScoreboardName(),team);
        start=player.level().getGameTime();
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,(PlayerTickEvent.Post event)->{
            if(event.getEntity()!=player || failure!=null || done)return;
            try { step((int)(player.level().getGameTime()-start)); } catch(Throwable error) {failure=error;}
        });
    }
    private void step(int age) {
        switch(age) {
            case 3 -> {
                var wind = ThreefoldRotation.SKILL.get().targetRule(player,0).indicators().getFirst();
                check.accept("skill 1 previews next sword from spear state",wind.shape()==SpellIndicator.Shape.CONE && wind.radius()==6 && wind.width()==150);
                player.getInventory().setItem(player.getInventory().selected, new ItemStack(Items.STICK));
                ((com.xxttcrystal.cube_tale_dimensional_rescue.mixin.EquipmentRefreshAccess)player).rescue$refreshEquipment();
                check.accept("skill 1 switches to sword from unrelated hand then attacks",cast() && player.getMainHandItem().is(RescueItems.GALE_SWORD) && StariverPassives.sequenceWeapon(player).orElseThrow()==Weapon.SWORD);
                near("first sweep uses freshly equipped 7.5 attack",200-front.getHealth(),7.5*1.625*Math.sqrt(1.1*1.2));
                near("rear outside sword sector",rear.getHealth(),200);near("sword does not cleave through wall",blocked.getHealth(),200);
                near("sword ignores ally",ally.getHealth(),200);near("mana after first cast",Mana.get(player),165);
                var status=SpellCaster.charges(player,ThreefoldRotation.SKILL);
                check.accept("one layer spent; spear boon scales 200 ticks to 170 with fixed 50 tick gate",status.current()==2 && status.rechargeRemaining()==170 && status.intervalRemaining()==50);
                check.accept("interval cannot trigger another form",!cast() && player.getMainHandItem().is(RescueItems.GALE_SWORD));
                player.hurt(player.damageSources().generic(),1);check.accept("first cast grants and consumes guard",!StariverPassives.guarded(player));
            }
            case 6 -> { capture="wind"; face(180); player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(61); }
            case 8 -> near("second sword sweep does not fire early",rear.getHealth(),200);
            case 9 -> {
                near("second sweep tracks turned player and keeps opening snapshot",200-rear.getHealth(),7.5*1.625*Math.sqrt(1.1*1.2));
                near("old facing not hit twice after turn",200-front.getHealth(),7.5*1.625*Math.sqrt(1.1*1.2));
                check.accept("second swing neither rearms guard nor consumes layer",!StariverPassives.guarded(player) && charges()==2);near("second swing does not cost mana",Mana.get(player),165);
            }
            case 52 -> { face(0);check.accept("still blocked after 49 ticks",!cast()); }
            case 53 -> {
                var earth = ThreefoldRotation.SKILL.get().targetRule(player,0).indicators().getFirst();
                check.accept("queued axe previews its rectangle",earth.shape()==SpellIndicator.Shape.LINE && earth.radius()==8 && earth.width()==4);
                player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1);
                // The footprint, including the cow's half-width, must be wholly outside the four-block strip.
                check.accept("flank hitbox outside axe strip",flank.getBoundingBox().minX>player.getX()+2);
                float before=front.getHealth(), edge=flank.getHealth();check.accept("second cast switches to axe then attacks",cast() && player.getMainHandItem().is(RescueItems.EARTH_AXE));
                near("axe uses attack and square-root spell scaling",before-front.getHealth(),9*1.2*4.15*Math.sqrt(1.1*1.2));check.accept("axe reaches the eighth block",far.getHealth()<200);
                far.setHealth(200);
                near("axe excludes targets outside its width",flank.getHealth(),edge);near("axe excludes ally",ally.getHealth(),200);
                player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1);
            }
            case 56 -> capture="earth";
            case 102 -> { face(0);wall(0,5,true); }
            case 103 -> {
                var spear = ThreefoldRotation.SKILL.get().targetRule(player,0).indicators().getFirst();
                var aim = ThreefoldRotation.SKILL.get().previewTarget(player,1,0).position(player.level()).orElseThrow();
                check.accept("queued spear previews the collision-clipped corridor",spear.shape()==SpellIndicator.Shape.PATH && Math.abs(spear.width()-.70)<1e-5 && aim.z>24 && aim.z<25);
                double before = player.getZ();
                check.accept("third cast switches to spear and starts dash using last layer",cast() && player.getMainHandItem().is(RescueItems.STORM_SPEAR) && charges()==0);
                near("cast itself does not teleport the player",player.getZ(),before);near("three casts cost 105",Mana.get(player),95);
            }
            case 104,105,106,107,108,109,110,111 -> {
                if (player.getZ()>20.55 && player.getZ()<24) { observedDashStep=true;capture="lightning"; }
            }
            case 116 -> {
                check.accept("observed an intermediate position before the wall",observedDashStep);
                check.accept("dash stops before solid wall",player.getZ()>24 && player.getZ()<25);
                near("behind-wall enemy untouched",far.getHealth(),200);
                near("spear hits each swept target only once",200-front.getHealth(),7.5*1.625*Math.sqrt(1.1*1.2) + 9*1.2*4.15*Math.sqrt(1.1*1.2) + 1.7*6.5*1.2*Math.sqrt(1.1*1.2));
            }
            case 154 -> check.accept("zero charges blocks after interval",!cast() && Mana.get(player)==95);
            case 172 -> check.accept("not recovered at 169 ticks",charges()==0);
            case 173 -> check.accept("one sequential layer at 170 ticks",charges()==1);
            case 183 -> {
                face(0);wall(0,5,false);Mana.set(player,200);
                front.setHealth(200);check.accept("recovered layer casts sword",cast());
            }
            case 189 -> {
                near("both sweeps include the lingering axe attack bonus",200-front.getHealth(),2*7.5*1.2*1.625*Math.sqrt(1.1*1.2));
                SpellCaster.clearCooldowns(player);check.accept("skill 2 uses current sword then switches to axe",salvo() && StariverPassives.sequenceWeapon(player).orElseThrow()==Weapon.AXE);
                face(0);wall(0,1,true);player.connection.teleport(20.5,-60,21-player.getBbWidth()/2,0,3);
                check.accept("fully blocked spear still consumes cast and grants boon",cast() && charges()==2 && StariverPassives.hasEffect(player,Weapon.SPEAR));
            }
            case 194 -> {
                near("touching wall cannot move forward",player.getZ(),21-player.getBbWidth()/2);wall(0,1,false);
                role("character remove");role("character set "+Characters.STARIVER+" force");Mana.set(player,100);
                SpellCaster.clearCooldowns(player);face(0);StariverPassives.switchTo(player,Weapon.AXE);
            }
            case 199 -> {
                spearStartZ=player.getZ();check.accept("skill 1 after explicit axe setup switches to spear",cast() && player.getMainHandItem().is(RescueItems.STORM_SPEAR));
            }
            case 213 -> {
                double distance=player.getZ()-spearStartZ;
                check.accept("unblocked spear finishes eight blocks ahead after movement sync: " + distance,Math.abs(distance-8)<.2);face(0);
                SpellCaster.clearCooldowns(player);front.setHealth(200);check.accept("last sword cast before role change",cast());role("character remove");
            }
            case 219 -> {near("leaving role cancels delayed second sweep",200-front.getHealth(),7.5*1.625*Math.sqrt(1.1*1.2));herd.forEach(Cow::discard);done=true;}
        }
    }
}
