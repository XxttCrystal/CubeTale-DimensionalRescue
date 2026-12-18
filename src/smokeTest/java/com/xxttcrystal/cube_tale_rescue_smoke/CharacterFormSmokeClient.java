package com.xxttcrystal.cube_tale_rescue_smoke;

import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import com.xxttcrystal.cube_magic_content.registry.ContentSpells;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterPackets;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_magic_lib.api.form.PlayerForms;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastSource;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.item.ManaBraceletItem;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModItems;
import com.xxttcrystal.cube_tale_magic_lib.spell.ActiveSpellSlots;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellSlots;
import com.xxttcrystal.cube_tale_magic_lib.spell.cast.CastInput;
import com.xxttcrystal.cube_tale_magic_lib.spell.knowledge.SpellKnowledge;
import java.io.IOException;
import java.nio.file.Files;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import java.nio.file.Files;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import top.theillusivec4.curios.api.CuriosApi;

import static com.xxttcrystal.cube_tale_rescue_smoke.CharacterSmokeFixtures.*;

@EventBusSubscriber(modid = MOD_ID, value = Dist.CLIENT)
public final class CharacterFormSmokeClient {
    private static final int EXTRA_SLOT = SpellSlots.MAX_STORED;
    private static CharacterFormSmokeClient suite;
    private final Minecraft mc = Minecraft.getInstance();
    private final String world = "character-form-" + UUID.randomUUID();
    private final List<String> checks = new ArrayList<>();
    private Stage stage = Stage.START;
    private long deadline = System.nanoTime() + 180_000_000_000L;
    private int ticks;
    private boolean selectionRendered;
    private Long portalSample;
    private UUID firstRevision;
    private double manaBeforeCast;

    private enum Stage {
        START, CANCEL_FIRST, CREATE_MENU, CANCEL_MENU, MENU_SELECT, MENU_JOIN, LOCKED, CYCLED, SCROLLED, SELECTED, FORM_ACTIVE, STALE_SLOT, SELECTED_SLOT, CAST_RESOLVED, SWITCHED, CLEARED,
        REOPEN, RESTORED, DIED, RESPAWNED, RESET, RESET_SCALE1, RESELECTED, EMPTY_WORLD, EMPTY_JOINED, EMPTY_REOPEN, EMPTY_RESTORED, LEGACY_REOPEN, LEGACY_SELECTED, FINISHED
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("cubetale.characterSmoke")) return;
        if (suite == null) suite = new CharacterFormSmokeClient();
        suite.advance();
    }

    @SubscribeEvent
    public static void screenRendered(ScreenEvent.Render.Post event) {
        if (suite != null && suite.selectionOpen() && event.getScreen() == suite.mc.screen) {
            suite.selectionRendered = true;
        }
    }

    private void advance() {
        if (stage == Stage.FINISHED) return;
        try {
            if (System.nanoTime() > deadline) throw new AssertionError("Timed out at " + stage);
            ticks++;
            if (stage == Stage.START) {
                if (mc.getOverlay() == null && (mc.screen instanceof TitleScreen || mc.screen != null
                        && mc.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen"))) {
                    mc.options.pauseOnLostFocus = false;
                    mc.options.onboardAccessibility = false;
                    mc.options.save();
                    create(world);
                    next(Stage.CANCEL_FIRST);
                }
                return;
            }
            if (stage == Stage.REOPEN) {
                mc.createWorldOpenFlows().openWorld(world, () -> {
                    throw new AssertionError("Could not reopen smoke world");
                });
                next(Stage.RESTORED);
                return;
            }
            if (switch (stage) {
                case CANCEL_FIRST, CREATE_MENU, CANCEL_MENU, MENU_SELECT, LOCKED, CYCLED, SCROLLED, EMPTY_WORLD, EMPTY_REOPEN, LEGACY_REOPEN -> false;
                default -> mc.player == null || mc.level == null || mc.getSingleplayerServer() == null;
            }) return;
            switch (stage) {
                case CANCEL_FIRST -> {
                    if (!selectionOpen()) return;
                    check("single-player selection exists without a server, player, level, or save", mc.getSingleplayerServer() == null
                            && mc.player == null && mc.level == null && !Files.exists(mc.getLevelSource().getLevelPath(world)));
                    mc.screen.onClose();
                    check("cancelling returns to the menu without creating the world", mc.screen instanceof TitleScreen
                            && mc.getSingleplayerServer() == null && !Files.exists(mc.getLevelSource().getLevelPath(world)));
                    CreateWorldScreen.openFresh(mc, new TitleScreen());
                    next(Stage.CREATE_MENU);
                }
                case CREATE_MENU -> {
                    if (!(mc.screen instanceof CreateWorldScreen creation)) return;
                    creation.getUiState().setName("menu-" + world);
                    button("selectWorld.create").onPress();
                    next(Stage.CANCEL_MENU);
                }
                case CANCEL_MENU -> {
                    if (!selectionOpen()) return;
                    check("Create World button shows selection before the save folder or server exists",
                            mc.getSingleplayerServer() == null && !Files.exists(mc.getLevelSource().getLevelPath("menu-" + world)));
                    mc.screen.onClose();
                    check("Create World cancellation returns to its settings", mc.screen instanceof CreateWorldScreen);
                    button("selectWorld.create").onPress();
                    next(Stage.MENU_SELECT);
                }
                case MENU_SELECT -> {
                    if (!selectionOpen()) return;
                    confirmButton().onPress();
                    next(Stage.MENU_JOIN);
                }
                case MENU_JOIN -> {
                    if (mc.screen != null || !CharacterSelection.selectedId(mc.player).equals(Optional.of(Characters.EMPTY))) return;
                    check("confirming the normal creation menu starts its world with Empty",
                            mc.getSingleplayerServer().getWorldData().getLevelName().equals("menu-" + world));
                    mc.level.disconnect();
                    mc.disconnect(new TitleScreen());
                    create(world);
                    next(Stage.LOCKED);
                }
                case LOCKED -> {
                    if (!selectionOpen() || !selectionRendered) return;
                    int titleGap = mc.screen.height < 232 ? 11 : 14;
                    int buttonGap = mc.screen.height < 232 ? 3 : 5;
                    int totalHeight = titleGap + 184 + buttonGap + 20;
                    int windowTop = Math.max(titleGap + 2, (mc.screen.height - totalHeight) / 2 + titleGap);
                    check("selection panel rendered", capture("character-selection.png", mc.screen.width / 2, windowTop + 1) == 0x3298C8);
                    check("cycle buttons active for multiple candidates", navButton("<").active && navButton(">").active);
                    navButton("<").onPress();
                    next(Stage.CYCLED);
                }
                case CYCLED -> {
                    if (!selectionRendered) return;
                    capture("character-selection-second.png", mc.screen.width / 2, mc.screen.height / 2);
                    check("dossier viewport scrolls", mc.screen.mouseScrolled(mc.screen.width / 2.0, mc.screen.height / 2.0, 0, -8));
                    next(Stage.SCROLLED);
                }
                case SCROLLED -> {
                    if (!selectionRendered) return;
                    capture("character-selection-scrolled.png", mc.screen.width / 2, mc.screen.height / 2);
                    search().setValue("Unavailable");
                    check("ineligible character is absent from candidate search", !confirmButton().active);
                    search().setValue("Smoke Scout");
                    check("eligible character can be confirmed", confirmButton().active);
                    confirmButton().onPress();
                    next(Stage.SELECTED);
                }
                case SELECTED -> {
                    if (mc.screen != null || CharacterSelection.selectedId(mc.player).filter(CHARACTER::equals).isEmpty()) return;
                    onServer(player -> {
                        check("confirmed character unlocks gameplay", !CharacterSelection.locked(player)
                                && CharacterSelection.selectedId(player).orElseThrow().equals(CHARACTER));
                        check("selection grants one supply bundle and learned spell level", supplies(player) == 3
                                && SpellKnowledge.maxLearnedLevel(player, ContentSpells.RIPPLE.get()) == 2);
                        check("selection applies health before refill and fills mana", player.getMaxHealth() == 28
                                && player.getHealth() == 28 && Mana.get(player) == Mana.max(player));
                        player.getAttribute(ModAttributes.get("mana_regen")).setBaseValue(0);
                        SpellSlots.set(player, 0, Optional.of(ContentSpells.RIPPLE.getId()));
                        firstRevision = PlayerForms.revision(player);
                        check("registered form activates", PlayerForms.set(player, FORM));
                        check("form stacks with character health and enters once", player.getMaxHealth() == 34
                                && PASSIVE_EVENTS.equals(List.of("ENTER")));
                    });
                    next(Stage.FORM_ACTIVE);
                }
                case FORM_ACTIVE -> {
                    if (ticks < 8 || PlayerForms.currentId(mc.player).filter(FORM::equals).isEmpty()) return;
                    check("client receives form and a fresh revision", !PlayerForms.revision(mc.player).equals(firstRevision));
                    var entry = ActiveSpellSlots.entry(mc.player, EXTRA_SLOT).orElseThrow();
                    check("extra skill follows ordinary slot with its form level", ActiveSpellSlots.visible(mc.player).equals(List.of(0, EXTRA_SLOT))
                            && entry.spell().equals(ContentSpells.HEALING.getId()) && entry.formLevel() == 2);
                    check("form HUD rendered", capture("form-hud.png", 27, 10) == 0xF2D8D2);
                    PacketDistributor.sendToServer(new SpellSlots.SelectPayload(EXTRA_SLOT, firstRevision));
                    next(Stage.STALE_SLOT);
                }
                case STALE_SLOT -> {
                    if (ticks < 8) return;
                    onServer(player -> {
                        check("form passive ticks on the server", passiveTicks > 0);
                        check("stale revision cannot select a form slot", PlayerForms.selectedSkill(player) == -1);
                    });
                    SpellSlots.requestSelect(mc.player, EXTRA_SLOT);
                    next(Stage.SELECTED_SLOT);
                }
                case SELECTED_SLOT -> {
                    if (ActiveSpellSlots.selected(mc.player) != EXTRA_SLOT) return;
                    onServer(player -> {
                        check("current revision selects extra slot on both sides", ActiveSpellSlots.selected(player) == EXTRA_SLOT);
                        check("temporary spell stays out of permanent knowledge", !SpellKnowledge.knows(player, ContentSpells.HEALING.get()));
                        CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler(ManaBraceletItem.SLOT).orElseThrow()
                                .getStacks().setStackInSlot(0, new ItemStack(ModItems.MANA_BRACELET.get()));
                        player.setHealth(20);
                        manaBeforeCast = Mana.get(player);
                    });
                    CastInput.sendPress(mc.player, CastInput.Trigger.KEY);
                    next(Stage.CAST_RESOLVED);
                }
                case CAST_RESOLVED -> {
                    if (ticks < 30) return;
                    onServer(player -> {
                        var healing = ContentSpells.HEALING;
                        check("bracelet cast resolves through the selected form slot", !SpellCaster.isCasting(player)
                                && SpellCaster.cooldown(player, healing) > 0 && player.getHealth() > 20);
                        check("completed cast spends exactly the level two mana cost",
                                Mana.get(player) == manaBeforeCast - healing.get().properties().manaCost(2));
                        SpellCaster.setCooldown(player, healing, 0);
                        check("form can start another temporary cast", SpellCaster.cast(player, healing, CastSource.FORM).succeeded());
                        check("temporary chant starts at registered form level", SpellCaster.activeCast(player)
                                .filter(cast -> cast.source() == CastSource.FORM && cast.spellLevel() == 2).isPresent());
                        check("switching forms cancels chant and swaps attribute sources", PlayerForms.set(player, ALTERNATE)
                                && !SpellCaster.isCasting(player) && player.getMaxHealth() == 31
                                && PASSIVE_EVENTS.equals(List.of("ENTER", "CHANGE")));
                    });
                    next(Stage.SWITCHED);
                }
                case SWITCHED -> {
                    if (PlayerForms.currentId(mc.player).filter(ALTERNATE::equals).isEmpty()) return;
                    check("client falls back to ordinary slot after switch", ActiveSpellSlots.visible(mc.player).equals(List.of(0))
                            && ActiveSpellSlots.selected(mc.player) == 0);
                    onServer(player -> {
                        PlayerForms.clear(player);
                        check("clearing form removes only its own modifiers", player.getMaxHealth() == 28
                                && CharacterSelection.selectedId(player).filter(CHARACTER::equals).isPresent());
                        check("cleared form cannot cast its extra spell", !SpellCaster.cast(player, ContentSpells.HEALING, CastSource.FORM).succeeded());
                    });
                    next(Stage.CLEARED);
                }
                case CLEARED -> {
                    if (ticks < 8 || PlayerForms.currentId(mc.player).isPresent()) return;
                    check("form HUD hides when form clears", capture("form-cleared.png", 27, 8) != 0xD0B3AD);
                    onServer(player -> {
                        PlayerForms.set(player, FORM);
                        player.setHealth(32);
                        firstRevision = PlayerForms.revision(player);
                    });
                    mc.level.disconnect();
                    mc.disconnect(new TitleScreen());
                    next(Stage.REOPEN);
                }
                case RESTORED -> {
                    if (ticks < 15 || mc.screen != null || PlayerForms.currentId(mc.player).filter(FORM::equals).isEmpty()) return;
                    onServer(player -> {
                        check("reopen restores character and form without repeating rewards", !CharacterSelection.locked(player)
                                && CharacterSelection.selectedId(player).filter(CHARACTER::equals).isPresent() && supplies(player) == 3);
                        check("reopen restores attributes before loading health", player.getMaxHealth() == 34 && player.getHealth() == 32);
                        check("reopen restores passive once with new revision", PASSIVE_EVENTS.equals(List.of("ENTER", "CHANGE", "ENTER", "LOGOUT", "RESTORE"))
                                && !firstRevision.equals(PlayerForms.revision(player)));
                        player.kill();
                    });
                    next(Stage.DIED);
                }
                case DIED -> {
                    if (!(mc.screen instanceof DeathScreen)) return;
                    onServer(player -> check("actual death removes active form with death reason", PlayerForms.currentId(player).isEmpty()
                            && PASSIVE_EVENTS.getLast().equals("DEATH")));
                    mc.player.connection.send(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
                    next(Stage.RESPAWNED);
                }
                case RESPAWNED -> {
                    if (mc.screen != null || !mc.player.isAlive() || ticks < 10) return;
                    onServer(player -> {
                        check("respawn restores role and only its health modifier", CharacterSelection.selectedId(player).filter(CHARACTER::equals).isPresent()
                                && !CharacterSelection.locked(player) && PlayerForms.currentId(player).isEmpty()
                                && player.getHealth() == 28 && player.getMaxHealth() == 28);
                        check("respawn retains supplies and learned level without duplication", supplies(player) == 3
                                && SpellKnowledge.maxLearnedLevel(player, ContentSpells.RIPPLE.get()) == 2);
                        var commands = player.server.getCommands().getDispatcher();
                        try {
                            var source = player.createCommandSourceStack().withPermission(2);
                            check("admin query finds selected role", commands.execute("dimensionalrescue character get @s", source) == 1);
                            check("admin reset reopens selection", commands.execute("dimensionalrescue character reset @s", source) == 1
                                    && CharacterSelection.locked(player) && CharacterSelection.selectedId(player).isEmpty() && player.getMaxHealth() == 20);
                        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException error) {
                            throw new AssertionError(error);
                        }
                    });
                    next(Stage.RESET);
                }
                case RESET -> {
                    if (!selectionOpen()) return;
                    mc.options.guiScale().set(1);
                    mc.resizeDisplay();
                    next(Stage.RESET_SCALE1);
                }
                case RESET_SCALE1 -> {
                    if (!selectionOpen() || !selectionRendered) return;
                    int titleGap = mc.screen.height < 232 ? 11 : 14;
                    int buttonGap = mc.screen.height < 232 ? 3 : 5;
                    int totalHeight = titleGap + 184 + buttonGap + 20;
                    int windowTop = Math.max(titleGap + 2, (mc.screen.height - totalHeight) / 2 + titleGap);
                    check("selection panel crisp at 1x GUI scale", mc.getWindow().getGuiScale() == 1.0
                            && capture("character-selection-scale1.png", mc.screen.width / 2, windowTop + 1) == 0x3298C8);
                    mc.options.guiScale().set(0);
                    mc.resizeDisplay();
                    search().setValue("Smoke Scout");
                    confirmButton().onPress();
                    next(Stage.RESELECTED);
                }
                case RESELECTED -> {
                    if (mc.screen != null || CharacterSelection.selectedId(mc.player).filter(CHARACTER::equals).isEmpty()) return;
                    onServer(player -> check("choosing after reset cannot grant a second bundle", supplies(player) == 3
                            && !CharacterSelection.locked(player) && player.getMaxHealth() == 28));
                    mc.level.disconnect();
                    mc.disconnect(new TitleScreen());
                    create("empty-" + world);
                    next(Stage.EMPTY_WORLD);
                }
                case EMPTY_WORLD -> {
                    if (!selectionOpen() || !selectionRendered) return;
                    if (portalSample == null) {
                        check("public roles require manual confirmation", mc.getSingleplayerServer() == null
                                && confirmButton().active && navButton("<").active && navButton(">").active);
                        search().setValue(Characters.STARIVER.toString());
                        check("Stariver is a selectable public role", confirmButton().active
                                && !navButton("<").active && !navButton(">").active);
                        search().setValue(Characters.EMPTY.toString());
                        portalSample = portalSignature(false);
                        return;
                    }
                    if (ticks < 15 || portalSignature(false) == portalSample) return;
                    portalSignature(true);
                    check("portal animates at the edge of the screen without a world", mc.level == null);
                    confirmButton().onPress();
                    next(Stage.EMPTY_JOINED);
                }
                case EMPTY_JOINED -> {
                    if (mc.screen != null || !CharacterSelection.selectedId(mc.player).equals(Optional.of(Characters.EMPTY))) return;
                    onServer(player -> {
                        check("Empty starts with no items, attribute changes or starting spell", player.getInventory().isEmpty()
                                && player.getMaxHealth() == 20 && !SpellKnowledge.knows(player, ContentSpells.RIPPLE.getId()));
                        try {
                            var source = player.createCommandSourceStack().withPermission(2);
                            var dispatcher = player.server.getCommands().getDispatcher();
                            check("form set and remove commands change the active form", dispatcher.execute("form set " + FORM, source) == 1
                                    && PlayerForms.currentId(player).filter(FORM::equals).isPresent()
                                    && dispatcher.execute("form remove", source) == 1 && PlayerForms.currentId(player).isEmpty());
                            boolean rejected = false;
                            try { dispatcher.execute("character set " + UNAVAILABLE + " soft", source); }
                            catch (com.mojang.brigadier.exceptions.CommandSyntaxException expected) { rejected = true; }
                            check("soft set respects eligibility while force bypasses it", rejected
                                    && dispatcher.execute("character set " + UNAVAILABLE + " force", source) == 1
                                    && CharacterSelection.selectedId(player).filter(UNAVAILABLE::equals).isPresent());
                            check("Empty consumes first rewards even when another profession is forced", dispatcher.execute("character set " + CHARACTER + " force", source) == 1
                                    && supplies(player) == 0 && !SpellKnowledge.knows(player, ContentSpells.RIPPLE.getId()));
                            check("GUI reset accepts false and reopens the protected gate", dispatcher.execute("character reset gui false", source) == 1
                                    && CharacterSelection.locked(player));
                            check("GUI reset accepts true and reopens the protected gate", dispatcher.execute("character reset gui true", source) == 1
                                    && CharacterSelection.locked(player));
                            check("true permits a fresh initialization after Empty",
                                    dispatcher.execute("character set " + CHARACTER + " force", source) == 1
                                            && supplies(player) == 3 && SpellKnowledge.knows(player, ContentSpells.RIPPLE.getId()));
                            check("remove clears profession and closes the gate", dispatcher.execute("character remove", source) == 1
                                    && CharacterSelection.selectedId(player).isEmpty() && !CharacterSelection.locked(player));
                        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException exception) {
                            throw new AssertionError(exception);
                        }
                    });
                    mc.level.disconnect();
                    mc.disconnect(new TitleScreen());
                    next(Stage.EMPTY_REOPEN);
                }
                case EMPTY_REOPEN -> {
                    mc.createWorldOpenFlows().openWorld("empty-" + world, () -> { throw new AssertionError("Could not reopen world"); });
                    check("explicitly removed profession skips the pre-entry GUI", !selectionOpen());
                    next(Stage.EMPTY_RESTORED);
                }
                case EMPTY_RESTORED -> {
                    if (ticks < 20 || mc.screen != null) return;
                    onServer(player -> check("removed profession stays absent after reopening", !CharacterSelection.locked(player)
                            && CharacterSelection.selectedId(player).isEmpty() && supplies(player) == 3));
                    onServer(player -> {
                        try {
                            var commands = player.server.getCommands().getDispatcher();
                            var source = player.createCommandSourceStack().withPermission(2);
                            commands.execute("character reset gui", source);
                        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException exception) {
                            throw new AssertionError(exception);
                        }
                    });
                    mc.level.disconnect();
                    mc.disconnect(new TitleScreen());
                    next(Stage.LEGACY_REOPEN);
                }
                case LEGACY_REOPEN -> {
                    mc.createWorldOpenFlows().openWorld("empty-" + world, () -> { throw new AssertionError("Could not reopen world"); });
                    check("an existing unselected save opens selection before any integrated server runs", selectionOpen()
                            && mc.level == null && mc.getSingleplayerServer() == null);
                    confirmButton().onPress();
                    next(Stage.LEGACY_SELECTED);
                }
                case LEGACY_SELECTED -> {
                    if (mc.screen != null || !CharacterSelection.selectedId(mc.player).equals(Optional.of(Characters.EMPTY))) return;
                    finish(null);
                }
                default -> throw new IllegalStateException(stage.name());
            }
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void create(String name) {
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_KEEPINVENTORY).set(true, null);
        rules.getRule(GameRules.RULE_NATURAL_REGENERATION).set(false, null);
        mc.createWorldOpenFlows().createFreshLevel(name,
                new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.NORMAL, false, rules, WorldDataConfiguration.DEFAULT),
                new WorldOptions(11, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private void onServer(Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        UUID playerId = mc.player.getUUID();
        server.submit(() -> action.accept(server.getPlayerList().getPlayer(playerId))).join();
    }

    private boolean selectionOpen() {
        return mc.screen != null && mc.screen.getClass().getSimpleName().equals("CharacterSelectionScreen");
    }

    private EditBox search() {
        return mc.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
    }

    private Button confirmButton() { return button("character.cube_tale_dimensional_rescue.confirm"); }

    private Button button(String key) {
        return mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getMessage().getContents() instanceof TranslatableContents text
                        && text.getKey().equals(key)).findFirst().orElseThrow();
    }

    private Button navButton(String symbol) {
        return mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getMessage().getString().equals(symbol)).findFirst().orElseThrow();
    }

    private static int supplies(ServerPlayer player) {
        return player.getInventory().countItem(Items.PRISMARINE_SHARD);
    }

    private long portalSignature(boolean save) throws IOException {
        try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            if (save) image.writeToFile(mc.gameDirectory.toPath().resolve("character-selection-portal.png"));
            long signature = 0;
            for (int y = 16; y < image.getHeight() - 16; y += 11) {
                for (int x = 5; x < Math.min(50, image.getWidth() / 16); x += 7) {
                    signature = 31 * signature + image.getPixelRGBA(x, y);
                }
            }
            return signature;
        }
    }

    private int capture(String filename, int guiX, int guiY) throws IOException {
        try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(mc.gameDirectory.toPath().resolve(filename));
            double scale = mc.getWindow().getGuiScale();
            return image.getPixelRGBA((int) (guiX * scale), (int) (guiY * scale)) & 0xFFFFFF;
        }
    }

    private void next(Stage next) {
        stage = next;
        ticks = 0;
        selectionRendered = false;
        deadline = System.nanoTime() + 90_000_000_000L;
    }

    private void check(String name, boolean condition) {
        if (!condition) throw new AssertionError(name);
        checks.add(name);
        LogUtils.getLogger().info("Character/form smoke PASS: {}", name);
    }

    private void finish(Throwable failure) {
        if (failure != null) LogUtils.getLogger().error("Character/form smoke failed at {}", stage, failure);
        var report = Map.of("status", failure == null ? "passed" : "failed", "stage", stage.name(),
                "world", world, "checks", checks, "failure", failure == null ? "" : failure.toString());
        stage = Stage.FINISHED;
        try (var writer = Files.newBufferedWriter(mc.gameDirectory.toPath().resolve("character-form-report.json"))) {
            new GsonBuilder().setPrettyPrinting().create().toJson(report, writer);
        } catch (IOException error) {
            LogUtils.getLogger().error("Cannot write character/form smoke report", error);
        }
        if (mc.level != null) mc.level.disconnect();
        if (mc.getSingleplayerServer() != null) mc.disconnect(new TitleScreen());
        mc.stop();
    }
}
