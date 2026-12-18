package com.xxttcrystal.cube_tale_rescue_smoke;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.BladeScene;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.StariverBlades;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.CastInputClient;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.ClientSpellState;
import com.xxttcrystal.cube_tale_magic_lib.spell.ActiveSpellSlots;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellSlots;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageClassification;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageTransformEvent;
import com.xxttcrystal.cube_tale_magic_lib.combat.CombatPipeline;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Vector3f;

import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

@EventBusSubscriber(modid=CharacterSmokeFixtures.MOD_ID,value=Dist.CLIENT)
public final class StariverWeaponReview {
    private static StariverWeaponReview suite;
    private final Minecraft mc=Minecraft.getInstance();
    private final List<String> checks=new ArrayList<>();
    private final boolean gripReview=Boolean.getBoolean("cubetale.weaponGripReview");
    private final List<Item> items=gripReview ? List.of(RescueItems.STORM_SPEAR.get(),RescueItems.GALE_SWORD.get(),RescueItems.EARTH_AXE.get(),RescueItems.DRAGON_GOD_SWORD.get())
            : List.of(RescueItems.STORM_SPEAR.get(),RescueItems.GALE_SWORD.get(),RescueItems.EARTH_AXE.get());
    private final String[] names={"storm_spear","gale_sword","earth_axe","dragon_god_sword"};
    private record Bonus(String type, float amount) {}
    private final List<Bonus> weaponBonuses = List.of(new Bonus("lightning", 2), new Bonus("wind", 2.5F), new Bonus("earth", 3));
    private final List<Bonus> observed = new ArrayList<>();
    private final long timeout=System.nanoTime()+240_000_000_000L;
    private int stage, age, hand;
    private Cow victim;
    private final StariverPassiveChecks passives = new StariverPassiveChecks(this::check);
    private final RotationChecks rotation = new RotationChecks(this::check);
    private final RelicSalvoChecks salvo = new RelicSalvoChecks(this::check);
    private final ClarityChecks clarity = new ClarityChecks(this::check);
    private boolean selectedWard, pressedWard;
    private final BladeChecks blades = new BladeChecks(this::check);
    private net.minecraft.world.entity.Entity bladeCamera;
    private boolean bladeRespawn;
    private int movingFrames, inclinedFrames, stepChanges, lastLead;
    private final BladeCapeChecks cape=new BladeCapeChecks();
    @SubscribeEvent public static void walkDuringDance(MovementInputUpdateEvent event){
        if(suite==null || suite.stage!=19 || suite.mc.player!=event.getEntity())return;
        // Exercise ordinary client movement, including acceleration, friction and the stop.
        long time=event.getEntity().level().getGameTime()-suite.blades.start;
        if(time>=1600 && time<1668){
            event.getInput().up=true;
            event.getInput().forwardImpulse=1;
            if(time>=1622 && time<1639){
                event.getInput().left=true;
                event.getInput().leftImpulse=1;
            }
        }
    }
    private void bladeView(long time){
        if(mc.level==null||mc.player==null)return;
        if(time>=824 && time<841 && mc.player.isDeadOrDying()&&!bladeRespawn){bladeRespawn=true;mc.player.respawn();}
        boolean observer=(time>=24&&time<84)||(time>=235&&time<310)||(time>=350&&time<411)
                ||(time>=632&&time<690)||(time>=1704&&time<1796);
        mc.options.hideGui=observer || time>=1575;
        if(time>=1575 && time<1704){
            // Movement packets require the local player to own the camera.
            if(mc.getCameraEntity()!=mc.player)mc.setCameraEntity(mc.player);
            mc.options.setCameraType(time>=1632 && time<1680 ? CameraType.THIRD_PERSON_BACK : CameraType.THIRD_PERSON_FRONT);
            if(time>=1610 && time<1665 && mc.player.getPosition(0).distanceTo(mc.player.position())>.08
                    && mc.getEntityRenderDispatcher().getRenderer(mc.player) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer){
                var model=renderer.getModel();
                com.xxttcrystal.cube_tale_dimensional_rescue.client.BladeScene.pose(model,mc.player,0);
                movingFrames++;
                if(forward(model.body)>0.08)inclinedFrames++;
                double gap=footZ(model.rightLeg)-footZ(model.leftLeg);
                if(Math.abs(gap)>3){
                    int lead=gap>0?1:-1;
                    if(lastLead!=0 && lastLead!=lead)stepChanges++;
                    lastLead=lead;
                }
            }
            return;
        }
        if(observer){
            if(bladeCamera==null||bladeCamera.level()!=mc.level)bladeCamera=EntityType.MARKER.create(mc.level);
            var target=mc.level.getEntity(blades.focusId);var subject=mc.player.position();
            var mid=target!=null?subject.lerp(target.position(),.5):subject;
            var eye=time>=1704 && time<1752?mid.add(-3.4,1.6,-1.5):time>=1752?mid.add(-1.6,1.8,3.8)
                    :time<235?mid.add(-2.5,2.05,4.25):mid.add(4.3,1.8,1.65);
            var dir=mid.add(0,1.2,0).subtract(eye);
            bladeCamera.moveTo(eye.x,eye.y,eye.z,(float)Math.toDegrees(Math.atan2(-dir.x,dir.z)),(float)-Math.toDegrees(Math.atan2(dir.y,dir.horizontalDistance())));bladeCamera.setOldPosAndRot();
            mc.setCameraEntity(bladeCamera);mc.options.setCameraType(CameraType.FIRST_PERSON);
        }else {if(mc.getCameraEntity()==bladeCamera)mc.setCameraEntity(mc.player);mc.options.setCameraType(time<131||time>=315&&time<348?CameraType.FIRST_PERSON:CameraType.THIRD_PERSON_BACK);}
    }
    private static double forward(net.minecraft.client.model.geom.ModelPart part){
        return Math.cos(part.yRot)*Math.sin(part.xRot);
    }
    private static double footZ(net.minecraft.client.model.geom.ModelPart leg){
        return leg.z+12*forward(leg);
    }
    private int clarityShots;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("cubetale.stariverWeapons")) return;
        if (suite==null) suite=new StariverWeaponReview();
        suite.tick();
    }
    private void next(){stage++;age=0;}
    private void check(String name,boolean ok){if(!ok)throw new AssertionError(name); checks.add(name);}
    private void server(Consumer<ServerPlayer> action){var srv=mc.getSingleplayerServer();var id=mc.player.getUUID();srv.submit(()->action.accept(srv.getPlayerList().getPlayer(id))).join();}
    private void shot(String name)throws Exception{try(var img=Screenshot.takeScreenshot(mc.getMainRenderTarget())){img.writeToFile(mc.gameDirectory.toPath().resolve(name+".png"));}}
    // Take one image per rendered world tick. Synchronous screenshot writes
    // in a tick loop can starve movement packets at large window sizes.
    private final java.util.ArrayDeque<CompletableFuture<Void>> bladeWrites=new java.util.ArrayDeque<>();
    private int bladeFrame=-1;
    @SubscribeEvent public static void renderBlades(RenderFrameEvent.Post event) throws Exception {
        if(suite==null || suite.stage!=19 || suite.bladeFrame<0)return;
        var directory=suite.mc.gameDirectory.toPath().resolve("animation-frames");
        Files.createDirectories(directory);
        var file=directory.resolve("blade-"+suite.bladeFrame+".png");
        suite.bladeFrame=-1;
        if(suite.bladeWrites.size()>=5)suite.bladeWrites.removeFirst().join();
        var frame=Screenshot.takeScreenshot(suite.mc.getMainRenderTarget());
        suite.bladeWrites.add(CompletableFuture.runAsync(()->{
            try(frame){
                if(frame.getWidth()<=854)frame.writeToFile(file);
                else try(var small=new com.mojang.blaze3d.platform.NativeImage(
                        frame.format(),854,Math.max(1,854*frame.getHeight()/frame.getWidth()),false)){
                    frame.resizeSubRectTo(0,0,frame.getWidth(),frame.getHeight(),small);
                    small.writeToFile(file);
                }
            }catch(java.io.IOException error){throw new java.io.UncheckedIOException(error);}
        },net.minecraft.Util.ioPool()));
    }

    private void clipFrame(String name,int frame)throws Exception {
        var directory=mc.gameDirectory.toPath().resolve("animation-frames");Files.createDirectories(directory);
        try(var nativeFrame=Screenshot.takeScreenshot(mc.getMainRenderTarget());var small=new com.mojang.blaze3d.platform.NativeImage(nativeFrame.format(),480,Math.max(1,480*nativeFrame.getHeight()/nativeFrame.getWidth()),false)){
            nativeFrame.resizeSubRectTo(0,0,nativeFrame.getWidth(),nativeFrame.getHeight(),small);small.writeToFile(directory.resolve(name+"-"+frame+".png"));
        }
    }
    private void checkGrip(Item item, ItemDisplayContext view, boolean left, PoseStack pose){
        if(item==RescueItems.EARTH_AXE.get() || !(view.firstPerson() || view==ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || view==ItemDisplayContext.THIRD_PERSON_LEFT_HAND))return;
        var vanillaPose=new PoseStack();
        mc.getItemRenderer().getModel(new ItemStack(Items.IRON_SWORD),mc.level,mc.player,0).applyTransform(view,vanillaPose,left);
        var palm=vanillaPose.last().pose().transformPosition(new Vector3f(-4.5f,-4.5f,0).div(16));
        var grip=item==RescueItems.STORM_SPEAR.get()?new Vector3f(-2.25f,-2.25f,0):item==RescueItems.GALE_SWORD.get()?new Vector3f(-4.75f,-4.75f,0):new Vector3f(0,-9.2f,-.25f);
        check(item+" "+view+" grip on vanilla palm", pose.last().pose().transformPosition(grip.div(16)).distance(palm)<.001f/16);
    }
    private void checkMelee(ServerPlayer player, String name, Bonus... expected) {
        observed.clear();
        victim.invulnerableTime = 0;
        player.attack(victim);
        check(name + " direct melee bonuses " + observed, observed.equals(List.of(expected)));
    }

    private void tick(){
        if(stage<0)return;
        try{
            if(System.nanoTime()>timeout)throw new AssertionError("Timeout at stage "+stage);
            age++;
            switch(stage){
                case 0 -> {
                    if(mc.getOverlay()!=null||mc.screen==null||!(mc.screen instanceof TitleScreen)&&!mc.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen"))return;
                    mc.options.pauseOnLostFocus=false;mc.options.onboardAccessibility=false;
                    var rules=new GameRules();rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false,null);
                    mc.createWorldOpenFlows().createFreshLevel("stariver-"+UUID.randomUUID(),new LevelSettings("Stariver",GameType.SURVIVAL,false,Difficulty.NORMAL,true,rules,WorldDataConfiguration.DEFAULT),new WorldOptions(17,false,false),access->access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),new TitleScreen());next();
                }
                case 1 -> {
                    if(mc.screen==null||!mc.screen.getClass().getSimpleName().equals("CharacterSelectionScreen"))return;
                    mc.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow().setValue("Stariver");
                    mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).filter(b->b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().endsWith(".confirm")).findFirst().orElseThrow().onPress();next();
                }
                case 2 -> {
                    if(mc.player==null||mc.screen!=null||Characters.selectedId(mc.player).filter(Characters.STARIVER::equals).isEmpty())return;
                    if (Boolean.getBoolean("cubetale.bladeReview")) {
                        mc.getTutorial().setStep(TutorialSteps.NONE);mc.options.pauseOnLostFocus=false;mc.options.hideGui=false;
                        check("screen scale zero suppresses both participants and observers",com.xxttcrystal.cube_tale_dimensional_rescue.client.BladeScene.screenStrength(true,0,0)==0&&com.xxttcrystal.cube_tale_dimensional_rescue.client.BladeScene.screenStrength(false,8,0)==0);
                        check("observer strength falls to half at 8 and zero at 16",com.xxttcrystal.cube_tale_dimensional_rescue.client.BladeScene.screenStrength(false,8,1)==.5&&com.xxttcrystal.cube_tale_dimensional_rescue.client.BladeScene.screenStrength(false,16,1)==0);
                        server(blades::start);stage=19;age=0;return;
                    }
                    if (Boolean.getBoolean("cubetale.spearAnimationReview")) {
                        mc.getTutorial().setStep(TutorialSteps.NONE);mc.options.hideGui=false;
                        SpearAnimationChecks.curves(this::check);server(p->SpearAnimationChecks.world(p,this::check));
                        SpearAnimationChecks.tabs(mc,this::check);stage=18;age=0;hand=0;return;
                    }
                    if (Boolean.getBoolean("cubetale.stariverSkillsReview")) {
                        mc.getTutorial().setStep(TutorialSteps.NONE);
                        mc.options.setCameraType(CameraType.FIRST_PERSON);
                        server(p -> p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), "character remove"));
                        stage=12; age=0; return;
                    }
                    if (Boolean.getBoolean("cubetale.clarityReview")) {
                        mc.getTutorial().setStep(TutorialSteps.NONE); mc.options.hideGui=false;
                        mc.options.setCameraType(CameraType.FIRST_PERSON); server(clarity::start); stage=15; age=0; return;
                    }
                    server(p->{
                        var level=p.serverLevel();check("initial spear only", p.getInventory().countItem(items.get(0))==1 && p.getInventory().countItem(items.get(1))==0 && p.getInventory().countItem(items.get(2))==0);
                        check("initial server stance, without guard or boon", StariverPassives.weapon(p).orElseThrow()==StariverPassives.Weapon.SPEAR && !StariverPassives.guarded(p) && !StariverPassives.hasEffect(p,StariverPassives.Weapon.SPEAR));
                        level.setDayTime(6000);p.teleportTo(.5,-60,.5);p.setYRot(0);p.setXRot(3);
                        for(int column=-3;column<=3;column++)for(int row=-61;row<=-57;row++)level.setBlockAndUpdate(new BlockPos(column,row,5),Blocks.SMOOTH_STONE.defaultBlockState());
                        for(int i=0;i<items.size();i++){
                            int column=items.size()-1-2*i;
                            var frame=new ItemFrame(level,new BlockPos(column,-59,4),Direction.NORTH);frame.setItem(new ItemStack(items.get(i)));level.addFreshEntity(frame);
                            var drop=new ItemEntity(level,column+.5,-59.8,3,new ItemStack(items.get(i)));drop.setDeltaMovement(0,0,0);drop.setNeverPickUp();level.addFreshEntity(drop);
                            p.getInventory().setItem(i,new ItemStack(items.get(i)));
                        }
                        if(gripReview){ SpearChecks.run(p,this::check); return; }
                        p.getAttribute(ModAttributes.get("spell_power")).setBaseValue(2);
                        victim=EntityType.COW.create(level);victim.setNoAi(true);victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(300);victim.setHealth(300);victim.moveTo(3.5,-60,1.5);level.addFreshEntity(victim);
                    });
                    if(!gripReview)NeoForge.EVENT_BUS.addListener((DamageTransformEvent e)->{
                        if(e.getEntity()!=victim)return;var src=e.getOriginalSource();var key=src.typeHolder().unwrapKey().orElseThrow().location();
                        if(key.getNamespace().equals("cube_tale_magic_lib")){
                            check(key + " attributed direct melee with matching branch", src.getEntity() instanceof ServerPlayer
                                    && src.getDirectEntity() == src.getEntity() && CombatPipeline.isDirectAttack(victim, src)
                                    && DamageClassification.branch(src).location().equals(key));
                            observed.add(new Bonus(key.getPath(), e.getOriginalAmount()));
                        }
                    });

                    if(gripReview) for(var entry:com.xxttcrystal.cube_tale_magic_lib.item.Spears.STANDARD){
                        var model=mc.getItemRenderer().getModel(entry.toStack(),mc.level,mc.player,0);
                        for(var ctx:ItemDisplayContext.values()){
                            if(ctx==ItemDisplayContext.NONE || ctx==ItemDisplayContext.HEAD)continue;
                            var transformed=model.applyTransform(ctx,new PoseStack(),ctx==ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx==ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
                            boolean hand=ctx.firstPerson() || ctx==ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || ctx==ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
                            var quads=transformed.getQuads(null,null,RandomSource.create(0));check(entry.getId()+" "+ctx+" spear sprite",!quads.isEmpty() && quads.stream().allMatch(quad->quad.getSprite().contents().name().getPath().equals("item/"+entry.getId().getPath()+(hand?"_in_hand":""))));
                        }
                    }
                    for(var item:items){var stack=new ItemStack(item);var baked=mc.getItemRenderer().getModel(stack,mc.level,mc.player,0);
                        for(var ctx:List.of(ItemDisplayContext.GUI,ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,ItemDisplayContext.FIRST_PERSON_LEFT_HAND,ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,ItemDisplayContext.THIRD_PERSON_LEFT_HAND,ItemDisplayContext.GROUND,ItemDisplayContext.FIXED)){
                            var pose=new PoseStack();boolean left=ctx==ItemDisplayContext.FIRST_PERSON_LEFT_HAND||ctx==ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
                            var model=baked.applyTransform(ctx,pose,left);
                            if(gripReview)checkGrip(item,ctx,left,pose);
                            var quads=model.getQuads(null,null,RandomSource.create(0));int size=ctx==ItemDisplayContext.GUI?16:item==RescueItems.DRAGON_GOD_SWORD.get()?128:32;
                            check(item+" "+ctx+" baked sprite "+size,!quads.isEmpty()&&quads.stream().allMatch(q->q.getSprite().contents().width()==size && q.getSprite().contents().height()==size && q.getSprite().contents().name().getNamespace().equals("cube_tale_dimensional_rescue")));
                        }
                    }
                    mc.getTutorial().setStep(TutorialSteps.NONE);mc.options.hideGui=false;next();
                }
                case 3 -> {
                    boolean dragon=items.get(hand)==RescueItems.DRAGON_GOD_SWORD.get();
                    if(age==1){
                        mc.player.getInventory().selected=hand;
                        if(dragon)server(p->p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2),"character set "+BlackDragonBoss.ID+" force"));
                    }
                    if(age<12 || !mc.player.getMainHandItem().is(items.get(hand)))return;
                    if(dragon && Characters.selectedId(mc.player).filter(BlackDragonBoss.ID::equals).isEmpty())return;
                    if(!gripReview)server(p->{
                        double damage=p.getAttributeValue(Attributes.ATTACK_DAMAGE);check(names[hand]+" physical base",Math.abs(damage-new double[]{6.5,7.5,9}[hand])<1e-6);
                        check(names[hand]+" attack speed",Math.abs(p.getAttributeValue(Attributes.ATTACK_SPEED)-new double[]{1.4,1.6,1.1}[hand]*1.15)<1e-5);
                        check(names[hand]+" armor penetration points",Math.abs(ModAttributes.value(p,"armor_penetration")-(hand==0?5:4))<1e-6);
                        check(names[hand]+" no final damage penetration",Math.abs(ModAttributes.value(p,"final_damage_penetration"))<1e-6);
                        check(names[hand]+" movement",Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED)-(hand==1?.1025:.1))<1e-6);
                        if(hand==0){victim.moveTo(.5,-60,3.6);p.setYRot(0);p.setXRot(7);}
                        checkMelee(p, names[hand], weaponBonuses.get(hand), new Bonus("magic", (float)(damage * .15 * 2)));
                    });
                    mc.player.setYRot(0);mc.player.setXRot(3);mc.player.setYHeadRot(0);mc.options.setCameraType(CameraType.FIRST_PERSON);next();
                }
                case 4 -> {
                    if(age==10){shot(names[hand]+"-first");mc.options.mainHand().set(HumanoidArm.LEFT);mc.player.setMainArm(HumanoidArm.LEFT);}
                    if(age<20)return;
                    shot(names[hand]+"-first-left");mc.options.mainHand().set(HumanoidArm.RIGHT);mc.player.setMainArm(HumanoidArm.RIGHT);
                    mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);mc.options.fov().set(45);next();
                }
                case 5 -> {
                    mc.player.yBodyRot=mc.player.yBodyRotO=-58;
                    if(age==12){shot(names[hand]+"-third");mc.options.mainHand().set(HumanoidArm.LEFT);mc.player.setMainArm(HumanoidArm.LEFT);}
                    if(age<22)return;
                    shot(names[hand]+"-third-left");mc.options.mainHand().set(HumanoidArm.RIGHT);mc.player.setMainArm(HumanoidArm.RIGHT);
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.fov().set(70);if(++hand<items.size()){stage=3;age=0;}else{if(gripReview)mc.player.getInventory().selected=8;next();}
                }
                case 6 -> {if(age<7)return;shot("frames-drops");mc.options.hideGui=false;mc.setScreen(new InventoryScreen(mc.player));next();}
                case 7 -> {
                    if(age<6)return;shot("inventory");mc.setScreen(null);if(gripReview){
                        server(p->{int slot=0;for(var entry:com.xxttcrystal.cube_tale_magic_lib.item.Spears.STANDARD)p.getInventory().setItem(slot++,entry.toStack());p.inventoryMenu.broadcastChanges();});
                        hand=0;age=0;stage=16;return;
                    }
                    server(p->{p.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);});next();
                }
                case 8 -> {
                    if (age < 12) return;
                    server(p -> {
                        checkMelee(p, "unarmed", new Bonus("magic", .3F));
                        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                        ((com.xxttcrystal.cube_tale_dimensional_rescue.mixin.EquipmentRefreshAccess)p).rescue$refreshEquipment();
                        checkMelee(p, "ordinary iron sword", new Bonus("magic", 1.8F));
                        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2),"character remove");
                        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(items.get(0)));
                    });
                    next();
                }
                case 9 -> {
                    if (age < 15) return;
                    server(p -> {
                        checkMelee(p, "non-Stariver gets only the spear bonus", weaponBonuses.getFirst());
                        passives.start(p);
                    });
                    next();
                }
                case 10 -> {
                    if(age<5 || StariverPassives.weapon(mc.player).orElse(null)!=StariverPassives.Weapon.SWORD)return;
                    check("owner receives sword stance and guard",StariverPassives.guarded(mc.player) && StariverPassives.hasEffect(mc.player,StariverPassives.Weapon.SWORD));
                    server(passives::checkEquipped);next();
                }
                case 11 -> {
                    if(!passives.expired)return;
                    server(passives::finish);next();
                }
                case 12 -> {
                    if(mc.player==null || StariverPassives.weapon(mc.player).isPresent())return;
                    check("owner clears stance on leaving role",!StariverPassives.guarded(mc.player));server(rotation::start);next();
                }
                case 13 -> {
                    if (rotation.failure != null) throw new AssertionError(rotation.failure);
                    if (rotation.capture != null) { shot("threefold-"+rotation.capture); rotation.capture=null; }
                    if (rotation.done) { server(salvo::start); next(); }
                }
                case 14 -> {
                    if (salvo.failure != null) throw new AssertionError(salvo.failure);
                    if (salvo.done) { server(clarity::start); next(); }
                }
                case 15 -> {
                    if (clarity.failure != null) throw new AssertionError(clarity.failure);
                    long remaining=com.xxttcrystal.cube_tale_dimensional_rescue.spell.StillClarity.remaining(mc.player);
                    if (clarityShots==0 && remaining>10 && remaining<47) {
                        shot("clarity-hud"); mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); clarityShots++;
                    } else if (clarityShots==1 && remaining>5 && remaining<29) { shot("clarity-rings"); clarityShots++; }
                    else if (clarityShots==2 && clarity.counterTick>0 && mc.level.getGameTime()>=clarity.counterTick+3) { shot("clarity-blink"); clarityShots++; }
                    if (clarity.requestWard && !clarity.clientCleared) {
                        int slot = ActiveSpellSlots.CHARACTER_START + 2;
                        if (!selectedWard) {
                            SpellSlots.requestSelect(mc.player, slot);
                            selectedWard = true;
                        } else if (!pressedWard && ActiveSpellSlots.selected(mc.player) == slot && StariverBlades.dual(mc.player)
                                && BladeScene.dancing(mc.player, 0) && ClientSpellState.marker(mc.player).isPresent()) {
                            var key = CastInputClient.CAST.getKey();
                            net.minecraft.client.KeyMapping.click(key);
                            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.InputEvent.Key(
                                    key.getValue(), 0, org.lwjgl.glfw.GLFW.GLFW_PRESS, 0));
                            pressedWard = true;
                        } else if (pressedWard && remaining > 0 && !StariverBlades.dual(mc.player)
                                && !BladeScene.posing(mc.player) && ClientSpellState.marker(mc.player).isEmpty()) {
                            clarity.clientCleared = true;
                        }
                    }
                    if (clarity.done) {
                        check("client switches from dance pose and marker to ward", pressedWard && clarity.clientCleared);
                        check("client ward sync and three frames captured", clarityShots == 3);
                        finish(null);
                    }
                }
                case 19 -> {
                    if(blades.failure!=null)throw new AssertionError(blades.failure);
                    long t=mc.level.getGameTime()-blades.start;
                    if(t>=1575 && t<1796 && mc.getEntityRenderDispatcher().getRenderer(mc.player)
                            instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer){
                        cape.attach(mc);
                        cape.sample(mc.player,renderer);
                    }
                    bladeView(t);
                    if(t>=20&&t<=410||t>=632&&t<=688||t>=790&&t<=840||t>=1575&&t<=1795)bladeFrame=(int)t;
                    if(t==48||t==104||t==247||t==327||t==366||t==1613||t==1638||t==1720||t==1782)shot("dual-"+t);
                    if(blades.done){
                        for(var write:bladeWrites)write.join();
                        cape.restore();
                        check(cape.summary(),true);
                        check("moving pose samples "+movingFrames,movingFrames>=15);
                        check("forward lean during travel "+inclinedFrames,inclinedFrames>=movingFrames*.9);
                        check("alternating foot contacts "+stepChanges,stepChanges>=4);
                        finish(null);
                    }
                }
                case 16 -> {
                    var item=com.xxttcrystal.cube_tale_magic_lib.item.Spears.STANDARD.get(hand);
                    if(age==1)mc.player.getInventory().selected=hand;
                    if(age<12 || !mc.player.getMainHandItem().is(item.get()))return;
                    if(mc.options.getCameraType().isFirstPerson()) { shot(item.getId().getPath()+"-first"); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);age=2;return; }
                    mc.player.yBodyRot=mc.player.yBodyRotO=-58;
                    if(age<19)return;
                    shot(item.getId().getPath()+"-third");mc.options.setCameraType(CameraType.FIRST_PERSON);age=0;
                    if(++hand==6){mc.setScreen(new InventoryScreen(mc.player));stage=17;}
                }
                case 17 -> { if(age<8)return;shot("vanilla-spears-inventory");mc.setScreen(null);finish(null); }
                case 18 -> {
                    boolean storm=hand>=4, left=(hand&2)!=0, external=(hand&1)!=0;
                    var side=left?HumanoidArm.LEFT:HumanoidArm.RIGHT;
                    var item=storm?RescueItems.STORM_SPEAR.get():com.xxttcrystal.cube_tale_magic_lib.item.Spears.STANDARD.get(2).get();
                    String label=(storm?"storm":"iron")+"-"+(left?"left":"right")+(external?"-third":"-first");
                    if(age==1){mc.options.mainHand().set(side);mc.player.setMainArm(side);
                        mc.options.setCameraType(external?CameraType.THIRD_PERSON_FRONT:CameraType.FIRST_PERSON);
                        server(p->{p.setMainArm(side);p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(item));p.inventoryMenu.broadcastChanges();});}
                    if(!left && age>=30 && age<=88 && (age%2)==0)clipFrame(label,age);
                    if(age==33){check(label+" held spear synced",mc.player.getMainHandItem().is(item));shot(label+"-idle");
                        if(storm){var view=external?(left?ItemDisplayContext.THIRD_PERSON_LEFT_HAND:ItemDisplayContext.THIRD_PERSON_RIGHT_HAND):(left?ItemDisplayContext.FIRST_PERSON_LEFT_HAND:ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);var pose=new PoseStack();mc.getItemRenderer().getModel(mc.player.getMainHandItem(),mc.level,mc.player,0).applyTransform(view,pose,left);checkGrip(item,view,left,pose);}
                        net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());}
                    if(age==34) check(label+" real attack key starts local jab",mc.player.swinging);
                    if(age==38){check(label+" visible swing",mc.player.swinging && mc.player.getAttackAnim(1)>0);server(p->check(label+" server accepted network jab",p.swinging && p.getAttackStrengthScale(0)<1));var renderer=mc.gameRenderer.itemInHandRenderer;var equip=net.minecraft.client.renderer.ItemInHandRenderer.class.getDeclaredField("mainHandHeight");equip.setAccessible(true);
                        check(label+" jab does not lower equip height",equip.getFloat(renderer)>.97f);shot(label+"-stab");}
                    if(age==60){mc.options.keyUse.setDown(true);}
                    if(age==66){check(label+" started charging",mc.player.isUsingItem());shot(label+"-raise");}
                    if(age==84){check(label+" sustained charge",mc.player.getTicksUsingItem()>12);shot(label+"-charge");mc.options.keyUse.setDown(false);}
                    if(age==93){check(label+" released",!mc.player.isUsingItem());if(++hand==8)finish(null);else age=0;}
                }
            }
        }catch(Throwable fail){finish(fail);}
    }
    private void finish(Throwable error){stage=-1;try(var writer=Files.newBufferedWriter(mc.gameDirectory.toPath().resolve("review.json"))){new GsonBuilder().setPrettyPrinting().create().toJson(Map.of("status",error==null?"passed":"failed","checks",checks,"failure",error==null?"":error.toString()),writer);}catch(Exception failed){throw new IllegalStateException(failed);}if(mc.level!=null)mc.level.disconnect();if(mc.getSingleplayerServer()!=null)mc.disconnect(new TitleScreen());mc.stop();}
}
