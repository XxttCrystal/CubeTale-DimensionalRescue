package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.BlackDragonTransformer;
import com.xxttcrystal.cube_tale_dimensional_rescue.mixin.EndDragonFightAccess;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.SpikeFeature;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID)
public final class DragonEntrance {
    public static final int STEP = 8, ENTRANCE_TICKS = 88;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("rescue_dragon_entrance", Comparator.comparingLong(ChunkPos::toLong), 600);
    private static final Map<ServerLevel, Ritual> ACTIVE = new HashMap<>();
    private DragonEntrance() {}

    public static void begin(ServerPlayer holder, ServerPlayer target) {
        ServerLevel level = target.serverLevel();
        if (level.dimension() != Level.END || level.getDragonFight() == null) return;
        if (ACTIVE.containsKey(level) || vanillaRitual(level)) {
            holder.displayClientMessage(BlackDragonTransformer.message("entrance_busy"), true);
            return;
        }
        var tops = SpikeFeature.getSpikesForLevel(level).stream().map(spike -> new BlockPos(spike.getCenterX(), spike.getHeight() + 1, spike.getCenterZ())).toList();
        if (tops.isEmpty()) return;
        var ritual = new Ritual(level, target.getUUID(), holder.getUUID(), tops);
        ACTIVE.put(level, ritual);
        ritual.chunks.forEach(chunk -> level.getChunkSource().addRegionTicket(TICKET, chunk, 2, chunk));
    }

    private static final class Ritual {
        final List<BlockPos> tops;
        final List<ChunkPos> chunks;
        final UUID target, holder;
        final long requested;
        long start = -1;
        BlockPos center;
        int restored;
        boolean playing;

        Ritual(ServerLevel level, UUID target, UUID holder, List<BlockPos> tops) {
            this.target = target; this.holder = holder; this.tops = tops; requested = level.getGameTime();
            chunks = java.util.stream.Stream.concat(tops.stream().map(ChunkPos::new), java.util.stream.Stream.of(new ChunkPos(0, 0))).distinct().toList();
        }

        boolean advance(ServerLevel level) {
            if (vanillaRitual(level)) return false;
            var boss = level.getPlayerByUUID(target);
            if (boss == null || !boss.isAlive() || !CharacterSelection.selectedId(boss).filter(BlackDragonBoss.ID::equals).isPresent()) return false;
            long now = level.getGameTime();
            if (start < 0) {
                if (now - requested > 400) return false;
                if (chunks.stream().anyMatch(chunk -> !level.areEntitiesLoaded(chunk.toLong()))) return true;
                var portal = level.getDragonFight().saveData().exitPortalLocation();
                center = portal.map(BlockPos::above).orElseGet(() -> level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.ZERO));
                start = now;
                send(level, DragonEntrancePayload.RESTORE);
            }
            long age = now - start;
            if (playing) return age < ENTRANCE_TICKS;
            if (restored < tops.size() && age >= (restored + 1) * STEP) {
                if (!restore(level, tops.get(restored))) return false;
                restored++;
            }
            if (restored == tops.size() && age >= (tops.size() + 1) * STEP) {
                for (var top : tops) if (!restore(level, top)) return false;
                playing = true; start = now; send(level, DragonEntrancePayload.ENTRANCE);
            }
            return true;
        }

        void send(ServerLevel level, int phase) {
            PacketDistributor.sendToPlayersInDimension(level, packet(phase));
        }

        DragonEntrancePayload packet(int phase) { return new DragonEntrancePayload(target, center, tops, start, phase); }
    }

    private static boolean vanillaRitual(ServerLevel level) { return ((EndDragonFightAccess)level.getDragonFight()).rescue$respawnStage() != null; }

    private static boolean restore(ServerLevel level, BlockPos top) {
        if (!level.areEntitiesLoaded(new ChunkPos(top).toLong())) return false;
        if (!level.getEntitiesOfClass(EndCrystal.class, new AABB(top), crystal -> crystal.isAlive() && crystal.blockPosition().equals(top)).isEmpty()) return true;
        var crystal = EntityType.END_CRYSTAL.create(level);
        if (crystal == null) return false;
        crystal.moveTo(top.getX() + .5, top.getY(), top.getZ() + .5, level.random.nextFloat() * 360, 0);
        if (!level.addFreshEntity(crystal)) return false;
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, crystal.getX(), crystal.getY() + 1, crystal.getZ(), 32, .75, 1, .75, .08);
        return true;
    }

    @SubscribeEvent static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var ritual = ACTIVE.get(level);
        if (ritual == null || ritual.advance(level)) return;
        ACTIVE.remove(level);
        ritual.chunks.forEach(chunk -> level.getChunkSource().removeRegionTicket(TICKET, chunk, 2, chunk));
        if (ritual.center != null) ritual.send(level, DragonEntrancePayload.STOP);
        if (!ritual.playing) {
            var holder = level.getServer().getPlayerList().getPlayer(ritual.holder);
            if (holder != null) holder.displayClientMessage(BlackDragonTransformer.message("entrance_cancelled"), true);
        }
    }

    @SubscribeEvent static void stopped(ServerStoppedEvent event) { ACTIVE.keySet().removeIf(level -> level.getServer() == event.getServer()); }

    @SubscribeEvent static void entered(PlayerEvent.PlayerChangedDimensionEvent event) { syncViewer(event); }
    @SubscribeEvent static void joined(PlayerEvent.PlayerLoggedInEvent event) { syncViewer(event); }

    private static void syncViewer(PlayerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer viewer)) return;
        var ritual = ACTIVE.get(viewer.serverLevel());
        if (ritual != null && ritual.start >= 0) PacketDistributor.sendToPlayer(viewer,
                ritual.packet(ritual.playing ? DragonEntrancePayload.ENTRANCE : DragonEntrancePayload.RESTORE));
    }
}
