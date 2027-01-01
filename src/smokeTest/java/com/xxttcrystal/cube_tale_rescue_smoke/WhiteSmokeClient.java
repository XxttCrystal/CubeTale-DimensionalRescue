package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.trace.TraceClient;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.trace.TraceScreen;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TracePackets;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.LocalCharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TracePackets.Change;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TraceService;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.Stage;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.trace.TraceClient;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.trace.TraceScreen;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.EmpressBow;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteBlade;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhitePassives;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastSource;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.ClientSpellState;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellIcons;
import java.nio.file.Files;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Fresh local world, native render target snapshots and server-side gameplay assertions. */
@EventBusSubscriber(modid = CharacterSmokeFixtures.MOD_ID, value = Dist.CLIENT)
public final class WhiteSmokeClient {
    private static final boolean FUN = Boolean.getBoolean("cubetale.funReview");
    private FunReview fun;
    private EclipseReview eclipse;
    private FunVisualChecks funVisuals;
    private FunFilm reaper;
    private static final boolean LANMAO = Boolean.getBoolean("cubetale.lanmaoReview");
    private static final boolean ONE36 = Boolean.getBoolean("cubetale.one36Review");
    private One36Review one36;
    private LanmaoReview lanmao;
    private LanmaoFilm recital;
    private static final boolean MAOFEI = Boolean.getBoolean("cubetale.maofeiReview");
    private MaofeiFilm film;
    @SubscribeEvent public static void maofeiFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) {
        if (suite != null && suite.stage == 36 && suite.funVisuals != null && suite.error == null) {
            try {
                String shot=suite.funVisuals.crossingFrame(suite.mc);
                if (shot!=null) suite.captures.add(shot);
            } catch (Exception e) { suite.error=e; }
        }
        if (suite != null && suite.stage == 37 && suite.reaper != null) suite.reaper.capture();
        if (suite != null && suite.stage == 25 && suite.film != null) suite.film.capture();
        if (suite != null && suite.stage == 28 && suite.recital != null) suite.recital.capture();
    }
    private final MaofeiReview maofei = new MaofeiReview(this::check);
    private static final boolean AMPOULE = Boolean.getBoolean("cubetale.ampouleReview");
    private AmpouleReview ampoule;
    private static final boolean STRATEGIES = Boolean.getBoolean("cubetale.strategiesReview");
    private final StrategiesReview strategies = new StrategiesReview(this::recordCheck);
    private static final boolean BINGTANG = STRATEGIES || AMPOULE || Boolean.getBoolean("cubetale.bingtangReview");
    private static volatile WhiteSmokeClient suite;
    private final Minecraft mc = Minecraft.getInstance();
    private final long deadline = System.nanoTime() + 360_000_000_000L;
    private final List<String> checks = Collections.synchronizedList(new ArrayList<>());
    private final Set<String> captures = new TreeSet<>();
    private final List<String> failures = Collections.synchronizedList(new ArrayList<>());
    private final WhiteChecks game = new WhiteChecks(this::recordCheck);
    private final IcePactReview pact = new IcePactReview(this::recordCheck);
    private volatile int stage;
    private final WhitePreview preview = new WhitePreview();
    private volatile Throwable error;
    private int ticks, bought;
    private boolean sawStyx, sawRecall, drew, fired;
    private UUID player;
    private BowReview bow;
    private DragonReview dragon;
    private VeilReview veil;
    private KnifeReview knives;
    private FangReview fang;
    private DossierReview dossiers;

    @SubscribeEvent
    public static void audio(net.neoforged.neoforge.client.event.sound.PlaySoundEvent event) {
        if (suite != null && suite.stage==27 && suite.lanmao!=null && event.getSound()!=null)
            suite.lanmao.hear(event.getSound());
        if (suite != null && suite.stage==10 && suite.dragon!=null && event.getSound()!=null)
            suite.dragon.hear(event.getSound().getLocation().getPath());
    }

    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    public static void shake(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        if (suite != null && suite.stage==10 && suite.dragon!=null) suite.dragon.sampleRoll(event.getRoll());
    }

    private void recordCheck(boolean ok, String label) {
        if (ok) checks.add(label);
        else {
            failures.add(label);
            LogUtils.getLogger().error("WHITE_CHECK_FAILED {}", label);
        }
    }

    @SubscribeEvent public static void client(ClientTickEvent.Post e) {
        if (!Boolean.getBoolean("cubetale.whiteSmoke")) return;
        if (suite == null) suite = new WhiteSmokeClient();
        suite.advance();
    }

    @SubscribeEvent public static void passage(com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent.Resolve e) {
        var s = suite;
        if (s != null && s.stage == 36 && s.error == null && e.context().caster().getUUID().equals(s.player))
            s.fun.noteDeparture(e.context());
    }

    @SubscribeEvent public static void server(ServerTickEvent.Post e) {
        var s = suite;
        if (s != null && s.stage == 37 && s.error == null) {
            try { s.reaper.server(e.getServer().getPlayerList().getPlayer(s.player)); }
            catch (Throwable error) { s.error = error; }
            return;
        }
        if (s != null && s.stage == 36 && s.error == null && !s.fun.done) {
            try { s.fun.tick(e.getServer().getPlayerList().getPlayer(s.player)); }
            catch (Throwable error) { s.error = error; }
            return;
        }
        if (s != null && s.stage == 29 && s.error == null) {
            try { s.one36.tick(e.getServer().getPlayerList().getPlayer(s.player)); }
            catch (Throwable error) { s.error = error; }
            return;
        }
        if (s != null && s.stage == 28 && s.error == null) {
            try { s.recital.server(e.getServer().getPlayerList().getPlayer(s.player)); }
            catch (Throwable error) { s.error = error; }
            return;
        }
        if (s != null && s.stage == 27 && s.error == null) {
            try { s.lanmao.server(e.getServer().getPlayerList().getPlayer(s.player)); }
            catch (Throwable error) { s.error = error; }
            return;
        }
        if (s != null && s.stage == 12 && s.veil != null && s.error == null) {
            try { s.veil.serverTick(); }
            catch (Throwable error) { s.error=error; }
            return;
        }
        if (s != null && s.stage == 24 && s.error == null && !s.maofei.done) {
            try { s.maofei.skills(e.getServer().getPlayerList().getPlayer(s.player)); }
            catch (Throwable error) { s.error = error; }
            return;
        }
        if (s == null || (s.stage != 6 && s.stage != 8 && s.stage != 13) || s.error != null || s.game.done || s.pact.done) return;
        var p = e.getServer().getPlayerList().getPlayer(s.player);
        if (p == null) return;
        try {
            if (s.stage == 13) s.knives.tick(p);
            else if (s.stage == 8) s.pact.tick(p);
            else s.game.tick(p);
        }
        catch (Throwable error) { s.error = error; }
    }

    @SubscribeEvent public static void weapon(EntityJoinLevelEvent e) {
        if (suite != null && suite.stage == 6 && !e.getLevel().isClientSide()
                && e.getEntity() instanceof WhiteBlade blade) suite.game.spawn(blade);
    }

    @SubscribeEvent public static void damage(LivingDamageEvent.Post e) {
        if (suite != null && suite.stage == 36 && !e.getEntity().level().isClientSide()) suite.fun.mirrorHit(e);
        if (suite != null && suite.stage == 37 && !e.getEntity().level().isClientSide()) suite.reaper.meleeHit(e);
        if (suite != null && suite.stage == 6 && !e.getEntity().level().isClientSide()) suite.game.hit(e);
    }

    @SubscribeEvent public static void castHit(SpellDamage.InvulnerabilityEvent e) {
        if (suite != null && suite.stage == 36 && !e.target().level().isClientSide()) suite.fun.noteHit(e);
        if (suite != null && suite.stage == 24 && !e.target().level().isClientSide()) suite.maofei.waveHit(e);
        if (suite != null && suite.stage == 6 && !e.target().level().isClientSide()) suite.game.castHit(e);
        if (suite != null && suite.stage == 8 && !e.target().level().isClientSide()) suite.pact.castHit(e);
    }

    @SubscribeEvent public static void incoming(com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageTransformEvent e) {
        if (suite != null && suite.stage == 8 && !e.getEntity().level().isClientSide()) suite.pact.incoming(e);
    }

    private void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks.add(label);
    }

    private void server(Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        server.submit(() -> action.accept(server.getPlayerList().getPlayer(player))).join();
    }

    private void shot(String name) throws Exception {
        if (!captures.add(name)) return;
        try (var pixels = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            pixels.writeToFile(mc.gameDirectory.toPath().resolve(name + ".png"));
        }
    }

    private void next() { ticks = 0; stage++; }

    private void chains(String name, int storm, int petals) throws Exception {
        shot("hud-" + name);
        for (var chain : List.of(WhiteMage.RECALL, WhiteMage.PETALS)) {
            var id = chain.getId();
            var view = ClientSpellState.chainFor(id).filter(v -> v.id().equals(id));
            int expected = chain == WhiteMage.RECALL ? storm : petals;
            int stageNumber = view.map(v -> v.segments() + 1).orElse(0);
            recordCheck(stageNumber == expected, name + " " + id.getPath() + " next " + stageNumber);
        }
    }

    private void reviewHud() throws Exception {
        switch (ticks) {
            case 5, 224 -> server(p -> {
                p.getAttribute(ModAttributes.get("max_mana")).setBaseValue(500);
                Mana.setWithOverflow(p, 500);
                SpellCaster.refresh(p, CharacterSkills.available(p));
                IceActiveSmoke.move(p, 0, 0, 0, 5);
            });
            case 18, 100, 260 -> server(p -> recordCheck(
                    SpellCaster.castChain(p, WhiteMage.RECALL, CastSource.PLAYER).succeeded(), "tempest " + ticks));
            case 50, 76, 233, 294 -> server(p -> recordCheck(
                    SpellCaster.castChain(p, WhiteMage.PETALS, CastSource.PLAYER).succeeded(), "petals " + ticks));
            case 44 -> chains("01-solo", 2, 0);
            case 67 -> chains("02-stacked", 2, 2);
            case 94 -> chains("03-continued", 2, 3);
            case 117 -> chains("04-compacted", 0, 3);
            case 183 -> shot("hud-05-fade");
            case 213 -> chains("06-clear", 0, 0);
            case 250 -> chains("07-petals", 0, 2);
            case 284 -> chains("08-reverse", 2, 2);
            case 309 -> chains("09-swapped", 2, 3);
            case 317 -> server(p -> recordCheck(
                    SpellCaster.cast(p, WhiteMage.ARROW, CastSource.PLAYER).succeeded(), "charge with two windows"));
            case 344 -> chains("10-charge", 2, 3);
            case 445 -> {
                chains("11-end", 0, 0);
                finish(failures.isEmpty() ? null : new AssertionError(failures));
            }
        }
    }

    private void dossier(int lines) {
        mc.screen.setFocused(null);
        for (int i = 0; i < lines; ++i) mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN, 0, 0);
    }

    private void visiblePeer(String label, boolean expectedHidden) throws Exception {
        if (captures.contains(label)) return;
        var peer = mc.level.players().stream().filter(p -> "WhitePeer".equals(p.getScoreboardName())).findFirst().orElseThrow();
        check(WhitePassives.hidden(mc.player, peer) == expectedHidden, "viewer receives visibility " + label);
        shot(label);
    }

    private void advance() {
        if (stage < 0) return;
        try {
            if (error != null) throw error;
            if (System.nanoTime() > deadline) throw new AssertionError("timeout " + stage + " " + mc.screen);
            if (++ticks < 5 && stage != 6 && stage != 7) return;
            switch (stage) {
                case 0 -> {
                    if (mc.getOverlay() != null || mc.screen == null || !(mc.screen instanceof TitleScreen)
                            && !mc.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen")) return;
                    mc.options.pauseOnLostFocus = false;
                    mc.options.onboardAccessibility = false;
                    mc.options.guiScale().set(2);
                    mc.resizeDisplay();
                    mc.getTutorial().setStep(TutorialSteps.NONE);
                    var rules = new GameRules();
                    rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                    rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                    if (Boolean.getBoolean("cubetale.dossierReview")) {
                        check(LocalCharacterSelection.fresh("dossier-review",
                                new LevelSettings("dossier", GameType.SURVIVAL, false, Difficulty.NORMAL, true,
                                        rules, WorldDataConfiguration.DEFAULT),
                                () -> { throw new AssertionError("review must not create a world"); }, () -> {}),
                                "opened local character selection");
                        dossiers = new DossierReview(mc, this::check);
                        stage = 15;
                        ticks = 0;
                        return;
                    }
                    mc.createWorldOpenFlows().createFreshLevel("white-" + UUID.randomUUID(),
                            new LevelSettings("white", GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules,
                                    WorldDataConfiguration.DEFAULT), new WorldOptions(13, false, false),
                            a -> a.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT)
                                    .value().createWorldDimensions(), new TitleScreen());
                    next();
                }
                case 1 -> {
                    if (mc.screen == null || !mc.screen.getClass().getSimpleName().equals("CharacterSelectionScreen")) return;
                    mc.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                            .findFirst().orElseThrow().setValue(FUN ? "fun10156" : ONE36 ? "136" : LANMAO ? "lanmao" : MAOFEI ? "maofei" : BINGTANG ? "bingtang" : "white_mage");
                    next();
                }
                case 2 -> {
                    if (ticks == 5) { shot("selection"); dossier(ONE36 ? 3 : 6); }
                    if (ticks == 10) { shot("selection-passive"); dossier(ONE36 ? 4 : MAOFEI ? 17 : 6); }
                    if (ticks == 15) {
                        shot("selection-skills");
                        dossier(MAOFEI ? 8 : BINGTANG ? 3 : Boolean.getBoolean("cubetale.fangReview") ? 8 : 4);
                    }
                    if (BINGTANG && ticks == 18) { shot("selection-preview"); dossier(STRATEGIES ? 3 : 6); }
                    if (STRATEGIES && ticks == 21) { shot("selection-fifth"); dossier(3); }
                    if (ticks < (STRATEGIES ? 24 : 20)) return;
                    if (FUN) {
                        if (ticks==20) { shot("selection-starter"); dossier(11); }
                        if (ticks<25) return;
                        shot("selection-roll");
                    } else shot("selection-starter");
                    mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                            .filter(b -> b.getMessage().getContents() instanceof TranslatableContents c && c.getKey().endsWith(".confirm"))
                            .findFirst().orElseThrow().onPress();
                    next();
                }
                case 3 -> {
                    if (FUN) {
                        if (ticks < 65 || mc.player == null || mc.screen != null) return;
                        player = mc.player.getUUID();
                        if (Boolean.getBoolean("cubetale.funFilm") || FunFilm.MELEE) {
                            reaper = new FunFilm(mc, this::recordCheck);
                            stage = 37;
                            ticks = 0;
                            return;
                        }
                        eclipse = new EclipseReview(mc, this::server, this::shot, this::recordCheck);
                        stage = 38;
                        ticks = 0;
                        return;
                    }
                    if (ONE36) {
                        if (ticks < 65 || mc.player == null || mc.screen != null) return;
                        player = mc.player.getUUID();
                        one36 = new One36Review(this::recordCheck);
                        shot("136-start");
                        ticks = 0;
                        stage = 29;
                        return;
                    }
                    if (LANMAO) {
                        if (ticks < 75 || mc.player == null || mc.screen != null) return;
                        player = mc.player.getUUID();
                        if (Boolean.getBoolean("cubetale.lanmaoFilm")) {
                            recital = new LanmaoFilm(mc,this::check);
                            stage = 28;
                            ticks = 0;
                            return;
                        }
                        lanmao = new LanmaoReview(this::recordCheck);
                        shot("lanmao-start");
                        server(lanmao::start);
                        net.minecraft.client.KeyMapping.click(TraceClient.OPEN.getKey());
                        ticks = 0;
                        stage = 16;
                        return;
                    }
                    if (MAOFEI) {
                        if (ticks < 75 || mc.player == null || mc.screen != null) return;
                        player = mc.player.getUUID();
                        if (Boolean.getBoolean("cubetale.maofeiFilm")) {
                            film = new MaofeiFilm(mc, this::server, this::check);
                            ticks = 0;
                            stage = 25;
                            return;
                        }
                        shot("maofei-wick");
                        server(maofei::start);
                        net.minecraft.client.KeyMapping.click(TraceClient.OPEN.getKey());
                        ticks = 0;
                        stage = 16;
                        return;
                    }
                    if (BINGTANG) {
                        if (ticks < 75 || mc.player == null || mc.screen != null) return;
                        player = mc.player.getUUID();
                        if (STRATEGIES) {
                            mc.getSoundManager().addListener(strategies);
                            stage = 22;
                            ticks = 0;
                            return;
                        }
                        if (AMPOULE) {
                            ampoule = new AmpouleReview(mc, this::server, this::recordCheck);
                            stage = 21;
                            ticks = 0;
                            return;
                        }
                        server(p -> BingtangReview.start(p, this::recordCheck));
                        net.minecraft.client.KeyMapping.click(TraceClient.OPEN.getKey());
                        ticks = 0;
                        stage = 16;
                        return;
                    }
                    if (ticks < 75 || mc.player == null || mc.screen != null || !WhiteMage.owner(mc.player)) return;
                    check(Stage.get() != null, "Styx stage decoded");
                    for (var skill : WhiteMage.ORDER) {
                        check(SpellIcons.texture(skill.get()).getPath().endsWith("/" + skill.getId().getPath() + ".png"),
                                "native icon " + skill.getId());
                    }
                    player = mc.player.getUUID();
                    if (Boolean.getBoolean("cubetale.fangReview")) {
                        server(game::starter);
                        fang = new FangReview(mc, this::server, this::shot, this::recordCheck);
                        stage = 14;
                        ticks = 0;
                        return;
                    }
                    if (Boolean.getBoolean("cubetale.knifeReview")) {
                        server(game::starter);
                        mc.options.bobView().set(false);
                        mc.options.setCameraType(CameraType.FIRST_PERSON);
                        mc.options.hideGui = false;
                        knives = new KnifeReview(this::recordCheck);
                        stage = 13;
                        ticks = 0;
                        return;
                    }
                    if (Boolean.getBoolean("cubetale.veilReview")) {
                        server(game::starter);
                        veil = new VeilReview(mc,game,this::server,this::recordCheck);
                        stage = 12;
                        ticks = 0;
                        return;
                    }
                    if (Boolean.getBoolean("cubetale.dragonReview")) {
                        server(game::starter);
                        dragon = new DragonReview(mc, this::server, this::recordCheck);
                        stage = 10;
                        ticks = 0;
                        return;
                    }
                    if (Boolean.getBoolean("cubetale.chainHudReview")) {
                        server(game::starter);
                        mc.options.bobView().set(false);
                        mc.options.setCameraType(CameraType.FIRST_PERSON);
                        mc.options.hideGui = false;
                        stage = 9;
                        ticks = 0;
                        return;
                    }
                    if (Boolean.getBoolean("cubetale.styxReview")) {
                        server(game::starter);
                        bow = new BowReview(mc, this::server, this::shot, this::check);
                        stage = 7;
                        ticks = 0;
                        return;
                    }
                    server(p -> { game.starter(p); TraceService.set(p, 17); });
                    KeyMapping.click(TraceClient.OPEN.getKey());
                    next();
                }
                case 4 -> {
                    if (!(mc.screen instanceof TraceScreen page) || page.snapshot().balance() != 17) return;
                    var s = page.snapshot();
                    check(s.tree().nodes().size() == 17 && s.tree().nodes().stream().filter(n -> n.major()).count() == 2,
                            "17 traces, two majors");
                    check(!s.tree().rejection(s.tree().node("focus"), s.paid(), 17, false).isEmpty(), "locked before 3+3+3");
                    shot("traces-empty");
                    next();
                }
                case 5 -> {
                    var page = (TraceScreen)mc.screen;
                    var s = page.snapshot();
                    if (s.paid().size() != bought) return;
                    if (bought < 17) {
                        String id;
                        if (bought < 9) id = List.of("projectile", "velocity", "precision").get(bought / 3) + "_" + (1 + bought % 3);
                        else if (bought < 11) {
                            id = bought == 9 ? "pierce" : "focus";
                            if (bought == 9) for (var major : List.of("focus", "pierce"))
                                check(s.tree().rejection(s.tree().node(major), s.paid(), s.balance(), false).isEmpty(),
                                        "both majors available " + major);
                        } else id = List.of("projectile", "velocity", "precision").get((bought - 11) / 2) + "_" + (4 + (bought-11)%2);
                        PacketDistributor.sendToServer(new Change(s.role(), s.revision(), id, false));
                        bought++;
                        ticks = 0;
                        return;
                    }
                    check(s.balance() == 0 && s.role().equals(Characters.WHITE_MAGE), "all purchases synced");
                    shot("traces-full");
                    mc.setScreen(null);
                    next();
                }
                case 7 -> {
                    if (bow.step()) next();
                }
                case 8 -> {
                    if (pact.done) finish(failures.isEmpty() ? null : new AssertionError(failures));
                }
                case 9 -> reviewHud();
                case 22 -> {
                    server(p -> strategies.tick(p,ticks));
                    if (StrategiesReview.SHOTS.contains(ticks)) shot("strategies-"+ticks);
                    if (strategies.audioStep(mc,ticks)) finish(failures.isEmpty()?null:new AssertionError(failures));
                }
                case 21 -> {
                    if (ampoule.step()) finish(failures.isEmpty() ? null : new AssertionError(failures));
                }
                case 23 -> {
                    if (ticks < 100 || ticks > 110 && ticks <= 210) server(p -> maofei.tickPeer());
                    if (ticks == 20) {
                        server(maofei::aura);
                        check(mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND).consumesAction(),
                                "client used blade");
                    }
                    if (ticks == 26) server(maofei::shift);
                    // Each login grants 60 ticks of vanilla spawn protection.
                    if (ticks == 100) server(maofei::logout);
                    if (ticks == 110) server(maofei::login);
                    if (ticks == 210) server(maofei::totem);
                    if (ticks == 34) shot("maofei-embers");
                    if (ticks >= 355) {
                        server(maofei::finish);
                        next();
                    }
                }
                case 25 -> {
                    if (film.advance()) finish(null);
                }
                case 24 -> {
                    if (error != null) throw new AssertionError(error);
                    if (maofei.time >= 89) shot("maofei-candle");
                    if (maofei.time >= 189) shot("maofei-rain");
                    if (maofei.time >= 195) shot("maofei-impact");
                    if (maofei.time >= 367) shot("maofei-ash");
                    if (maofei.done) { stage = 26; ticks = 0; }
                }
                case 26 -> {
                    int index = (ticks - 5) / 20;
                    switch ((ticks - 5) % 20) {
                        case 0 -> server(p -> maofei.prepareRange(p, index));
                        case 7 -> maofei.selectRange(mc, index);
                        case 18 -> {
                            shot("maofei-range-" + index);
                            maofei.verifyRange(index);
                            if (index == 6) {
                                server(maofei::closeRange);
                                finish(null);
                            }
                        }
                    }
                }
                case 37 -> {
                    if (reaper.advance()) finish(failures.isEmpty() ? null : new AssertionError(failures));
                }
                case 38 -> {
                    if (!eclipse.step()) return;
                    fun = new FunReview(this::recordCheck);
                    funVisuals = new FunVisualChecks();
                    shot("fun-start");
                    server(fun::start);
                    net.minecraft.client.KeyMapping.click(TraceClient.OPEN.getKey());
                    ticks = 0;
                    stage = 16;
                    return;
                }
                case 36 -> {
                    mc.options.hideGui = fun.inspecting;
                    String frame = fun.frame;
                    if (frame != null) shot(frame);
                    if (funVisuals.observe(mc, fun.tick, this::recordCheck)) shot("fun-overlap");
                    if (fun.done) {
                        funVisuals.verify(mc, this::recordCheck);
                        finish(failures.isEmpty() ? null : new AssertionError(failures));
                    }
                }
                case 29 -> {
                    one36.client(mc, this::shot);
                    if (one36.done) finish(failures.isEmpty() ? null : new AssertionError(failures));
                }
                case 28 -> {
                    if (recital.advance()) finish(null);
                }
                case 27 -> {
                    lanmao.client(mc, this::shot);
                    if (lanmao.done) finish(failures.isEmpty() ? null : new AssertionError(failures));
                }
                case 16 -> {
                    if (!(mc.screen instanceof TraceScreen page)) return;
                    var data = page.snapshot();
                    int size = LANMAO ? 16 : MAOFEI ? 20 : 18;
                    if (data.balance() + data.paid().size() != size || data.paid().size() != bought) return;
                    if (bought == 0) {
                        check(data.tree().nodes().size() == size && data.tree().nodes().stream().filter(n -> n.major()).count() == (LANMAO ? 1 : MAOFEI ? 4 : 3),
                                FUN ? "Fun10156 15 minor + 3 major" : LANMAO ? "Lanmao 15 minor + 1 major" : MAOFEI ? "Maofei 16 minor + 4 major" : "Bingtang 15 minor + 3 major");
                        shot(FUN ? "fun-traces" : LANMAO ? "lanmao-traces" : MAOFEI ? "maofei-traces" : "bingtang-traces");
                    } else {
                        var previous = data.tree().nodes().get(bought - 1);
                        check(data.paid().containsKey(previous.id()), "purchased " + previous.id());
                    }
                    if (bought < size) {
                        var node = data.tree().nodes().get(bought++);
                        PacketDistributor.sendToServer(new TracePackets.Change(data.role(), data.revision(), node.id(), false));
                    } else {
                        if (FUN) {
                            shot("fun-full");
                            page.onClose();
                            ticks = 0;
                            stage = 36;
                            return;
                        }
                        if (LANMAO) {
                            shot("lanmao-full");
                            page.onClose();
                            ticks = 0;
                            stage = 27;
                            return;
                        }
                        if (MAOFEI) {
                            shot("maofei-full");
                            page.onClose();
                            server(maofei::party);
                            stage = 23;
                            ticks = 0;
                            return;
                        }
                        shot("bingtang-full");
                        page.onClose();
                        server(p -> BingtangReview.game(p, this::recordCheck));
                        next();
                    }
                }
                case 17 -> {
                    if (ticks < 12) return;
                    var aid = mc.player.getEffect(com.xxttcrystal.cube_tale_dimensional_rescue.character.Bingtang.FIRST_AID);
                    check(aid != null && aid.showIcon() && !aid.isVisible(), "first aid HUD without particles");
                    shot("bingtang-aid");
                    server(p -> BingtangReview.after(p, this::recordCheck));
                    next();
                }
                case 18 -> {
                    if (ticks < 75) return;
                    server(p -> BingtangReview.second(p, this::recordCheck));
                    next();
                }
                case 19 -> {
                    server(p -> BingtangReview.recharge(p, this::recordCheck));
                    next();
                }
                case 20 -> {
                    server(p -> BingtangReview.finish(p, this::recordCheck));
                    finish(failures.isEmpty() ? null : new AssertionError(failures));
                }
                case 15 -> {
                    ticks = 0;
                    String label = dossiers.step();
                    if (label == null) finish(null);
                    else if (!label.isEmpty()) shot(label);
                }
                case 14 -> {
                    if (fang.step()) finish(failures.isEmpty() ? null : new AssertionError(failures));
                }
                case 13 -> {
                    String label = knives.capture();
                    if (label != null) shot(label);
                    if (knives.done()) finish(failures.isEmpty() ? null : new AssertionError(failures));
                }
                case 12 -> {
                    String capture=veil.step();
                    if (capture!=null) shot(capture);
                    if (veil.done()) finish(failures.isEmpty() ? null : new AssertionError(failures));
                }
                case 10 -> {
                    if (dragon.step()) {
                        if (Boolean.getBoolean("cubetale.styxReview")) {
                            dragon.close();
                            dragon = null;
                            mc.player.getInventory().selected = 0;
                            server(p -> p.serverLevel().setDayTime(1000));
                            bow = new BowReview(mc, this::server, this::shot, this::check);
                            stage = 11;
                        } else finish(failures.isEmpty() ? null : new AssertionError(failures));
                    }
                }
                case 11 -> {
                    if (bow.step()) finish(failures.isEmpty() ? null : new AssertionError(failures));
                }
                case 6 -> {
                    if (mc.player == null || mc.level == null) return;
                    int age = game.age;
                    // Hold the logical use binding inside the isolated game. Never synthesize OS input.
                    if (age >= 13 && !drew) {
                        mc.options.keyUse.setDown(true);
                        mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND);
                        drew = true;
                    }
                    if (age >= 46 && !fired) {
                        mc.options.keyUse.setDown(false);
                        mc.gameMode.releaseUsingItem(mc.player);
                        fired = true;
                    }
                    for (var entity : mc.level.entitiesForRendering())
                        if (entity instanceof AbstractArrow arrow && EmpressBow.isStyxArrow(arrow)) sawStyx = true;
                    if (SpellIcons.currentFormTexture(WhiteMage.STORM.get()).getPath().endsWith("blade_tempest_2.png"))
                        sawRecall = true;
                    if (age >= 10) shot("bow-rest");
                    if (age >= 40) shot("bow-drawn");
                    if (age >= 54) shot("bow-shot");
                    boolean third = (age >= 56 && age < 110) || (age >= 117 && age < 140);
                    var cameraType = third ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON;
                    if (mc.options.getCameraType() != cameraType) mc.options.setCameraType(cameraType);
                    mc.options.hideGui = age >= 197 && age < 216 || age >= 289 && age < 320
                            || age >= 466 && age < 550 || age >= 936 && age < 982;
                    if (age >= 62 && age < 110) {
                        if (age >= 74) shot("tempest");
                        if (age >= 82) shot("tempest-floor");
                        if (age >= 89) shot("recall");
                    } else if (age >= 119 && age < 140) {
                        if (age >= 124) shot("low");
                    } else if (age >= 197 && age < 216) {
                        if (mc.getCameraEntity() == mc.player) IceActiveSmoke.camera(mc, 4, 2.7, -4, 0, 1.7, 0);
                        if (age >= 203) shot("petals");
                    } else if (age >= 289 && age < 320) {
                        if (mc.getCameraEntity() == mc.player) IceActiveSmoke.camera(mc, 12, 2.9, 13, 0, 1.6, 14);
                        if (age >= 313) shot("dragonpiercer");
                        if (age >= 314) shot("dragonpiercer-center");
                        if (age >= 315) shot("dragonpiercer-far");
                    } else if (age >= 337 && age < 407 && (age < 371 || age >= 382)) {
                        if (mc.getCameraEntity() == mc.player) IceActiveSmoke.camera(mc, 18, 2.3, 7, 15, 1.05, 3);
                        if (age >= 345) visiblePeer("veil-before", false);
                        if (age >= 369) visiblePeer("veil-enemy", true);
                        if (age >= 386) visiblePeer("veil-ally", false);
                        if (age >= 403) visiblePeer("veil-ally-off", true);
                    } else if (age >= 466 && age < 550) {
                        if (mc.getCameraEntity() == mc.player) IceActiveSmoke.camera(mc, 11, 5.4, 2, 0, 2.9, 8);
                        if (age >= 494) shot("swords");
                    } else if (age >= 936 && age < 982) {
                        if (mc.getCameraEntity() == mc.player) IceActiveSmoke.camera(mc, 23, 4.8, -1, 15, 1, 4.5);
                        if (age >= 944) shot("blade-suspension");
                        if (age >= 954) shot("blade-grid");
                        if (age >= 963) shot("blade-return");
                        if (age >= 971) shot("blade-curve");
                    } else if (age > 1175 && WhitePreview.ENABLED) preview.frame(mc, age);
                    else if (mc.getCameraEntity() != mc.player) mc.setCameraEntity(mc.player);
                    if (age >= 151) shot("dusk");
                    if (age >= 286) shot("charge");
                    if (age >= 378) shot("charge-50");
                    if (age >= 590) shot("stand");
                    if (game.done) {
                        preview.flush();
                        if (!sawStyx) failures.add("synchronized bow projectile identity");
                        else checks.add("synchronized bow projectile identity");
                        check(sawRecall, "recall icon visible during recast");
                        check(!SpellIcons.currentFormTexture(WhiteMage.STORM.get()).getPath().endsWith("_2.png"),
                                "icon restored after recast");
                        finish(failures.isEmpty() ? null : new AssertionError(failures));
                    }
                }
            }
        } catch (Throwable failure) { finish(failure); }
    }

    private void finish(Throwable failure) {
        if (failure != null) LogUtils.getLogger().error("White Mage failed at {} / {}", stage, game.age, failure);
        var result = Map.of("status", failure == null ? "passed" : "failed", "stage", stage, "age", game.age,
                "checks", List.copyOf(checks), "failures", List.copyOf(failures),
                "captures", captures, "failure", failure == null ? "" : failure.toString());
        stage = -1;
        if (STRATEGIES) mc.getSoundManager().removeListener(strategies);
        maofei.restoreRange(mc);
        if (reaper != null) reaper.close();
        if (film != null) film.close();
        if (recital != null) recital.close();
        if (bow != null) bow.close();
        if (dragon != null) dragon.close();
        if (veil != null) veil.close();
        pact.close();
        game.cleanup();
        try (var writer = Files.newBufferedWriter(mc.gameDirectory.toPath().resolve("report.json"))) {
            new GsonBuilder().setPrettyPrinting().create().toJson(result, writer);
        } catch (Exception e) { throw new IllegalStateException(e); }
        if (mc.level != null) mc.level.disconnect();
        if (mc.getSingleplayerServer() != null) mc.disconnect(new TitleScreen());
        mc.stop();
    }
}
