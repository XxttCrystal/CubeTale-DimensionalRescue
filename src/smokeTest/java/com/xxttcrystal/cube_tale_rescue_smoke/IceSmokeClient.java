package com.xxttcrystal.cube_tale_rescue_smoke;

import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.*;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.CombatActions;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ForcedEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.effect.*;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.nio.file.Files;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

@EventBusSubscriber(modid = CharacterSmokeFixtures.MOD_ID, value = Dist.CLIENT)
public final class IceSmokeClient {
    private static IceSmokeClient suite;
    private final Minecraft mc = Minecraft.getInstance();
    private final List<String> checks = new ArrayList<>();
    private final long deadline = System.nanoTime()+380_000_000_000L;
    private final IceActiveSmoke actives = new IceActiveSmoke(this::check);
    private final FrostStudio studio = new FrostStudio();
    private int stage, ticks;
    private boolean checkedStarter;

    @SubscribeEvent public static void sound(net.neoforged.neoforge.client.event.sound.PlaySoundEvent e) {
        if (Boolean.getBoolean("cubetale.iceSilverOnly") && e.getSound() != null
                && e.getSound().getLocation().equals(com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceFx.SLASH_SOUND.getId()))
            SilverSmoke.cutsHeard++;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post e) {
        if (!Boolean.getBoolean("cubetale.iceSmoke")) return;
        if (suite == null) suite = new IceSmokeClient();
        suite.advance();
    }

    @SubscribeEvent public static void frame(RenderFrameEvent.Post event) {
        if (!FrostStudio.ENABLED || suite == null || suite.stage != 8 || suite.mc.level == null) return;
        try { suite.studio.capture(suite.mc, suite.actives.step()); }
        catch (Exception failed) { suite.finish(failed); }
    }

    @SubscribeEvent public static void guardHit(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
        if (suite != null && suite.stage == 8 && !event.getEntity().level().isClientSide)
            suite.actives.guardHit(event);
    }

    @SubscribeEvent public static void guardRatio(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (suite != null && suite.stage == 8 && !event.getEntity().level().isClientSide)
            suite.actives.guardRatio(event);
    }

    @SubscribeEvent public static void castEnded(com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent.End event) {
        if (suite != null && suite.stage == 8) suite.actives.ended(event);
    }

    private void check(boolean condition,String name) {
        if (!condition) throw new AssertionError(name);
        checks.add(name);
    }
    private void close(double a,double b,String name) { check(Math.abs(a-b)<.0001,name+" "+a+" expected "+b); }
    private void server(Consumer<ServerPlayer> test) {
        var srv = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        srv.submit(() -> test.accept(srv.getPlayerList().getPlayer(id))).join();
    }

    private void counters(ServerPlayer p) {
        var movement = p.getAttribute(Attributes.MOVEMENT_SPEED);
        double speed = movement.getValue();
        double attack = p.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double projectile = ModAttributes.value(p,"projectile_velocity_multiplier");
        p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED,120));
        double attackSpeed = p.getAttributeValue(Attributes.ATTACK_SPEED);
        var stone = Blocks.STONE.defaultBlockState();
        float mining = p.getDigSpeed(stone,p.blockPosition());
        check(p.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN,40,2)),"fatigue retained");
        close(p.getEffect(MobEffects.DIG_SLOWDOWN).getDuration(),20,"fatigue resistance");
        close(p.getAttributeValue(Attributes.ATTACK_SPEED),attackSpeed,"fatigue counter preserves curse and haste");
        close(p.getDigSpeed(stone,p.blockPosition()),mining,"direct mining penalty neutralized");
        p.removeEffect(MobEffects.DIG_SLOWDOWN);
        p.removeEffect(MobEffects.DIG_SPEED);
        check(p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,40)),"slow retained");
        close(p.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getDuration(),20,"slow resistance");
        close(movement.getValue(),speed,"slow counter preserves curse");
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,40,2));
        close(movement.getValue(),speed,"amplifier replacement");
        check(p.addEffect(new MobEffectInstance(ContentEffects.DRAGON_FEAR,40)),"mixed effect retained");
        close(movement.getValue(),speed,"stacked speed counters");
        close(ModAttributes.value(p,"projectile_velocity_multiplier"),projectile,"projectile counter");
        close(p.getAttributeValue(Attributes.ATTACK_DAMAGE),attack*.8,"non-speed penalty remains");
        p.removeEffect(ContentEffects.DRAGON_FEAR);
        p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        close(movement.getValue(),speed,"stacked counters removed");

        check(p.addEffect(new MobEffectInstance(ExtremeSlowness.EFFECT,80)),"ramping slow retained");
        var pair = IceCounters.id(ExtremeSlowness.ID);
        close(movement.getModifier(pair).amount(),9,"live 90 percent slow counter");
        for (var operation : AttributeModifier.Operation.values()) {
            double amount = operation == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL ? -1 : -.025;
            movement.removeModifier(ExtremeSlowness.ID);
            movement.addTransientModifier(new AttributeModifier(ExtremeSlowness.ID,amount,operation));
            IceCounters.refresh(p);
            close(movement.getValue(),speed,"live counter " + operation);
        }
        p.removeEffect(ExtremeSlowness.EFFECT);
        check(!movement.hasModifier(pair),"counter removed with source");
        close(movement.getValue(),speed,"curse restored");
    }

    private void mechanics(ServerPlayer p) {
        close(ModAttributes.all().size(),72,"attributes");
        close(ModAttributes.value(p,"effect_resistance"),.5,"resistance");
        close(ModAttributes.value(p,"water_damage_resistance"),.65,"water resistance");
        close(ModAttributes.value(p,"fire_damage_resistance"),.4,"fire resistance");
        close(ModAttributes.value(p,"max_mana"),200,"mana");
        close(ModAttributes.value(p,"mana_regen"),.007,"curse");
        close(p.getAttributeValue(Attributes.ATTACK_DAMAGE),1.2,"attack");
        close(ModAttributes.value(p,"metal_power"),0,"metal disabled");
        var poison = new MobEffectInstance(MobEffects.POISON,101);
        p.addEffect(poison);
        close(p.getEffect(MobEffects.POISON).getDuration(),51,"round half up");
        close(poison.getDuration(),101,"template unchanged");
        p.removeEffect(MobEffects.POISON);
        counters(p);
        check(!ForcedEffects.apply(p,new MobEffectInstance(ColdEffects.FROZEN,40),null),"ice immunity");
        check(!p.canFreeze(),"powder snow immunity");
        var cow = EntityType.COW.create(p.serverLevel());
        cow.setPos(p.getX()+3,p.getY(),p.getZ());
        cow.setNoAi(true);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        cow.setHealth(100);
        p.serverLevel().addFreshEntity(cow);
        var res = cow.getAttribute(ModAttributes.get("effect_resistance"));
        res.setBaseValue(-.5);
        cow.addEffect(poison);
        close(cow.getEffect(MobEffects.POISON).getDuration(),152,"negative resistance");
        res.setBaseValue(.9);
        cow.addEffect(new MobEffectInstance(MobEffects.HUNGER,5));
        close(cow.getEffect(MobEffects.HUNGER).getDuration(),1,"half tick");
        check(!cow.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,4)),"round to zero");
        res.setBaseValue(1);
        check(!cow.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,40)),"100 percent");
        check(cow.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,-1)),"infinite");
        check(cow.addEffect(new MobEffectInstance(MobEffects.REGENERATION,15)),"benefit");
        ForcedEffects.apply(cow,new MobEffectInstance(ColdEffects.FROZEN,60),p);
        close(cow.getEffect(ColdEffects.FROZEN).getDuration(),60,"forced");
        res.setBaseValue(0);
        cow.addEffect(new MobEffectInstance(ColdEffects.FROZEN,20));
        close(cow.getEffect(ColdEffects.FROZEN).getDuration(),20,"overwrite");
        cow.addEffect(new MobEffectInstance(ColdEffects.CHILL,500));
        cow.addEffect(new MobEffectInstance(ColdEffects.CHILL,200));
        close(cow.getEffect(ColdEffects.CHILL).getDuration(),600,"chill cap");
        close(ModAttributes.value(cow,"water_damage_resistance"),-.5,"water debuffs");
        close(ActionRestrictions.rollMultiplier(cow),0,"roll");
        check(ActionRestrictions.stunned(cow),"freeze");
        CombatActions.hurt(cow,p.damageSources().playerAttack(p),1);
        close(cow.getHealth(),100-1.4-4*.24*1.7,"four hits");
        close(cow.getEffect(IceEffects.BITE).getDuration(),100,"frostbite");
        cow.addEffect(new MobEffectInstance(IceEffects.BITE,15));
        close(cow.getEffect(IceEffects.BITE).getDuration(),15,"bite overwrite");
        IceEffects.BITE.get().applyEffectTick(cow,0);
        check(cow.isFullyFrozen(),"vanilla full freeze");
        cow.removeAllEffects();
        IcePassives.grantShield(p);
        IcePassives.grantShield(p);
        IcePassives.grantShield(p);
        IcePassives.grantShield(p);
        close(IcePassives.layers(p),3,"self cap");
        close(ModAttributes.value(p,"final_damage_resistance"),.15,"shield resistance");
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().mobAttack(cow),10);
        close(p.getHealth(),14.5,"flat after ratio");
        Vitality.grantAbsorption(p,3,3);
        p.invulnerableTime = 0;
        cow.invulnerableTime = 0;
        double before = cow.getHealth();
        p.hurt(p.damageSources().mobAttack(cow),20);
        close(p.getHealth(),14.5,"block health");
        close(p.getAbsorptionAmount(),3,"preserve absorption");
        close(IcePassives.layers(p),2,"consume");
        close(p.getEffect(Invulnerability.EFFECT).getDuration(),4,"four ticks");
        close(before-cow.getHealth(),1.44,"counter once");
        check(cow.hasEffect(ColdEffects.FROZEN),"counter freeze");
        close(ModAttributes.value(p,"final_damage_resistance"),.1,"after spending one shield");
        p.removeEffect(Invulnerability.EFFECT);
        p.setHealth(2);
        p.invulnerableTime=0;
        p.hurt(p.damageSources().mobAttack(cow),9);
        close(p.getHealth(),2,"lethal below threshold");
        close(IcePassives.layers(p),1,"lethal consumes one layer");
        close(p.getAbsorptionAmount(),3,"lethal keeps yellow health");
        cow.discard();
        p.addEffect(new MobEffectInstance(IceEffects.EDGE,60));
        close(ModAttributes.value(p,"cooldown_multiplier"),.75,"edge");
        close(ModAttributes.value(p,"effect_resistance"),1.5,"edge resist");
        var dummy = EntityType.COW.create(p.serverLevel());
        dummy.setPos(p.getX()+2,p.getY(),p.getZ());
        p.serverLevel().addFreshEntity(dummy);
        CombatActions.hurt(dummy,p.damageSources().playerAttack(p),1);
        close(dummy.getEffect(IceEffects.DEVOUR).getDuration(),160,"edge hit applies devour");
        close(ModAttributes.value(dummy,"final_damage_resistance"),-.2,"devour resistance");
        dummy.discard();
        p.removeEffect(IceEffects.EDGE);
        p.setHealth(20);
        p.removeEffect(IceEffects.SHIELD);
    }

    private void visual(ServerPlayer p) {
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,120));
        try { CharacterSelection.setCharacter(p,Characters.EMPTY,true); }
        catch (Exception e) { throw new RuntimeException(e); }
        close(ModAttributes.value(p,"effect_resistance"),0,"role reset");
        close(ModAttributes.value(p,"water_damage_resistance"),0,"water reset");
        close(ModAttributes.value(p,"fire_damage_resistance"),0,"fire reset");
        var movement = p.getAttribute(Attributes.MOVEMENT_SPEED);
        double slowed = movement.getValue();
        check(p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),"slow survives role change");
        p.addEffect(new MobEffectInstance(IceEffects.PACT,120));
        close(movement.getValue(),slowed/.85*1.25,"pact counters existing slow");
        close(ModAttributes.value(p,"final_damage_penetration"),.2,"pact");
        check(IcePassives.active(p),"shares passives");
        check(!p.addEffect(new MobEffectInstance(ColdEffects.CHILL,200)),"pact prevents chill");
        close(ModAttributes.value(p,"cooldown_multiplier"),.8,"pact cooldown");
        for(int i=0;i<3;i++) IcePassives.grantShield(p);
        close(IcePassives.layers(p),2,"ally cap");
        p.removeEffect(IceEffects.PACT);
        close(movement.getValue(),slowed,"slow resumes on pact expiry");
        p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        close(movement.getValue(),slowed/.85,"no leaked counter after pact");
        p.removeEffect(IceEffects.SHIELD);
        p.addEffect(new MobEffectInstance(ColdEffects.CHILL,160,0,false,false,true));
    }

    private int idleLight, fullLight, idleEarly, idleLate, fullEarly, fullLate;

    // Ignore the snowy border of the test arena. Compare the same view before and during
    // the cut so a valid but fully transparent shader cannot pass on sparks alone.
    private static int brightPixels(com.mojang.blaze3d.platform.NativeImage image, int top, int bottom) {
        int count = 0;
        for (int y = top; y < bottom; y++)
            for (int x = image.getWidth()/4; x < image.getWidth()*3/4; x++) {
                int pixel = image.getPixelRGBA(x, y);
                if ((pixel >> 16 & 255) > 165 && (pixel >> 8 & 255) > 100) count++;
            }
        return count;
    }

    private void shot(String name) throws Exception {
        try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(mc.gameDirectory.toPath().resolve(name+".png"));
            if (!FrostStudio.ENABLED || !name.startsWith("active-silver-rend")) return;
            // Camera 119 looks across the arc. The first strokes are at the bottom, the last at the top.
            int height = image.getHeight();
            int early = brightPixels(image,height*2/3,height*7/8);
            int late = brightPixels(image,height/4,height*5/12);
            int light = brightPixels(image,height/4,height*7/8);
            switch (name) {
                case "active-silver-rend-idle" -> {
                    idleLight = light;
                    idleEarly = early;
                    idleLate = late;
                }
                case "active-silver-rend" -> {
                    fullLight = light-idleLight;
                    fullEarly = early-idleEarly;
                    fullLate = late-idleLate;
                    check(fullLight > image.getWidth()*height/200 && fullEarly > 0 && fullLate > 0,
                            "visible crescent light, pixel delta " + fullLight);
                }
                case "active-silver-rend-hold" -> check(light-idleLight > fullLight*.90,
                        "full crescent persists, delta " + (light-idleLight));
                case "active-silver-rend-fade" -> {
                    check(early-idleEarly < fullEarly*.55, "first strokes fade, delta " + (early-idleEarly));
                    check(late-idleLate > fullLate*.80, "last strokes remain bright, delta " + (late-idleLate));
                }
                case "active-silver-rend-glints" -> check(light-idleLight > 0 && light-idleLight < fullLight*.25,
                        "stars remain after the blade, delta " + (light-idleLight));
                case "active-silver-rend-clear" -> check(light-idleLight < fullLight*.10, "afterglow clears");
            }
        }
    }

    private void showIcons() throws Exception {
        String[] ids = {"frost_chain","rending_frost","frost_command","ice_coffin","winter_pact",
                "frost_edge","frost_ward","ice_immunity"};
        String[] names = {"霜曳","裂寒","冰敕","霜柩","凛","寒锋","镇身","不侵"};
        var icons = new ArrayList<ResourceLocation>();
        for (int i=0; i<ids.length; i++) {
            var path = ResourceLocation.fromNamespaceAndPath("cube_tale_dimensional_rescue",
                    "textures/gui/" + (i<5 ? "spell/" : "passive/") + ids[i] + ".png");
            try (var stream = mc.getResourceManager().open(path);
                 var image = com.mojang.blaze3d.platform.NativeImage.read(stream)) {
                check(image.getWidth()==32 && image.getHeight()==32, path.toString());
            }
            icons.add(path);
        }
        mc.setScreen(new Screen(Component.literal("超维救援  /  冰系技能")) {
            @Override public void render(GuiGraphics g, int mx, int my, float delta) {
                int cx=width/2, top=height/2-162;
                g.fillGradient(0,0,width,height,0xff101f36,0xff070e19);
                for (int row=0; row<3; row++) {
                    int y=top+row*128;
                    g.fill(cx-228,y+4,cx-63,y+5,0xff355977);
                    g.fill(cx+63,y+4,cx+228,y+5,0xff355977);
                    g.drawCenteredString(font,new String[]{"主动技能","被动技能","技能栏  /  16 px"}[row],cx,y,0x94dffa);
                }
                for (int i=0; i<icons.size(); i++) {
                    int x=cx+(i<5 ? i-2 : i-6)*94, y=top+26+(i<5 ? 0 : 128);
                    g.fill(x-34,y-2,x+34,y+66,0xff467393);
                    g.blit(icons.get(i),x-32,y,64,64,0,0,32,32,32,32);
                    g.drawCenteredString(font,names[i],x,y+76,0xe1f4ff);
                    int sx=cx+(i-4)*36+10, sy=top+286;
                    g.fill(sx-3,sy-3,sx+19,sy+19,i<5 ? 0xff8893a3 : 0xffdde8f0);
                    g.blit(icons.get(i),sx,sy,16,16,0,0,32,32,32,32);
                }
            }
        });
    }

    private void next() { stage++; ticks=0; }
    private void advance() {
        if (stage<0) return;
        try {
            if (System.nanoTime()>deadline) throw new AssertionError("timeout "+stage+" "+mc.screen);
            if (++ticks<6) return;
            switch(stage) {
                case 0 -> {
                    if (mc.getOverlay()!=null || mc.screen==null || !(mc.screen instanceof TitleScreen)
                            && !mc.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen")) return;
                    mc.options.pauseOnLostFocus=false;
                    mc.options.onboardAccessibility=false;
                    mc.options.guiScale().set(2);
                    mc.resizeDisplay();
                    if (Boolean.getBoolean("cubetale.iceIconsOnly")) {
                        showIcons();
                        stage=7;
                        ticks=0;
                        return;
                    }
                    mc.getTutorial().setStep(TutorialSteps.NONE);
                    if (Boolean.getBoolean("cubetale.iceBackground")) mc.options.pauseOnLostFocus = false;
                    var rules=new GameRules();
                    rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false,null);
                    mc.createWorldOpenFlows().createFreshLevel("ice-"+UUID.randomUUID(),
                            new LevelSettings("ice",GameType.SURVIVAL,false,Difficulty.NORMAL,true,rules,WorldDataConfiguration.DEFAULT),
                            new WorldOptions(13,false,false),
                            a -> a.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                            new TitleScreen());
                    next();
                }
                case 1 -> {
                    if (mc.screen==null || !mc.screen.getClass().getSimpleName().equals("CharacterSelectionScreen")) return;
                    mc.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                            .findFirst().orElseThrow().setValue("ice_emoji");
                    next();
                }
                case 2 -> {
                    shot("choice");
                    mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                            .filter(b -> b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().endsWith(".confirm"))
                            .findFirst().orElseThrow().onPress();
                    next();
                }
                case 3 -> {
                    if (ticks < 85 || mc.player==null || mc.screen!=null || !Characters.selectedId(mc.player).filter(Characters.ICE::equals).isPresent()) return;
                    if (!checkedStarter) {
                        server(p -> {
                            var sword = com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems.SILVER_ASH.get();
                            var bag = p.getInventory();
                            check(bag.countItem(sword) == 1, "one Silver Ash on first selection");
                            // Keep the existing bare-hand reference values for all passive and skill tests.
                            if (p.getMainHandItem().is(sword)) {
                                var stack = bag.removeItemNoUpdate(bag.selected);
                                check(bag.getItem(35).isEmpty(), "free storage slot for starter");
                                bag.setItem(35, stack);
                            }
                        });
                        checkedStarter = true;
                        ticks = 76;
                        return;
                    }
                    if (Boolean.getBoolean("cubetale.iceActivesOnly") || Boolean.getBoolean("cubetale.iceSilverOnly")
                            || Boolean.getBoolean("cubetale.iceCommandOnly")
                            || Boolean.getBoolean("cubetale.iceChainOnly") || Boolean.getBoolean("cubetale.iceCoffinOnly")) {
                        stage = 8;
                        return;
                    }
                    mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    server(this::mechanics);
                    check(mc.getMobEffectTextures().get(ColdEffects.CHILL).contents().name().equals(ColdEffects.CHILL.getId()),
                            "bundled chill fallback");
                    next();
                }
                case 4 -> {
                    if (ticks<325) return;
                    server(p -> { close(IcePassives.layers(p),1,"regenerated"); visual(p); });
                    next();
                }
                case 5 -> {
                    if (ticks<28) return;
                    shot("chill");
                    server(p -> p.addEffect(new MobEffectInstance(ColdEffects.FROZEN,100,0,false,false,true)));
                    next();
                }
                case 7 -> {
                    if (ticks<20 || mc.getOverlay()!=null) return;
                    shot("skill-icons");
                    finish(null);
                }
                case 6 -> {
                    if (ticks<28) return;
                    check(ActionRestrictions.stunned(mc.player),"client frozen");
                    mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                    check(mc.screen==null,"inventory blocked");
                    shot("frozen");
                    stage = 8;
                }
                case 8 -> {
                    server(actives::tick);
                    for (String name : actives.client(mc)) shot(name);
                    if (actives.done()) finish(null);
                }
            }
        } catch(Throwable failure) { finish(failure); }
    }

    private void finish(Throwable failure) {
        actives.ranges.restore(mc);
        try { studio.flush(); }
        catch (Exception writeError) { if (failure == null) failure = writeError; }
        if (failure!=null) LogUtils.getLogger().error("Ice smoke failed at {} / {}",stage,actives.step(),failure);
        var report = Map.of("status", failure == null ? "passed" : "failed", "stage", stage, "checks", checks,
                "failure",failure == null ? "" : failure.toString());
        stage = -1;
        String filename = Boolean.getBoolean("cubetale.iceIconsOnly") ? "skill-icons.json" : "report.json";
        try (var writer = Files.newBufferedWriter(mc.gameDirectory.toPath().resolve(filename))) {
            new GsonBuilder().setPrettyPrinting().create().toJson(report,writer);
        } catch(Exception e) { throw new IllegalStateException(e); }
        if (mc.level!=null) mc.level.disconnect();
        if (mc.getSingleplayerServer()!=null) mc.disconnect(new TitleScreen());
        mc.stop();
    }
}
