package com.xxttcrystal.cube_tale_rescue_smoke;

import com.mojang.authlib.GameProfile;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IceEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IcePassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.IceScenes;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.FrostPrism;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.*;
import static com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceSkills.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.ThreefoldRotation;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.CombatActions;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.player.PlayerGameplayPayloadEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.effect.ColdEffects;
import com.xxttcrystal.cube_tale_magic_lib.effect.Invulnerability;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.spell.ActiveSpellSlots;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellSlots;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import team.creative.playerrevive.PlayerRevive;
import team.creative.playerrevive.server.PlayerReviveServer;

/** A real integrated level, one rendering client and an in-memory server-side party member. */
final class IceActiveSmoke {
    private final BiConsumer<Boolean,String> verify;
    private int step, view = -1;
    final IceRangeChecks ranges = new IceRangeChecks();
    private boolean hide, finished, testMark;
    private int selected = -1;
    private boolean checkDowned, originalReviveSetting;
    private long entered;
    private final List<String> screenshots = new ArrayList<>();
    private final Set<String> taken = new HashSet<>();
    private PlayerTeam team;
    private ServerPlayer ally;
    private EmbeddedChannel embedded;
    private Mob primary, behind;
    private IceStatue coffin;
    private Vec3 altar;
    private int before;
    private record GuardHit(UUID target, int source, FrostGuard.Motion action, double amount, boolean water) {}
    private final List<GuardHit> guardHits = new ArrayList<>();
    private FrostGuard solo;
    private net.minecraft.world.entity.item.ItemEntity displayedTotem;
    private String lastSeal;

    void ended(com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent.End event) {
        var ctx = event.context();
        if (ctx.spell() == COFFIN.get()) {
            lastSeal = event.reason() + " resolves=" + ctx.resolveCount() + " progress=" + ctx.progress()
                    + " mana=" + Mana.get(ctx.caster()) + " data=" + ctx.data();
        }
    }
    private double guardVsPlayer, playerVsGuard;

    void guardRatio(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (solo == null) return;
        if (event.getEntity() == ally && event.getSource().getEntity() == solo)
            guardVsPlayer = event.getOriginalAmount();
        if (event.getEntity() == solo && event.getSource().getEntity() == ally)
            playerVsGuard = event.getOriginalAmount();
    }
    private long lastPeerTick = -1;
    private double originalHp;
    private static final Vec3 START = new Vec3(.5, -60, .5);

    private final SilverSmoke silver;
    private final ChainHeightSmoke chain = new ChainHeightSmoke();
    private final CommandLandingSmoke command = new CommandLandingSmoke();
    private final CoffinSmoke revival = new CoffinSmoke();
    IceActiveSmoke(BiConsumer<Boolean,String> verify) {
        this.verify = verify;
        silver = new SilverSmoke(verify);
    }
    int step() { return step == 100 ? (silver.shot == 120 ? 0 : silver.shot) : step == 102 ? 130 + revival.scene : step; }
    boolean done() { return finished; }
    private void check(boolean condition, String name) { verify.accept(condition, "active " + step + " " + name); }
    private void close(double actual, double expected, String name) {
        check(Math.abs(actual - expected) < .002, name + " " + actual + " expected " + expected);
    }

    void guardHit(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
        if (step == 100) silver.hit(event);
        if (event.getSource().getEntity() instanceof FrostGuard guard && event.getNewDamage() > 0) {
            guardHits.add(new GuardHit(event.getEntity().getUUID(),guard.getId(),guard.motion(),event.getNewDamage(),
                    event.getSource().is(com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes.WATER)));
        }
    }

    private void checkOpener(int number) {
        var motion = FrostGuard.Motion.values()[number-1];
        var hits = guardHits.stream().filter(h -> h.target.equals(primary.getUUID())).toList();
        var opening = hits.stream().filter(h -> h.action == motion).toList();
        int expected = number == 3 ? 2 : 1;
        check(opening.size() == expected, "entrance hits " + hits);
        for (var hit : opening) close(hit.amount, new int[]{20,16,8,25}[number-1], "entrance damage " + motion);
        for (var hit : hits) {
            if (hit.action == motion) continue;
            check(hit.action == FrostGuard.Motion.THRUST && hit.source != opening.getFirst().source,
                    "other guard's basic attack " + hit);
            close(hit.amount,12,"normal guard attack");
        }
        close(500 - primary.getHealth(),hits.stream().mapToDouble(GuardHit::amount).sum(),"all damage attributed");
    }

    private void capture(long age, int tick, String file) {
        if (age >= tick && taken.add(file)) screenshots.add(file);
    }

    List<String> client(Minecraft mc) {
        if (step == 102 && !finished) return revival.client(mc, this::check);
        if (step == 101 && !finished) {
            ranges.enable(mc);
            return chain.client(mc, this::check);
        }
        if (step == 100) {
            ranges.restore(mc);
            return silver.client(mc);
        }
        if (view != -1) {
            mc.options.setCameraType(view == 1 ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
            switch (view) {
                case 2 -> camera(mc, 5.9,5.41,9.7, 0,1,2.8);
                case 3 -> camera(mc,-3.64,2.43,5.4, 0,1.43,1.86);
                case 4 -> camera(mc, 5,3.43,10.7, 0,1.07,4.5);
                case 5 -> camera(mc, 3.37,2.53,4.73, 0,1.05,0);
                case 6 -> camera(mc, 3.6,2.24,-1.4, 0,1.2,1.27);
                case 7 -> camera(mc, 7.2,4.1,6.1, 0,1.39,3.4);
                case 8 -> camera(mc, 4.5,3.7,9, 0,1.12,-1);
                case 9 -> camera(mc, 4.1,1.62,2, 0,1.24,2);
                case 10 -> camera(mc, 2.8,2.5,-.87, 0,1.22,2);
                case 11 -> camera(mc, 1.8,1.43,2.26, 0,1.11,0);
                case 12 -> camera(mc, .9,.73,3.2, 0,.38,2);
                case 13 -> camera(mc, 4.7,1.78,1.5, 0,1.21,1.9);
                case 14 -> camera(mc, 0,1.51,5.7, 0,1.24,1.3);
                case 15 -> camera(mc, 4.6,2.73,6.24,0,1.31,1.54);
                case 16 -> camera(mc, 8.3,8.91,9.3, 0,1.31,3.4);
                case 17 -> camera(mc, -1.5,1.95,-3.4, 0,1.21,1.4);
                default -> mc.setCameraEntity(mc.player);
            }
            view = -1;
        }
        mc.options.hideGui = hide;
        if (step == 1 && taken.add("quiet-stage")) mc.gui.getChat().clearMessages(false);
        if (checkDowned) {
            check(PlayerRescue.downed(mc.player), "PlayerRevive synced to rendering client");
            var inventory = new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player);
            mc.setScreen(inventory);
            check(mc.screen != inventory, "downed inventory denied");
            checkDowned = false;
        }
        int slot = step >= 39 && step <= 52 ? IceRangeChecks.slot(step) : switch (step) {
            case 1, 2, 3, 4, 5 -> 0;
            case 6, 7 -> 1;
            case 8, 9, 10, 11, 12, 13, 103 -> 2;
            case 21, 22, 23 -> 4;
            default -> 3;
        };
        // The full suite first removes the character and freezes the player. Wait for the new
        // character revision and the thaw before sending the first revision-bound selection.
        if (slot != selected && IceSkills.owner(mc.player) && !ActionRestrictions.stunned(mc.player)
                && (step != 1 || mc.level.getGameTime() >= entered + 5)) {
            SpellSlots.requestSelect(mc.player, ActiveSpellSlots.CHARACTER_START + slot);
            selected = slot;
        }
        if (testMark) {
            check(FrostPrism.ready(),"frost_prism GLSL loaded");
            var model = mc.getItemRenderer().getModel(RescueItems.FROST_TOTEM.toStack(),mc.level,mc.player,0);
            for (var context : ItemDisplayContext.values()) {
                boolean left = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
                var baked = model.applyTransform(context,new com.mojang.blaze3d.vertex.PoseStack(),left);
                var faces = baked.getQuads(null,null,net.minecraft.util.RandomSource.create(0));
                check(!faces.isEmpty() && faces.stream().noneMatch(f -> f.getSprite().contents().name().getPath().equals("missingno")),
                        "totem has textured geometry " + context);
            }
            var peer = mc.level.getPlayerByUUID(ally.getUUID());
            check(peer != null && IceScenes.marked(peer), "blue preselection in the rendering client");
            testMark = false;
        }
        ranges.tick(mc, step, this::check);
        if (step == 103 && !finished) {
            ranges.enable(mc);
            return command.client(mc, this::check);
        }
        if (step == 23 && taken.add("observer-state")) {
            var other = mc.level.getPlayerByUUID(ally.getUUID());
            check(other != null && IceEffects.visibleBoon(other,false), "ally pact modifier reaches the observing client");
            check(IceEffects.visibleBoon(mc.player,true), "owner edge marker");
            var frozen = mc.level.getEntity(primary.getId());
            check(frozen instanceof net.minecraft.world.entity.LivingEntity victim
                    && ColdEffects.visible(victim, ColdEffects.FROZEN.getId()), "frozen enemy visible through synchronized modifier");
        }
        var work = List.copyOf(screenshots);
        screenshots.clear();
        return work;
    }

    static void camera(Minecraft mc, double x, double y, double z, double tx, double ty, double tz) {
        var camera = EntityType.MARKER.create(mc.level);
        Vec3 point = START.add(x,y,z);
        Vec3 vector = START.add(tx,ty,tz).subtract(point);
        camera.moveTo(point.x, point.y, point.z, (float)-Math.toDegrees(Math.atan2(vector.x,vector.z)),
                (float)-Math.toDegrees(Math.atan2(vector.y,vector.horizontalDistance())));
        camera.setOldPosAndRot();
        mc.setCameraEntity(camera);
    }

    private void next(ServerPlayer p) {
        step++;
        entered = p.level().getGameTime();
    }

    record Peer(ServerPlayer player, EmbeddedChannel embedded) {}
    static Peer peer(ServerPlayer p, String name) {
        // Make the integrated server own login, team, death and respawn. No second window or socket.
        return peer(p,new GameProfile(UUID.randomUUID(), name),true);
    }

    static Peer peer(ServerPlayer p, GameProfile profile, boolean fresh) {
        var server = p.server;
        var info = ClientInformation.createDefault();
        var ally = new ServerPlayer(server, p.serverLevel(), profile, info);
        var channel = new Connection(PacketFlow.SERVERBOUND) {
            @Override public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> protocol, T listener) {}
            @Override public void send(Packet<?> packet, PacketSendListener listener, boolean flush) {}
            @Override public boolean isMemoryConnection() { return true; }
        };
        var embedded = new EmbeddedChannel(channel);
        var type = p.connection.getConnectionType();
        ChannelAttributes.setConnectionType(channel, type);
        ChannelAttributes.setPayloadSetup(channel, ChannelAttributes.getPayloadSetup(p.connection.getConnection()));
        server.getPlayerList().placeNewPlayer(channel, ally, new CommonListenerCookie(profile, 0, info, false, type));
        if (fresh) {
            ally.setGameMode(GameType.SURVIVAL);
            role(ally, Characters.EMPTY);
        }
        return new Peer(ally, embedded);
    }

    private void party(ServerPlayer p) {
        var peer = peer(p, "IceAlly");
        ally = peer.player();
        embedded = peer.embedded();
        var board = p.getScoreboard();
        team = board.addPlayerTeam("ice_party");
        board.addPlayerToTeam(p.getScoreboardName(), team);
        board.addPlayerToTeam(ally.getScoreboardName(), team);
        move(ally, 0, 8, 180, 0);
        check(SpellRelations.isAlly(p, ally) && !CharacterSelection.locked(ally), "party ready");
    }

    private static void role(ServerPlayer p, net.minecraft.resources.ResourceLocation id) {
        try { CharacterSelection.setCharacter(p, id, true); }
        catch (Exception error) { throw new AssertionError(error); }
    }

    static void move(ServerPlayer p, double x, double z, float yaw, float pitch) {
        var at = START.add(x, 0, z);
        p.connection.teleport(at.x, at.y, at.z, yaw, pitch);
        p.setDeltaMovement(Vec3.ZERO);
        p.setYHeadRot(yaw);
        p.setYBodyRot(yaw);
        p.fallDistance = 0;
    }

    static Mob dummy(ServerPlayer p, double x, double z) {
        Mob target = FrostStudio.ENABLED
                ? EntityType.PILLAGER.create(p.serverLevel()) : EntityType.COW.create(p.serverLevel());
        target.moveTo(START.x + x, START.y, START.z + z, 180,0);
        target.setYHeadRot(180);
        target.setYBodyRot(180);
        target.setNoAi(true);
        target.setSilent(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        target.setHealth(500);
        p.serverLevel().addFreshEntity(target);
        return target;
    }

    private static List<FrostGuard> guards(ServerPlayer p) {
        return p.level().getEntitiesOfClass(FrostGuard.class, p.getBoundingBox().inflate(40), FrostGuard::isAlive);
    }

    private void launch(ServerPlayer p, Holder<Spell> spell, boolean crouch) {
        p.setShiftKeyDown(crouch);
        var outcome = SpellCaster.cast(p, spell, CastSource.PLAYER);
        p.setShiftKeyDown(false);
        check(outcome.succeeded(), spell.value().id().getPath() + (crouch ? " crouch " : " ") + outcome.failure());
    }

    private static void ready(ServerPlayer p) {
        SpellCaster.refresh(p, CharacterSkills.available(p));
        Mana.set(p, Mana.max(p));
    }

    void tick(ServerPlayer p) {
        long t = p.level().getGameTime() - entered;
        switch (step) {
            case 0 -> {
                if (FrostStudio.ENABLED) FrostStudio.build(p.serverLevel());
                p.removeAllEffects();
                role(p, Characters.ICE);
                originalReviveSetting = PlayerRevive.CONFIG.bleedInSingleplayer;
                PlayerRevive.CONFIG.bleedInSingleplayer = true;
                p.setHealth(p.getMaxHealth());
                p.setAbsorptionAmount(0);
                move(p, 0, 0, 0, 3);
                ready(p);
                check(CharacterSkills.available(p).equals(ORDER.stream().map(Holder::value).toList()), "five skills in order");
                check(!SpellCaster.cast(p, CHAIN, CastSource.PLAYER).succeeded(), "chain refuses no target");
                check(!SpellCaster.cast(p, COFFIN, CastSource.PLAYER).succeeded(), "no soul refuses coffin");
                close(Mana.get(p), 200, "rejected costs");
                party(p);
                if (Boolean.getBoolean("cubetale.iceCommandOnly")) {
                    step = 103;
                    return;
                }
                if (Boolean.getBoolean("cubetale.iceCoffinOnly")) {
                    step = 102;
                    return;
                }
                if (Boolean.getBoolean("cubetale.iceSilverOnly")) {
                    step = 100;
                    return;
                }
                view = 0;
                hide = false;
                next(p);
            }
            case 1 -> {
                if (t < (FrostStudio.ENABLED ? 72 : 28)) return;
                check(ActiveSpellSlots.selected(p) == ActiveSpellSlots.CHARACTER_START, "server selected first character slot");
                testMark = true;
                capture(t, 25, "active-01-lock");
                Mana.setWithOverflow(p, 445);
                Mana.setWithOverflow(ally, 310);
                launch(p, CHAIN, false);
                close(Mana.get(p), 390, "chain cost before splitting");
                check(SpellCaster.charges(p, CHAIN).current() == 1 && SpellCaster.charges(p, CHAIN).intervalRemaining() == 40, "chain interval");
                check(!SpellCaster.cast(p, CHAIN, CastSource.PLAYER).succeeded(), "second charge interval enforced");
                hide = true;
                next(p);
            }
            case 2 -> {
                capture(t, 4, "active-01-chain");
                if (t < 14) return;
                close(Mana.get(p), 350, "caster surplus");
                close(Mana.get(ally), 350, "ally surplus");
                close(ally.getAbsorptionAmount(), 7, "chain yellow hearts");
                close(IcePassives.layers(ally), 1, "chain shield");
                close(ally.getZ() - p.getZ(), 1.35, "ally landing");
                check(Mana.consume(p, 268), "spend surplus first");
                close(Mana.get(p), 82, "surplus spent once");
                move(ally, 0, 8, 180, 0);
                PlayerReviveServer.startBleeding(ally, p.damageSources().generic());
                check(PlayerRescue.downed(ally) && ActionRestrictions.stunned(ally), "mod bleed state blocks actions");
                check(!SpellCaster.cast(ally, SLASH, CastSource.COMMAND).succeeded(), "no cast while down");
                ready(p);
                launch(p, CHAIN, false);
                next(p);
            }
            case 3 -> {
                if (t < 11) return;
                double required = PlayerRevive.CONFIG.revive.requiredReviveProgress;
                close(PlayerReviveServer.getBleeding(ally).getProgress(), required * .5, "half revive bar");
                close(IcePassives.layers(ally), 2, "two ally layers");
                check(PlayerRescue.assist(ally, .5) && !PlayerRescue.downed(ally), "complete actual revive");
                move(ally, -10, 1, 180, 0);
                primary = dummy(p, 0, 10);
                primary.addEffect(new MobEffectInstance(ColdEffects.CHILL,100));
                ready(p);
                move(p,0,0,0,2);
                next(p);
            }
            case 4 -> {
                if (t < 10) return;
                launch(p, CHAIN, true);
                next(p);
            }
            case 5 -> {
                capture(t, 6,"active-01-hook");
                if (t < 14) return;
                close(primary.getBoundingBox().minZ - p.getBoundingBox().maxZ, 5, "five-block gap");
                check(primary.hasEffect(ColdEffects.FROZEN) && primary.getEffect(ColdEffects.CHILL).getDuration() > 120,
                        "already chilled enemy freezes and accumulates chill");
                check(primary.getHealth() < 496 && primary.hasEffect(IceEffects.BITE), "chain multi-hit and passive");
                primary.discard();
                if (Boolean.getBoolean("cubetale.iceChainOnly")) {
                    step = 101;
                    return;
                }
                primary = dummy(p, 1.9, 4);
                behind = dummy(p, -3, -3);
                ready(p);
                move(p,0,0,0,11);
                view = 2;
                next(p);
            }
            case 6 -> {
                if (t < 8) return;
                launch(p, SLASH, false);
                close(Mana.get(p),155,"slash mana");
                close(SpellCaster.charges(p,SLASH).intervalRemaining(),20,"slash interval");
                check(primary.hasEffect(ColdEffects.CHILL) && !primary.hasEffect(ColdEffects.FROZEN), "first slash chill only");
                check(primary.hasEffect(IceEffects.BITE) && primary.getHealth() < 495, "mixed slash with passive");
                close(behind.getHealth(), 500, "rear excluded");
                next(p);
            }
            case 7 -> {
                capture(t,4,"active-02-slash");
                if (t < 21) return;
                launch(p, SLASH, false);
                check(primary.hasEffect(ColdEffects.FROZEN), "second slash freezes");
                close(SpellCaster.charges(p, SLASH).current(), 0, "empty charges");
                before = SpellCaster.charges(p, SLASH).rechargeRemaining();
                SpellCaster.advanceRecovery(p, List.of(SLASH.get()), 20);
                close(SpellCaster.charges(p, SLASH).rechargeRemaining(), before - 20, "partial recharge");
                SpellCaster.advanceRecovery(p, List.of(SLASH.get()), 270);
                close(SpellCaster.charges(p, SLASH).current(), 1, "carry across a recovered charge");
                ready(p);
                close(SpellCaster.charges(p, SLASH).current(), 2, "full refresh");
                close(SpellCaster.charges(p, SLASH).intervalRemaining(), 0, "interval reset");
                primary.discard();
                behind.discard();
                view = 3;
                next(p);
            }
            case 8 -> {
                if (t < 12) return;
                p.setShiftKeyDown(true);
                check(!SpellCaster.cast(p, COMMAND, CastSource.PLAYER).succeeded(), "no empty formation");
                p.setShiftKeyDown(false);
                Mana.set(p, 44);
                check(!SpellCaster.cast(p, COMMAND, CastSource.PLAYER).succeeded(), "check summon surcharge");
                ready(p);
                move(p,0,0,0,9);
                primary = dummy(p,1.2,3.7);
                launch(p, COMMAND, false);
                close(Mana.get(p),155,"10 + 35 summon fee");
                var knight = guards(p).getFirst();
                close(knight.getMaxHealth(), 50, "guard health");
                close(knight.getAttributeValue(Attributes.ARMOR), 10, "guard armor");
                close(knight.getAttributeValue(Attributes.ARMOR_TOUGHNESS), 6, "guard toughness");
                close(knight.getAttributeValue(Attributes.MOVEMENT_SPEED), .325, "guard speed");
                close(knight.getAttributeValue(Attributes.ATTACK_DAMAGE), 12, "guard attack");
                check(!knight.addEffect(new MobEffectInstance(ColdEffects.CHILL,80)), "guard immunity");
                next(p);
            }
            case 9, 10, 11, 12 -> {
                int number = step - 8;
                if (number == 1 && t >= 11 && taken.add("front-camera")) view = 14;
                if (number == 1) capture(t,16,"active-03-front");
                if (number == 2 && t >= 11 && taken.add("profile-camera")) view = 13;
                if (number == 2) capture(t,16,"active-03-side");
                capture(t, number == 4 ? 5 : 7, "active-03-guard-" + number);
                capture(t, number == 4 ? 14 : 11, "active-03-impact-" + number);
                if (t < 17) return;
                close(guards(p).size(), number, "active guards");
                checkOpener(number);
                check(!primary.hasEffect(IceEffects.BITE), "guard does not proc frostbite");
                if (number == 2) check(primary.distanceToSqr(START.add(0,0,2)) < 2, "lift pulls towards guard");
                primary.discard();
                ready(p);
                if (number < 4) {
                    if (number == 1) view = 3;
                    if (number == 2) view = 4;
                    primary = dummy(p, 1.3, 4 + number);
                    launch(p, COMMAND, false);
                } else {
                    view = 8;
                    check(!SpellCaster.cast(p, COMMAND, CastSource.PLAYER).succeeded(), "guard cap");
                    primary = dummy(p,0,6);
                    launch(p, COMMAND, true);
                    close(Mana.get(p),190,"command only costs 10");
                }
                next(p);
            }
            case 13 -> {
                capture(t, 6, "active-03-line");
                if (t >= 8 && taken.add("burst-camera")) view = 4;
                capture(t, 16, "active-03-charge");
                capture(t, 19, "active-03-burst");
                if (t < 30) return;
                close(500 - primary.getHealth(), 75,"shared hit set, four guards");
                check(guardHits.stream().filter(h -> h.target.equals(primary.getUUID())
                        && h.action == FrostGuard.Motion.CHARGE).count() == 1,"one formation hit");
                check(guards(p).isEmpty(), "formation dismissed");
                primary.discard();
                ready(p);
                move(p,0,0,0,8);
                view = 15;
                launch(p, COFFIN, true);
                check(SpellCaster.isCasting(p),"totem chant");
                next(p);
            }
            case 14 -> {
                capture(t,35,"active-04-carve");
                if (t >= 41 && taken.add("hand-camera")) view = 0;
                capture(t,48,"active-04-carve-first");
                if (t < 55) return;
                check(p.getInventory().countItem(RescueItems.FROST_TOTEM.get()) == 1, "carved item");
                check(SpellCaster.cooldown(p, COFFIN) > 4700, "240s base cooldown");
                view = 0;
                p.setItemInHand(InteractionHand.OFF_HAND, Items.TOTEM_OF_UNDYING.getDefaultInstance());
                p.removeEffect(Invulnerability.EFFECT);
                p.removeEffect(IceEffects.SHIELD);
                p.setAbsorptionAmount(0);
                p.setHealth(20);
                IcePassives.grantShield(p);
                primary = dummy(p,0,4);
                p.invulnerableTime = 0;
                p.hurt(p.damageSources().mobAttack(primary),100);
                check(p.getHealth() == 20 && IcePassives.layers(p) == 0
                        && p.getInventory().countItem(RescueItems.FROST_TOTEM.get()) == 1, "shield before frost totem");
                hide = false;
                next(p);
            }
            case 15 -> {
                capture(t,12,"active-04-item");
                if (t < 21) return;
                // With the longer studio setup the 16-second passive can restore a new shield here.
                p.removeEffect(IceEffects.SHIELD);
                check(IcePassives.layers(p) == 0 && !p.hasEffect(Invulnerability.EFFECT),"totem trial has no earlier protection");
                p.invulnerableTime = 0;
                p.hurt(p.damageSources().mobAttack(primary),100);
                check(p.getOffhandItem().isEmpty() && p.getInventory().countItem(RescueItems.FROST_TOTEM.get()) == 1,
                        "vanilla totem before inventory frost totem");
                p.removeEffect(MobEffects.ABSORPTION);
                p.removeEffect(MobEffects.REGENERATION);
                p.invulnerableTime = 0;
                p.hurt(p.damageSources().mobAttack(primary), 100);
                check(p.getInventory().countItem(RescueItems.FROST_TOTEM.get()) == 0, "inventory frost totem after vanilla");
                close(p.getHealth(),7,"35% survival");
                close(p.getAbsorptionAmount(),12,"12 absorption");
                close(p.getEffect(ColdEffects.FROZEN).getDuration(),60,"self freeze bypass");
                check(primary.hasEffect(ColdEffects.FROZEN), "totem freezes attacker");
                view = 5;
                hide = true;
                next(p);
            }
            case 16 -> {
                capture(t,7,"active-04-trigger");
                if (t < 14) return;
                check(ActionRestrictions.stunned(p),"self freeze sustained");
                p.setItemInHand(InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                primary.discard();
                next(p);
            }
            case 17 -> {
                if (t < 52) return;
                check(!ActionRestrictions.stunned(p), "self freeze expires after three seconds");
                p.setHealth(20);
                p.setAbsorptionAmount(0);
                ready(p);
                move(p,0,0,0,5);
                view = 6;
                ally.removeAllEffects();
                ally.setAbsorptionAmount(0);
                move(ally,0,9,180,0);
                PlayerReviveServer.startBleeding(ally,p.damageSources().generic());
                check(!SpellCaster.cast(p, COFFIN, CastSource.PLAYER).succeeded(), "downed is not dead");
                PlayerReviveServer.kill(ally);
                check(!ally.isAlive() && !PlayerRescue.downed(ally), "confirmed bleed-out");
                launch(p, COFFIN, false);
                next(p);
            }
            case 18 -> {
                capture(t,32, "active-04-seal");
                if (t < 58) return;
                var list = p.level().getEntitiesOfClass(IceStatue.class, p.getBoundingBox().inflate(9));
                check(list.size() == 1 && ally.getUUID().equals(list.getFirst().soul()), "only one sealed player");
                coffin = list.getFirst();
                altar = coffin.position();
                close(coffin.getHealth(),200,"coffin health");
                close(coffin.getAttributeValue(Attributes.ARMOR),20,"coffin armor");
                close(coffin.getAttributeValue(Attributes.ARMOR_TOUGHNESS),12,"coffin toughness");
                close(ModAttributes.value(coffin,"physical_damage_resistance"),2,"physical resistance");
                close(ModAttributes.value(coffin,"water_damage_resistance"),3,"water resistance");
                primary = dummy(p, 6,3);
                check(!coffin.hurt(p.damageSources().mobAttack(primary),1000),"non-team damage rejected");
                close(altar.z, START.z + 2, "statue two blocks ahead");
                move(p, 0,-2.6,0,6);
                view = 0;
                next(p);
            }
            case 19 -> {
                capture(t,12, "active-04-coffin");
                if (t < 20) return;
                coffin.invulnerableTime = 0;
                coffin.hurt(p.damageSources().playerAttack(p), 100);
                close(coffin.getHealth(),200,"ordinary physical cannot break");
                view = 9;
                next(p);
                step = 90;
            }
            case 90 -> {
                if (t < 9) return;
                capture(t,9, "active-04-side");
                view = 10;
                next(p);
            }
            case 91 -> {
                capture(t,9,"active-04-angle");
                if (t < 13) return;
                coffin.invulnerableTime = 0;
                coffin.hurt(p.damageSources().indirectMagic(p,p),74);
                check(coffin.getHealth() < 200 && coffin.getHealth() > 100,"first fracture stage");
                view = 0;
                next(p);
            }
            case 92 -> {
                if (t < 11) return;
                capture(t,11,"active-04-damage1");
                coffin.invulnerableTime = 0;
                coffin.hurt(p.damageSources().indirectMagic(p,p),72);
                check(coffin.getHealth() < 100 && coffin.getHealth() > 0,"second fracture stage");
                next(p);
            }
            case 93 -> {
                if (t < 11) return;
                capture(t,11,"active-04-damage2");
                coffin.invulnerableTime = 0;
                coffin.hurt(p.damageSources().indirectMagic(p,p), 1100);
                check(!coffin.isAlive(), "teammate can shatter");
                next(p);
                step = 20;
            }
            case 20 -> {
                capture(t, 7,"active-04-revive");
                if (t < 17) return;
                var survivor = p.server.getPlayerList().getPlayer(ally.getUUID());
                check(survivor != null && survivor != ally && survivor.isAlive(), "vanilla player respawn transaction");
                ally = survivor;
                close(ally.getHealth(),ally.getMaxHealth() * .5,"half health after revival");
                check(ally.distanceToSqr(altar) < .1, "respawn at statue");
                primary.discard();
                move(p,0,0,0,1);
                move(ally,0,7,180,0);
                role(ally,Characters.STARIVER);
                ally.removeAllEffects();
                ally.setHealth(ally.getMaxHealth());
                ready(p);
                next(p);
            }
            case 21 -> {
                if (t < 15) return;
                primary = dummy(p,2,5);
                behind = dummy(p,2,-9);
                behind.getAttribute(ModAttributes.get("effect_resistance")).setBaseValue(.5);
                check(!SpellCaster.cast(p, PACT, CastSource.PLAYER).succeeded(),"325 mana requirement");
                Mana.setWithOverflow(p, 430);
                Mana.set(ally, 1);
                SpellCaster.setCooldown(ally, ThreefoldRotation.SKILL, 200);
                SpellCaster.setCooldown(p, COMMAND, 180);
                SpellCaster.setCooldown(p, COFFIN, 700);
                launch(p, SLASH, false);
                launch(p, PACT, false);
                check(SpellCaster.isCasting(p),"pact chant");
                view = 7;
                next(p);
            }
            case 22 -> {
                capture(t,15,"active-05-oath");
                capture(t,26,"active-05-pact");
                capture(t,30,"active-05-field");
                if (t >= 31 && taken.add("overview-camera")) view = 16;
                if (t < 32) return;
                check(p.hasEffect(IceEffects.EDGE) && ally.hasEffect(IceEffects.PACT), "both pact marks");
                check(IcePassives.active(ally) && !IceSkills.owner(ally),"granted ally passives");
                check(SpellCaster.cooldown(p,PACT) > 1200 && SpellCaster.cooldown(p,COFFIN) == 0
                        && SpellCaster.cooldown(p,COMMAND) == 0 && SpellCaster.cooldown(ally, ThreefoldRotation.SKILL) == 0,
                        "refresh both first four without fifth");
                close(SpellCaster.charges(p, SLASH).current(),2,"pact fills charges");
                close(Mana.get(p), Mana.max(p), "owner mana full");
                close(Mana.get(ally), Mana.max(ally), "partner mana full");
                check(primary.hasEffect(ColdEffects.FROZEN) && behind.hasEffect(ColdEffects.FROZEN), "level-wide freeze both directions");
                check(behind.getEffect(ColdEffects.FROZEN).getDuration()>70
                        && behind.getEffect(ColdEffects.CHILL).getDuration() <= 300, "only forced freeze ignores resistance");
                check(!ally.hasEffect(ColdEffects.CHILL) && !ally.hasEffect(ColdEffects.FROZEN),"spare allies");
                primary.invulnerableTime = 0;
                CombatActions.hurt(primary,p.damageSources().playerAttack(p),1);
                check(primary.hasEffect(IceEffects.DEVOUR), "pact devour");
                SpellCaster.setCooldown(ally, ThreefoldRotation.SKILL, 160);
                originalHp = ally.getMaxHealth();
                strike(ally,primary);
                close(SpellCaster.cooldown(ally,ThreefoldRotation.SKILL),140,"partner above half");
                strike(ally,primary);
                close(SpellCaster.cooldown(ally,ThreefoldRotation.SKILL),140,"three second cooldown");
                p.setHealth(8);
                ally.setHealth(ally.getMaxHealth() / 2);
                strike(ally,primary);
                close(p.getHealth(),8,"exactly half no trigger");
                ally.setHealth(2);
                strike(ally,primary);
                close(p.getHealth(),14,"caster healed independent of recharge");
                close(ally.getHealth(),8,"partner healed");
                strike(ally,primary);
                close(p.getHealth(),14,"two second heal cooldown");
                SpellCaster.setCooldown(p, PACT, 0);
                Mana.setWithOverflow(p,400);
                check(!SpellCaster.cast(p, PACT, CastSource.PLAYER).succeeded(), "no duplicate pact even without cooldown");
                next(p);
            }
            case 23 -> {
                capture(t,4,"active-05-field-wide");
                capture(t,6,"active-05-heal");
                if (t < 62) return;
                ally.setHealth((float) originalHp);
                before = SpellCaster.cooldown(ally, ThreefoldRotation.SKILL);
                strike(ally,primary);
                close(SpellCaster.cooldown(ally, ThreefoldRotation.SKILL), before - 20, "recovery resumes after three seconds");
                p.getScoreboard().removePlayerFromTeam(ally.getScoreboardName(),team);
                next(p);
            }
            case 24 -> {
                if (t < 4) return;
                check(!p.hasEffect(IceEffects.EDGE) && !ally.hasEffect(IceEffects.PACT) && !IcePassives.active(ally),"team loss unbinds pair");
                primary.discard();
                behind.discard();
                p.getScoreboard().addPlayerToTeam(ally.getScoreboardName(),team);
                move(p,0,0,0,0);
                move(ally,-5,7,180,0);
                view = 0;
                p.removeAllEffects();
                p.setHealth(20);
                p.setAbsorptionAmount(0);
                ready(p);
                launch(p,COFFIN,true);
                next(p);
            }
            case 25 -> {
                if (t < 8) return;
                check(SpellCaster.isCasting(p),"chant before lethal damage");
                p.removeEffect(IceEffects.SHIELD);
                p.invulnerableTime = 0;
                p.hurt(p.damageSources().generic(),100);
                check(PlayerRescue.downed(p) && p.isAlive(),"actual lethal hit enters PlayerRevive");
                next(p);
            }
            case 26 -> {
                if (t < 12) return;
                check(!SpellCaster.isCasting(p) && !SpellCaster.cast(p,SLASH,CastSource.PLAYER).succeeded(),"interrupt and refuse further casts");
                check(!PlayerGameplayPayloadEvent.allows(p,new SpellSlots.SelectPayload(0, CharacterSkills.inputRevision(p))),
                        "gameplay packet denied while downed");
                check(PlayerRescue.assist(p,.5), "half progress on fully ticking target");
                checkDowned = true;
                next(p);
            }
            case 27 -> {
                if (t < 10) return;
                close(PlayerReviveServer.getBleeding(p).getProgress(),PlayerRevive.CONFIG.revive.requiredReviveProgress*.5,
                        "actual bar retained with server defaults");
                check(PlayerRescue.assist(p,.5) && !PlayerRescue.downed(p),"rescue returns control");
                check(PlayerGameplayPayloadEvent.allows(p,new SpellSlots.SelectPayload(0, CharacterSkills.inputRevision(p))),
                        "allow interaction after revival");
                p.removeAllEffects();
                p.setHealth(20);
                move(p,0,0,0,5);
                p.setItemInHand(InteractionHand.MAIN_HAND,RescueItems.FROST_TOTEM.toStack());
                hide = false;
                view = 0;
                next(p);
            }
            case 28 -> {
                if (t < 17) return;
                capture(t,17,"active-04-first-hand");
                hide = true;
                view = 11;
                next(p);
            }
            case 29 -> {
                if (t < 11) return;
                capture(t,11,"active-04-third-hand");
                p.setItemInHand(InteractionHand.MAIN_HAND,net.minecraft.world.item.ItemStack.EMPTY);
                var at = START.add(0,0,2);
                var drop = new net.minecraft.world.entity.item.ItemEntity(p.level(),at.x,at.y,at.z,RescueItems.FROST_TOTEM.toStack());
                displayedTotem = drop;
                drop.setDeltaMovement(Vec3.ZERO);
                p.level().addFreshEntity(drop);
                view = 12;
                next(p);
            }
            case 30 -> {
                capture(t,6,"active-04-ground-a");
                capture(t,15,"active-04-ground");
                capture(t,28,"active-04-ground-b");
                if (t < 29) return;
                displayedTotem.discard();
                move(p,0,0,0,0);
                move(ally,0,8,180,0);
                ready(p);
                var wall = BlockPos.containing(START.add(0,0,4));
                p.serverLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                check(p.hasLineOfSight(ally),"can see over low wall");
                check(!SpellCaster.cast(p, CHAIN, CastSource.PLAYER).succeeded(),"body cannot cross low wall");
                close(Mana.get(p),200,"blocked pull keeps mana");
                close(SpellCaster.charges(p,CHAIN).current(),2,"blocked pull keeps charges");
                p.serverLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                ally.addTag("cube_tale_special_energy");
                Mana.set(ally, 1);
                launch(p,CHAIN,false);
                view = 0;
                next(p);
            }
            case 31 -> {
                if (t < 11) return;
                check(Mana.get(p) >= 145 && Mana.get(ally) < 20, "special energy skips mana sharing");
                close(ally.getZ()-p.getZ(),1.35,"special energy ally still pulled");
                ally.removeTag("cube_tale_special_energy");
                role(ally, Characters.EMPTY);
                ally.removeAllEffects();
                ally.setAbsorptionAmount(0);
                ally.setHealth(ally.getMaxHealth());
                move(ally,-9,-7,180,0);
                ready(p);
                launch(p,COMMAND,false);
                solo = guards(p).getFirst();
                check(solo.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN,70)),
                        "guard retains non-ice debuffs");
                close(solo.getAttributeValue(Attributes.MOVEMENT_SPEED),.325,"guard cancels slow modifier");
                view = 14;
                next(p);
            }
            case 32 -> {
                capture(t,33,"active-03-idle");
                if (t >= 34 && taken.add("idle-profile")) view = 13;
                capture(t,42,"active-03-idle-side");
                if (t >= 43 && taken.add("idle-three-quarter")) view = 3;
                capture(t,51,"active-03-idle-angle");
                if (t >= 52 && taken.add("rear-armor")) view = 17;
                capture(t,60,"active-03-idle-back");
                if (t < 62) return;
                // A client viewing a marker does not report local movement. Return to the
                // player before the knockback test, rather than resuming during the next cast.
                view = 0;
                primary = dummy(p,0,6);
                double dz = 4.47 + (primary.getBbWidth() + solo.getBbWidth()) / 2;
                primary.setPos(solo.position().add(0,0,dz));
                strike(p,primary);
                primary.addEffect(new MobEffectInstance(ColdEffects.CHILL,90));
                primary.invulnerableTime = 0;
                next(p);
            }
            case 33 -> {
                if (t < 24) return;
                check(guardHits.stream().anyMatch(h -> h.target.equals(primary.getUUID())
                        && h.action == FrostGuard.Motion.THRUST && h.water),"guard basic attack switches to water");
                close(solo.getZ()-START.z,1,"guard reaches with bounding boxes without moving");
                primary.discard();
                p.getScoreboard().removePlayerFromTeam(ally.getScoreboardName(),team);
                move(ally,0,4,180,0);
                ally.invulnerableTime = 0;
                solo.invulnerableTime = 0;
                solo.hurt(ally.damageSources().playerAttack(ally),4);
                close(playerVsGuard,6,"player versus guard +50 percent");
                p.removeEffect(IceEffects.SHIELD);
                p.invulnerableTime = 0;
                CombatActions.hurt(p,ally.damageSources().playerAttack(ally),1);
                next(p);
            }
            case 34 -> {
                if (t < 42) return;
                close(guardVsPlayer,6,"guard versus player -50 percent");
                p.getScoreboard().addPlayerToTeam(ally.getScoreboardName(),team);
                move(ally,0,9,180,0);
                move(p,0,0,0,0);
                primary=dummy(p,0,4);
                for (int y=0;y<3;y++)
                    p.serverLevel().setBlockAndUpdate(BlockPos.containing(START.add(0,y,2)),Blocks.STONE.defaultBlockState());
                ready(p);
                launch(p, COMMAND, true);
                next(p);
            }
            case 35 -> {
                if (t < 28) return;
                check(solo.isRemoved() && solo.getZ() < START.z + 2,"blocked charge stops before the wall");
                close(primary.getHealth(),500,"blocked charge does not hit behind wall");
                for (int y=0;y<3;y++)
                    p.serverLevel().setBlockAndUpdate(BlockPos.containing(START.add(0,y,2)),Blocks.AIR.defaultBlockState());
                primary.discard();
                ready(p);
                launch(p, COMMAND, false);
                solo = guards(p).getFirst();
                PlayerReviveServer.startBleeding(ally,p.damageSources().generic());
                PlayerReviveServer.kill(ally);
                move(p,5,0,0,4);
                ready(p);
                launch(p, COFFIN, false);
                step = 351;
                entered = p.level().getGameTime();
            }
            case 351 -> {
                if (t < 7) return;
                check(SpellCaster.isCasting(p), "seal is active before leaving the placement");
                move(p,5,-3,0,4);
                next(p);
            }
            case 352 -> {
                if (t < 7) return;
                check(!SpellCaster.isCasting(p) && Mana.get(p) == Mana.max(p) && !ally.isAlive()
                        && p.level().getEntitiesOfClass(IceStatue.class,p.getBoundingBox().inflate(10)).isEmpty(),
                        "leaving a seal cancels without consuming mana or pulling the dead out");
                move(p,5,0,0,4);
                launch(p, COFFIN, false);
                step = 36;
                entered = p.level().getGameTime();
            }
            case 36 -> {
                capture(t,38,"active-04-seal-first");
                if (t < 65) return;
                var statues = p.level().getEntitiesOfClass(IceStatue.class,p.getBoundingBox().inflate(10));
                check(statues.size()==1,"second seal exists" + (statues.size()==1 ? "" :
                        ", last=" + lastSeal + " waiting=" + !ally.isAlive() + " sameTeam=" + SpellRelations.isAlly(p,ally)
                        + " pos=" + p.position()));
                coffin = statues.getFirst();
                check(coffin.remaining() >= 575 && coffin.remaining() <= 590,"30 second timer in progress");
                next(p);
            }
            case 37 -> {
                if (t < 244) return;
                check(!solo.isRemoved() && guards(p).contains(solo),"guard outlives old 15 second timer");
                check(!coffin.isRemoved() && !ally.isAlive(),"unbroken statue still holds dead teammate");
                next(p);
            }
            case 38 -> {
                if (t < 510) return;
                check(coffin.isRemoved() && !ally.isAlive(),"unbroken statue expires without respawn");
                check(solo.isRemoved() && guards(p).isEmpty(),"guard expires after 40 seconds");
                move(p,0,0,0,19);
                ready(p);
                hide = false;
                view = 0;
                next(p);
            }
            case 39, 40, 41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51, 52 -> {
                int recordAt = step == 49 ? 57 : step >= 46 && step <= 50 ? 32 : 16;
                if (t < recordAt) return;
                if (step != 51) capture(t,recordAt, "active-range-" + step);
                if (t < recordAt + 2) return;
                var overhead = BlockPos.containing(START.add(0,2,2));
                var wall = BlockPos.containing(START.add(6,0,4));
                switch (step) {
                    case 39 -> p.serverLevel().setBlockAndUpdate(overhead, Blocks.STONE.defaultBlockState());
                    case 40 -> {
                        p.serverLevel().setBlockAndUpdate(overhead, Blocks.AIR.defaultBlockState());
                        move(p,0,0,0,38);
                    }
                    case 41 -> {
                        var connection = ally.connection;
                        connection.handleClientCommand(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(
                                net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
                        ally = connection.player;
                        check(ally.isAlive(), "manual respawn after timeout");
                        move(ally,0,8,180,0);
                        move(p,0,0,0,7);
                    }
                    case 42 -> {
                        move(ally,-9,-6,180,0);
                        primary = dummy(p,0,14);
                        move(p,0,0,0,3);
                    }
                    case 43 -> {
                        primary.discard();
                        move(p,0,0,0,43);
                    }
                    case 45,46,47,48 -> {
                        launch(p,COMMAND,false);
                        ready(p);
                        if (step == 48) {
                            p.serverLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                            move(p,5,0,0,32);
                        }
                    }
                    case 49 -> {
                        p.serverLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                        guards(p).forEach(FrostGuard::discard);
                        move(ally,0,9,180,0);
                        move(p,0,0,0,5);
                        Mana.setWithOverflow(p,350);
                    }
                    case 50 -> Mana.set(p,1);
                    case 51 -> p.setItemInHand(InteractionHand.MAIN_HAND, RescueItems.FROST_TOTEM.toStack());
                }
                if (step != 52) { next(p); return; }
                move(ally,-8,8,180,0);
                move(p,0,0,0,3);
                ally.removeAllEffects();
                p.setItemInHand(InteractionHand.MAIN_HAND,net.minecraft.world.item.ItemStack.EMPTY);
                primary = dummy(p,0,13);
                ready(p);
                hide = true;
                view = 0;
                next(p);
            }
            case 53 -> {
                if (t < 13) return;
                launch(p, CHAIN, true);
                next(p);
            }
            case 54 -> {
                capture(t,5,"active-min-chain");
                if (t < 19) return;
                check(primary.hasEffect(ColdEffects.CHILL), "minimum particles hook still lands");
                view = 2;
                next(p);
            }
            case 55 -> {
                if (t < 9) return;
                launch(p,SLASH,false);
                next(p);
            }
            case 56 -> {
                capture(t,4,"active-min-slash");
                if (t < 24) return;
                primary.discard();
                move(ally,0,8,180,0);
                move(p,0,0,0,5);
                view = 7;
                Mana.setWithOverflow(p,380);
                launch(p,PACT,false);
                next(p);
            }
            case 57 -> {
                capture(t,33,"active-min-field");
                if (t < 45) return;
                check(ally.hasEffect(IceEffects.PACT) && p.hasEffect(IceEffects.EDGE), "pact under minimum particles");
                view = 0;
                next(p);
            }
            case 58 -> {
                // No network listener ticks for the embedded peer. Drive the same ServerPlayer.doTick()
                // that ServerGamePacketListenerImpl normally runs, once per game tick, for the passive.
                if (t != lastPeerTick) {
                    ally.doTick();
                    lastPeerTick = t;
                }
                if (t < 557) return;
                check(ally.hasEffect(IceEffects.PACT) && IcePassives.layers(ally) == 1,
                        "shared passive restores one layer during the 30 second pact, layers=" + IcePassives.layers(ally)
                                + ", mark=" + ally.getEffect(IceEffects.PACT));
                next(p);
            }
            case 59 -> {
                if (t < 33) return;
                check(!p.hasEffect(IceEffects.EDGE) && !ally.hasEffect(IceEffects.PACT)
                        && !IcePassives.active(ally), "natural 30 second expiry clears both marks and shared passives");
                step = 100;
            }
            case 100, 101, 102, 103 -> {
                if (step == 103 && !command.tick(p, this::check)) return;
                if (step == 100 && !silver.tick(p, ally)) return;
                if (step == 101 && !chain.tick(p, ally, this::check)) return;
                if (step == 102 && !revival.tick(p, ally, this::check)) return;
                PlayerRevive.CONFIG.bleedInSingleplayer = originalReviveSetting;
                p.getScoreboard().removePlayerTeam(team);
                p.server.getPlayerList().remove(ally);
                embedded.finishAndReleaseAll();
                hide = false;
                view = 0;
                finished = true;
            }
            default -> throw new AssertionError("unknown step " + step);
        }
    }

    private static void strike(ServerPlayer attacker, Mob target) {
        target.invulnerableTime = 0;
        CombatActions.hurt(target,attacker.damageSources().playerAttack(attacker),1);
    }
}
