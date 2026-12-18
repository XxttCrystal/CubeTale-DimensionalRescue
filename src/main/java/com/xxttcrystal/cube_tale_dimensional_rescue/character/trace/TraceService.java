package com.xxttcrystal.cube_tale_dimensional_rescue.character.trace;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.logging.LogUtils;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TracePackets.Snapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers;
import com.xxttcrystal.cube_tale_magic_lib.api.player.PlayerGameplayPayloadEvent;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class TraceService {
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(
            NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final Supplier<AttachmentType<TraceProgress>> PROGRESS = TYPES.register("trace_progress",
            () -> AttachmentType.builder(() -> TraceProgress.EMPTY).serialize(TraceProgress.CODEC).copyOnDeath().build());
    // The last applied tree doubles as the screen revision. It must never be persisted or copied to another entity.
    private static final Supplier<AttachmentType<Snapshot>> ACTIVE = TYPES.register("trace_active",
            () -> AttachmentType.<Snapshot>builder(() -> { throw new IllegalStateException("No active trace snapshot"); }).build());

    private TraceService() {}

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener(TracePackets::register);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new TraceDefinitions()));
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> {
            if (e.getPlayer() == null) e.getRelevantPlayers().forEach(TraceService::refresh);
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> TraceDefinitions.clear());
    }

    private static TraceProgress progress(ServerPlayer player) {
        var data = player.getExistingDataOrNull(PROGRESS);
        return data == null ? TraceProgress.EMPTY : data;
    }

    public static int balance(ServerPlayer player) { return progress(player).balance(); }

    /** Server main thread. Future rewards and the admin command share the same overflow check. */
    public static boolean give(ServerPlayer player, int amount) {
        if (amount <= 0 || amount > Integer.MAX_VALUE - balance(player)) return false;
        return set(player, balance(player) + amount);
    }

    public static boolean set(ServerPlayer player, int amount) {
        if (amount < 0) return false;
        player.setData(PROGRESS, new TraceProgress(amount, progress(player).characters()));
        refresh(player);
        return true;
    }

    private static ResourceLocation source(ResourceLocation role, String id) {
        return DimensionalRescue.id("trace/" + role.getNamespace() + "/" + role.getPath() + "/" + id);
    }

    private static boolean unchanged(Snapshot before, Snapshot after, String id) {
        return before != null && after != null && before.role().equals(after.role())
                && before.paid().containsKey(id) && after.paid().containsKey(id)
                && before.tree().node(id).effect() == after.tree().node(id).effect();
    }

    private static void reconcile(ServerPlayer player, Snapshot next) {
        var previous = player.getExistingDataOrNull(ACTIVE);
        if (previous != null) {
            for (String id : previous.paid().keySet()) {
                if (!unchanged(previous, next, id))
                    PlayerAttributeModifiers.remove(player, source(previous.role(), id), previous.tree().node(id).effect().entries());
            }
        }
        if (next == null) {
            player.removeData(ACTIVE);
            return;
        }
        for (String id : next.paid().keySet()) {
            if (!unchanged(previous, next, id))
                PlayerAttributeModifiers.apply(player, source(next.role(), id), next.tree().node(id).effect().entries());
        }
        player.setData(ACTIVE, next);
    }

    public static void clearActive(ServerPlayer player) { reconcile(player, null); }

    /** Restore effects on entry, respawn, dimension change or data reload, and invalidate old clicks. */
    public static void refresh(ServerPlayer player) {
        var role = Characters.selectedId(player).orElse(Characters.EMPTY);
        var tree = TraceDefinitions.get(role);
        var wallet = progress(player);
        var paid = wallet.paid(role);
        boolean conflict = !tree.valid(paid.keySet());
        if (conflict) {
            LogUtils.getLogger().warn("Incompatible trace history for {} on {}. Keeping saved purchases.", player.getUUID(), role);
            paid = Map.of();
        }
        var snapshot = new Snapshot(role, UUID.randomUUID(), wallet.balance(), tree, paid, conflict);
        reconcile(player, snapshot);
        send(player, snapshot);
    }

    private static void send(ServerPlayer player, Snapshot snapshot) {
        if (NetworkRegistry.hasChannel(player.connection.getConnection(), ConnectionProtocol.PLAY, Snapshot.TYPE.id()))
            PacketDistributor.sendToPlayer(player, snapshot);
    }

    static void change(ServerPlayer player, TracePackets.Change request) {
        if (!PlayerGameplayPayloadEvent.allows(player, request) || CharacterSelection.locked(player)) return;
        var current = player.getExistingDataOrNull(ACTIVE);
        if (current == null) { refresh(player); return; }
        var node = current.tree().node(request.node());
        String reason;
        if (!player.isAlive() || !request.revision().equals(current.revision()) || !current.role().equals(request.role())
                || !Characters.selectedId(player).filter(request.role()::equals).isPresent()
                || current.tree() != TraceDefinitions.get(request.role())) reason = "stale";
        else if (current.conflict()) reason = "conflict";
        else if (node != null && !PlayerAttributeModifiers.supports(player, node.effect().entries())) reason = "unsupported";
        else reason = current.tree().rejection(node, current.paid(), current.balance(), request.refund());

        if (!reason.isEmpty()) {
            player.sendSystemMessage(text(reason));
            send(player, current);
            return;
        }
        player.setData(PROGRESS, progress(player).transact(request.role(), node, request.refund()));
        refresh(player);
    }

    public static Component text(String key, Object... args) {
        return Component.translatable("trace." + DimensionalRescue.MOD_ID + "." + key, args);
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("foot").then(operation(true)).then(operation(false));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> operation(boolean add) {
        return Commands.literal(add ? "give" : "set").then(Commands.argument("targets", EntityArgument.players())
                .then(Commands.argument("amount", IntegerArgumentType.integer(add ? 1 : 0)).executes(ctx -> {
                    int amount = IntegerArgumentType.getInteger(ctx, "amount");
                    int changed = 0;
                    for (var target : EntityArgument.getPlayers(ctx, "targets")) {
                        if (add ? give(target, amount) : set(target, amount)) {
                            changed++;
                            ctx.getSource().sendSuccess(() -> text("balance", target.getDisplayName(), balance(target)), true);
                        } else ctx.getSource().sendFailure(text("failed", target.getDisplayName(), text("overflow")));
                    }
                    return changed;
                })));
    }
}
