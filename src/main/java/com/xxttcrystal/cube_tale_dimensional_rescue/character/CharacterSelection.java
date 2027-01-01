package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.xxttcrystal.cube_tale_magic_lib.api.form.PlayerForms;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.CharacterDefinition;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.CharacterEligibility;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TraceService;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Lanmao;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.ReaperSkills;
import com.xxttcrystal.cube_tale_dimensional_rescue.one36.One36;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.LanmaoSkills;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributesLoadedEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.player.PlayerGameplayPayloadEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.spell.knowledge.SpellKnowledge;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.WorldData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class CharacterSelection {
    private static final ResourceLocation MODIFIERS = DimensionalRescue.id("character_attributes");
    private static final State EMPTY = new State(Optional.empty(), false, false, new UUID(0, 0));
    private static final Codec<State> SAVE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.optionalFieldOf("character").forGetter(State::id),
            Codec.BOOL.optionalFieldOf("initialized", false).forGetter(State::initialized),
            Codec.BOOL.optionalFieldOf("dismissed", false).forGetter(State::dismissed)
    ).apply(instance, State::new));
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(
            NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<State>> STATE = ATTACHMENTS.register("character_selection", () -> AttachmentType.builder(() -> EMPTY)
            .serialize(SAVE_CODEC, state -> state.id().isPresent() || state.initialized() || state.dismissed()).copyOnDeath()
            .sync((holder, recipient) -> holder == recipient,
                    net.minecraft.network.codec.StreamCodec.composite(
                            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), State::id,
                            net.minecraft.core.UUIDUtil.STREAM_CODEC, State::revision,
                            (id, revision) -> new State(id, false, false, revision))).build());
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Gate>> GATE = ATTACHMENTS.register("character_selection_gate", () ->
            AttachmentType.builder(() -> new Gate(UUID.randomUUID(), List.of(), Vec3.ZERO)).build());
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> DRAGON_EQUIPPED = ATTACHMENTS.register("black_dragon_equipped", () ->
            AttachmentType.builder(() -> false).serialize(Codec.BOOL, Boolean::booleanValue).copyOnDeath().build());

    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> ECLIPSE_ISSUED = ATTACHMENTS.register("eclipse_issued", () ->
            AttachmentType.builder(() -> false).serialize(Codec.BOOL, Boolean::booleanValue).copyOnDeath().build());

    private CharacterSelection() {}

    public static Optional<ResourceLocation> selectedId(Player player) { return state(player).id(); }

    public static boolean locked(Player player) { return player.hasData(GATE); }

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
        TraceService.register(bus);
        for (var skill : ReaperSkills.ORDER)
            com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(skill,
                    Fun10156::owner, player -> state(player).revision());
        for (var skill : One36.ORDER)
            com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(skill,
                    One36::owner, player -> state(player).revision());
        for (var skill : LanmaoSkills.ORDER)
            com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(skill,
                    Lanmao::owner, player -> state(player).revision());
        for (var skill : MaofeiSkills.ORDER)
            com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(skill,
                    player -> MaofeiSkills.allowed(player, skill.get()), player -> state(player).revision());
        for (var skill : com.xxttcrystal.cube_tale_dimensional_rescue.medical.Strategies.ORDER)
            com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(skill,
                    com.xxttcrystal.cube_tale_dimensional_rescue.medical.Strategies::owner, player -> state(player).revision());
        for (var skill : com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage.ORDER)
            com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(skill,
                    com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage::owner, player -> state(player).revision());
        for (var skill : com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceSkills.ORDER)
            com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(skill,
                    com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceSkills::owner, player -> state(player).revision());
        com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(
                com.xxttcrystal.cube_magic_content.registry.ContentSpells.DRAGON_ROAR,
                player -> selectedId(player).filter(BlackDragonBoss.ID::equals).isPresent(),
                player -> state(player).revision());
        com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(
                com.xxttcrystal.cube_magic_content.registry.ContentSpells.DRAGON_MOMENTUM,
                player -> selectedId(player).filter(BlackDragonBoss.ID::equals).isPresent(),
                player -> state(player).revision());
        com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(
                com.xxttcrystal.cube_magic_content.registry.ContentSpells.BLADE_ASSASSINATION,
                player -> selectedId(player).filter(BlackDragonBoss.ID::equals).isPresent(),
                player -> state(player).revision());
        bus.addListener(CharacterPackets::register);
        com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(
                com.xxttcrystal.cube_magic_content.registry.ContentSpells.DRAGON_POWER,
                player -> selectedId(player).filter(BlackDragonBoss.ID::equals).isPresent(),
                player -> state(player).revision());
        bus.addListener(CharacterAdmission::registerTask);
        for (var skill : StariverPassives.skills())
            com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(skill,
                    StariverPassives::isStariver, player -> state(player).revision());
        com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(
                com.xxttcrystal.cube_tale_dimensional_rescue.spell.BlackDragonSpells.DRAGON_SCION,
                BlackDragonBoss::isBlackDragon,
                player -> state(player).revision());
        com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills.register(
                com.xxttcrystal.cube_tale_dimensional_rescue.spell.BlackDragonSpells.FINAL_VORTEX,
                BlackDragonBoss::isBlackDragon, player -> state(player).revision());
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, PlayerEvent.PlayerLoggedInEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                var approved = CharacterAdmission.takeChoice(player);
                if (approved != null && selectedId(player).isEmpty()) applyChoice(player, approved);
                refresh(player, true);
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, PlayerEvent.PlayerRespawnEvent.class, event -> refresh(event.getEntity(), false));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, event -> refresh(event.getEntity(), false));
        NeoForge.EVENT_BUS.addListener(CharacterSelection::restoreAttributes);
        NeoForge.EVENT_BUS.addListener(CharacterSelection::tick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CharacterSelection::protect);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CharacterSelection::preventPickup);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerGameplayPayloadEvent.class, event -> {
            if (locked(event.player())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, SpellEvent.PreCast.class, event -> {
            if (event.context().caster() instanceof Player player && locked(player)) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(CharacterSelection::commands);
    }

    static void commit(ServerPlayer player, CharacterPackets.Commit packet) {
        Gate gate = player.getExistingDataOrNull(GATE);
        if (gate == null || !gate.session().equals(packet.session()) || !player.isAlive()
                || selectedId(player).isPresent()) return;
        if (!gate.candidates().contains(packet.character()) || !available(player).contains(packet.character())) {
            updateChoices(player, available(player), true);
            return;
        }

        applyChoice(player, packet.character());
        player.removeData(GATE);
        sendFinished(player);
    }

    private static void applyChoice(ServerPlayer player, ResourceLocation id) {
        applyChoice(player, id, false);
    }

    private static void applyChoice(ServerPlayer player, ResourceLocation id, boolean transformer) {
        CharacterDefinition choice = Characters.REGISTRY.get(id);
        if (choice == null || !PlayerAttributeModifiers.supports(player, choice.initialAttributes())) return;
        State before = state(player);
        player.setData(STATE, new State(Optional.of(id), true, false));
        PlayerAttributeModifiers.apply(player, MODIFIERS, choice.initialAttributes());
        if (Characters.MAOFEI.equals(id)) Maofei.enter(player);
        if (Characters.LANMAO.equals(id)) {
            var harp = com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems.LIUFENG;
            if (!player.getInventory().contains(stack -> stack.is(harp.get()))) grantStacks(player, List.of(harp.toStack()));
            Lanmao.enter(player);
        }
        if (Characters.FUN.equals(id)) issueEclipse(player, choice);
        if (Characters.ICE.equals(id)) IceCounters.refresh(player);
        if (Characters.STARIVER.equals(id)) StariverPassives.enter(player, !before.initialized());
        if (BlackDragonBoss.ID.equals(id)) {
            player.setHealth(player.getMaxHealth());
            if (transformer) {
                equipSummonedDragon(player, choice);
                player.setData(DRAGON_EQUIPPED, true);
            } else if (!Boolean.TRUE.equals(player.getExistingDataOrNull(DRAGON_EQUIPPED))) {
                player.setData(DRAGON_EQUIPPED, true);
                grantBlackDragonLoadout(player, choice);
            }
        } else if (!before.initialized() && !Characters.EMPTY.equals(id)) {
            if (Characters.BINGTANG.equals(id)) Ampoule.issueMissing(player);
            else if (!Characters.FUN.equals(id) && !Characters.STARIVER.equals(id) && !Characters.MAOFEI.equals(id)
                    && !Characters.LANMAO.equals(id)) grantItems(player, choice);
            for (CharacterDefinition.StartingSpell spell : choice.startingSpells()) {
                try {
                    SpellKnowledge.learn(player, spell.id(), spell.level(), SpellKnowledge.LearnSource.CHARACTER);
                } catch (RuntimeException exception) {
                    LogUtils.getLogger().error("Starting spell {} failed for {}", spell.id(), player.getUUID(), exception);
                }
            }
            player.setHealth(player.getMaxHealth());
            if (!Characters.LANMAO.equals(id)) Mana.set(player, Mana.max(player));
        }
    }

    // Saves from before Eclipse have an initialized character but no weapon. A lost or
    // traded scythe must not reappear on login, character swaps or respawn.
    private static void issueEclipse(ServerPlayer player, CharacterDefinition character) {
        if (player.getData(ECLIPSE_ISSUED)) return;
        var scythe = character.startingItems().getFirst();
        if (!player.getInventory().contains(stack -> stack.is(scythe.getItem())))
            grantStacks(player, List.of(scythe));
        player.setData(ECLIPSE_ISSUED, true);
    }

    private static void grantBlackDragonLoadout(ServerPlayer player, CharacterDefinition character) {
        var inventory = new PlayerMainInvWrapper(player.getInventory());
        for (var template : character.startingItems()) {
            var stack = template.copy();
            if (stack.getItem() instanceof net.minecraft.world.item.ArmorItem armorItem) {
                var slot = armorItem.getEquipmentSlot();
                if (player.getItemBySlot(slot).isEmpty()) {
                    player.setItemSlot(slot, stack);
                    continue;
                }
            }
            stow(player, inventory, stack);
        }
        player.inventoryMenu.broadcastChanges();
    }

    private static void equipSummonedDragon(ServerPlayer player, CharacterDefinition character) {
        var inventory = player.getInventory();
        var storage = new PlayerMainInvWrapper(inventory);
        for (var template : character.startingItems()) {
            if (!(template.getItem() instanceof net.minecraft.world.item.ArmorItem armor)) continue;
            var slot = armor.getEquipmentSlot();
            var worn = player.getItemBySlot(slot);
            if (worn.is(template.getItem())) continue;
            ItemStack replacement = template.copy();
            for (int index = 0; index < inventory.getContainerSize(); index++) {
                if (!inventory.getItem(index).is(template.getItem())) continue;
                replacement = inventory.removeItem(index, 1);
                break;
            }
            player.setItemSlot(slot, replacement);
            stow(player, storage, worn);
        }
        for (var template : character.startingItems()) {
            if (template.getItem() instanceof net.minecraft.world.item.ArmorItem || inventory.contains(stack -> stack.is(template.getItem()))) continue;
            int slot = inventory.getFreeSlot();
            if (slot < 0) slot = (inventory.selected + 1) % net.minecraft.world.entity.player.Inventory.getSelectionSize();
            var displaced = inventory.getItem(slot);
            inventory.setItem(slot, template.copy());
            stow(player, storage, displaced);
        }
        inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
    }

    private static void stow(ServerPlayer player, PlayerMainInvWrapper inventory, ItemStack stack) {
        if (stack.isEmpty()) return;
        var remainder = ItemHandlerHelper.insertItemStacked(inventory, stack, false);
        if (!remainder.isEmpty()) {
            var drop = new ItemEntity(player.level(), player.getX(), player.getY() + 0.25, player.getZ(), remainder);
            drop.setTarget(player.getUUID());
            drop.setPickUpDelay(0);
            player.level().addFreshEntity(drop);
        }
    }

    private static void grantItems(ServerPlayer player, CharacterDefinition character) {
        grantStacks(player, character.startingItems());
    }

    static void grantStacks(ServerPlayer player, java.util.List<ItemStack> items) {
        var inventory = new PlayerMainInvWrapper(player.getInventory());
        for (var item : items) {
            var remainder = ItemHandlerHelper.insertItemStacked(inventory, item, false);
            if (remainder.isEmpty()) continue;
            var remaining = new ItemEntity(player.level(), player.getX(), player.getY() + 0.25, player.getZ(), remainder);
            remaining.setTarget(player.getUUID());
            remaining.setPickUpDelay(0);
            player.level().addFreshEntity(remaining);
        }
        player.inventoryMenu.broadcastChanges();
    }

    private static State state(Player player) {
        return Optional.ofNullable(player.getExistingDataOrNull(STATE)).orElse(EMPTY);
    }

    static State savedState(CompoundTag playerTag) {
        if (playerTag == null) return EMPTY;
        return SAVE_CODEC.parse(NbtOps.INSTANCE, playerTag.getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY)
                .getCompound(STATE.getId().toString())).result().orElse(EMPTY);
    }

    static CharacterEligibility eligibility(GameProfile profile, WorldData world, State state) {
        return new CharacterEligibility(profile, world.getLevelName(), world.getDifficulty(), world.getGameType(),
                world.isHardcore(), state.id(), state.initialized(), state.dismissed());
    }

    private static boolean eligible(CharacterEligibility context, CharacterDefinition definition) {
        try {
            return definition.available().test(context);
        } catch (RuntimeException exception) {
            LogUtils.getLogger().error("Character eligibility check failed for {}", context.playerId(), exception);
            return false;
        }
    }

    private static List<ResourceLocation> available(ServerPlayer player) {
        return candidates(eligibility(player.getGameProfile(), player.server.getWorldData(), state(player))).stream()
                .filter(id -> PlayerAttributeModifiers.supports(player, Characters.REGISTRY.get(id).initialAttributes())).toList();
    }

    public static List<ResourceLocation> candidates(CharacterEligibility context) {
        var playerAttributes = DefaultAttributes.getSupplier(EntityType.PLAYER);
        return Characters.REGISTRY.keySet().stream()
                .sorted(Comparator.comparing((ResourceLocation id) -> !Characters.EMPTY.equals(id)).thenComparing(id -> id))
                .filter(id -> {
                    if (Characters.EMPTY.equals(id)) return true;
                    var definition = Characters.REGISTRY.get(id);
                    return definition.initialAttributes().stream().allMatch(entry -> playerAttributes.hasAttribute(entry.attribute()))
                            && eligible(context, definition);
                }).toList();
    }

    private static void restoreAttributes(PlayerAttributesLoadedEvent event) {
        if (Maofei.owner(event.source())) Maofei.lockPowers(event.player());
        Characters.selected(event.source()).ifPresent(character ->
                PlayerAttributeModifiers.apply(event.player(), MODIFIERS, character.initialAttributes()));
    }

    private static void refresh(Player entity, boolean login) {
        if (!(entity instanceof ServerPlayer player)) return;
        var selected = selectedId(player);
        if (selected.isPresent()) {
            var character = Characters.REGISTRY.get(selected.get());
            if (character != null) PlayerAttributeModifiers.apply(player, MODIFIERS, character.initialAttributes());
            else if (login) player.sendSystemMessage(message("missing", selected.get().toString()));
            IceCounters.refresh(player);
            if (Characters.MAOFEI.equals(selected.get())) Maofei.restore(player);
            if (Characters.LANMAO.equals(selected.get())) Lanmao.restore(player);
            if (Characters.STARIVER.equals(selected.get())) StariverPassives.restore(player);
            if (login && Characters.BINGTANG.equals(selected.get())) Ampoule.migrate(player);
            if (login && character != null && Characters.FUN.equals(selected.get())) issueEclipse(player, character);
            player.removeData(GATE);
            sendFinished(player);
        } else if (!state(player).dismissed()) {
            updateChoices(player, available(player), false);
        } else TraceService.refresh(player);
    }

    private static void updateChoices(ServerPlayer player, List<ResourceLocation> choices, boolean rejected) {
        if (!supportsSelection(player)) return;
        boolean opening = !locked(player);
        Gate gate = new Gate(UUID.randomUUID(), choices, player.position());
        player.setData(GATE, gate);
        if (opening) {
            SpellCaster.cancel(player);
            player.stopUsingItem();
            player.stopRiding();
            player.closeContainer();
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
        }
        PacketDistributor.sendToPlayer(player, new CharacterPackets.Choices(gate.session(), choices, rejected));
    }

    private static boolean supportsSelection(ServerPlayer player) {
        var connection = player.connection.getConnection();
        return NetworkRegistry.hasChannel(connection, ConnectionProtocol.PLAY, CharacterPackets.Choices.TYPE.id())
                && NetworkRegistry.hasChannel(connection, ConnectionProtocol.PLAY, CharacterPackets.Commit.TYPE.id());
    }

    private static void sendFinished(ServerPlayer player) {
        TraceService.refresh(player);
        if (NetworkRegistry.hasChannel(player.connection.getConnection(), ConnectionProtocol.PLAY, CharacterPackets.Finished.TYPE.id())) {
            PacketDistributor.sendToPlayer(player, new CharacterPackets.Finished(selectedId(player)));
        }
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Gate gate = player.getExistingDataOrNull(GATE);
        if (gate == null) return;
        if (player.isPassenger()) player.stopRiding();
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        if (player.position().distanceToSqr(gate.anchor()) > 1.0e-6)
            player.connection.teleport(gate.anchor().x, gate.anchor().y, gate.anchor().z, player.getYRot(), player.getXRot());
        if (player.tickCount % 20 != 0) return;
        List<ResourceLocation> choices = available(player);
        if (!choices.equals(gate.candidates())) updateChoices(player, choices, false);
    }

    private static void protect(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && locked(player)) event.setCanceled(true);
    }

    private static void preventPickup(ItemEntityPickupEvent.Pre event) {
        if (locked(event.getPlayer())) event.setCanPickup(TriState.FALSE);
    }

    private static void clearCharacter(ServerPlayer player, boolean reset, boolean dismiss) {
        com.xxttcrystal.cube_tale_dimensional_rescue.medical.Strategies.leave(player);
        com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceSkills.leave(player);
        TraceService.clearActive(player);
        State previous = state(player);
        if (previous.id().filter(BlackDragonBoss.ID::equals).isPresent()) BlackDragonBoss.leave(player);
        if (previous.id().filter(Characters.ICE::equals).isPresent()) IcePassives.leave(player);
        if (previous.id().filter(Characters.WHITE_MAGE::equals).isPresent()) com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage.leave(player);
        if (Maofei.owner(player)) Maofei.leave(player);
        if (One36.owner(player)) One36.leave(player);
        if (Lanmao.owner(player)) Lanmao.leave(player);
        if (Fun10156.owner(player)) Fun10156.leave(player);
        if (previous.id().filter(Characters.STARIVER::equals).isPresent()) StariverPassives.leave(player);
        Characters.selected(player).ifPresent(definition -> PlayerAttributeModifiers.remove(player, MODIFIERS,
                definition.initialAttributes()));
        player.setData(STATE, new State(Optional.empty(), !reset && previous.initialized(), dismiss));
        if (previous.id().filter(Characters.ICE::equals).isPresent()) IceCounters.refresh(player);
        if (reset) {
            player.removeData(DRAGON_EQUIPPED);
            player.removeData(ECLIPSE_ISSUED);
        }
        player.removeData(GATE);
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
        Mana.set(player, Mana.get(player));
    }

    public static int setCharacter(ServerPlayer player, ResourceLocation id, boolean force)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return setCharacter(player, id, force, false);
    }

    public static void summonBlackDragon(ServerPlayer player) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        setCharacter(player, BlackDragonBoss.ID, true, true);
    }

    private static int setCharacter(ServerPlayer player, ResourceLocation id, boolean force, boolean transformer)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var definition = Characters.REGISTRY.get(id);
        if (com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth.busy(player) || definition == null || !PlayerAttributeModifiers.supports(player, definition.initialAttributes())
                || !force && !available(player).contains(id)) {
            throw new SimpleCommandExceptionType(message("invalid", id.toString())).create();
        }
        if (!selectedId(player).filter(id::equals).isPresent()) {
            clearCharacter(player, false, false);
            applyChoice(player, id, transformer);
        } else if (force && BlackDragonBoss.ID.equals(id)) {
            player.setHealth(player.getMaxHealth());
            if (transformer) {
                equipSummonedDragon(player, definition);
                player.setData(DRAGON_EQUIPPED, true);
            }
        }
        sendFinished(player);
        return 1;
    }

    private static int resetGui(ServerPlayer player, boolean reset) {
        if (com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth.busy(player)) return 0;
        if (!supportsSelection(player)) return 0;
        clearCharacter(player, reset, false);
        refresh(player, true);
        return 1;
    }

    private static void commands(RegisterCommandsEvent event) {
        var dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("character").requires(source -> source.hasPermission(2))
                .then(TraceService.command())
                .then(Commands.literal("reset").then(Commands.literal("gui")
                        .executes(context -> resetGui(context.getSource().getPlayerOrException(), false))
                        .then(Commands.argument("resetData", BoolArgumentType.bool()).executes(context ->
                                resetGui(context.getSource().getPlayerOrException(), BoolArgumentType.getBool(context, "resetData"))))))
                .then(Commands.literal("set").then(Commands.argument("profession", ResourceLocationArgument.id())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(Characters.REGISTRY.keySet(), builder))
                        .executes(context -> setCharacter(context.getSource().getPlayerOrException(),
                                ResourceLocationArgument.getId(context, "profession"), false))
                        .then(Commands.literal("soft").executes(context -> setCharacter(context.getSource().getPlayerOrException(),
                                ResourceLocationArgument.getId(context, "profession"), false)))
                        .then(Commands.literal("force").executes(context -> setCharacter(context.getSource().getPlayerOrException(),
                                ResourceLocationArgument.getId(context, "profession"), true)))))
                .then(Commands.literal("remove").executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    clearCharacter(player, false, true);
                    sendFinished(player);
                    return 1;
                })));
        dispatcher.register(Commands.literal("form").requires(source -> source.hasPermission(2))
                .then(Commands.literal("set").then(Commands.argument("form", ResourceLocationArgument.id())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(PlayerForms.REGISTRY.keySet(), builder))
                        .executes(context -> {
                            var id = ResourceLocationArgument.getId(context, "form");
                            if (!PlayerForms.set(context.getSource().getPlayerOrException(), id)) {
                                throw new SimpleCommandExceptionType(message("invalid_form", id.toString())).create();
                            }
                            return 1;
                        })))
                .then(Commands.literal("remove").executes(context -> {
                    PlayerForms.clear(context.getSource().getPlayerOrException());
                    return 1;
                })));
        event.getDispatcher().register(Commands.literal("dimensionalrescue").requires(source -> source.hasPermission(2))
                .then(Commands.literal("newbattle").then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth.nextBattle(EntityArgument.getPlayer(ctx,"player")))))
                .then(Commands.literal("character")
                        .then(Commands.literal("get").then(Commands.argument("player", EntityArgument.player()).executes(context -> {
                            ServerPlayer player = EntityArgument.getPlayer(context, "player");
                            context.getSource().sendSuccess(() -> selectedId(player)
                                    .map(id -> message("query", player.getDisplayName(), id.toString()))
                                    .orElseGet(() -> message("unselected", player.getDisplayName())), false);
                            return 1;
                        })))
                        .then(Commands.literal("reset").then(Commands.argument("player", EntityArgument.player()).executes(context -> {
                            ServerPlayer player = EntityArgument.getPlayer(context, "player");
                            resetGui(player, false);
                            context.getSource().sendSuccess(() -> message("reset", player.getDisplayName()), true);
                            return 1;
                        })))));
    }

    private static Component message(String key, Object... args) {
        return Component.translatable("character.cube_tale_dimensional_rescue." + key, args);
    }

    record State(Optional<ResourceLocation> id, boolean initialized, boolean dismissed, UUID revision) {
        State(Optional<ResourceLocation> id, boolean initialized, boolean dismissed) {
            this(id, initialized, dismissed, UUID.randomUUID());
        }
    }
    private record Gate(UUID session, List<ResourceLocation> candidates, Vec3 anchor) {}
}
