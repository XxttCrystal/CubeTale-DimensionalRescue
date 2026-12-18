package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.*;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.feature.SpikeFeature;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

@EventBusSubscriber(modid=CharacterSmokeFixtures.MOD_ID,value=Dist.CLIENT)
public final class SkySmoke {
    private static int stage;
    private static String world;
    private static final String[] PHOTOS={"ice","fire","strange","fire-night","strange-night","ice-night","fire-sun","strange-sun","ice-sun","ice-pines","fire-pines"};
    private static int frame, shot;
    private static long entering, loading;
    private static int preview;
    private static long nextFrame;
    private static final int[] MOMENTS={60,210,385,535,720,970,1360};
    private static String structureReport;
    private static long start, until;
    private static CompletableFuture<String> result;
    private static void require(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    @SubscribeEvent public static void run(RenderFrameEvent.Post event) throws Exception {
        if (!Boolean.getBoolean("cubetale.skySmoke") || stage<0) return;
        var mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (start==0) start=now;
        require(now-start<220000,"Sky timeout "+stage+" screen="+mc.screen);
        if (mc.getOverlay()!=null) return;
        if (mc.screen!=null && mc.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen")) {
            mc.options.onboardAccessibility=false; mc.setScreen(new TitleScreen()); return;
        }
        if (now>=nextFrame && (mc.screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen && stage<4
                || stage==3 && mc.player!=null && mc.level!=null && mc.screen==null)) {
            try (var shot=Screenshot.takeScreenshot(mc.getMainRenderTarget());
                    var small=new com.mojang.blaze3d.platform.NativeImage(640,640*shot.getHeight()/shot.getWidth(),false)) {
                shot.resizeSubRectTo(0,0,shot.getWidth(),shot.getHeight(),small);
                small.writeToFile(mc.gameDirectory.toPath().resolve(String.format(java.util.Locale.ROOT,"shatter-%03d.png",preview++)));
            }
            nextFrame=now+48;
        }
        if (mc.screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen && stage<4) {
            if (loading==0) loading=now;
            if (now-loading>550 && shot==0) { photo(mc,"cracks"); shot++; }
            if (mc.getProgressListener().getProgress()>=80 && shot<2) { photo(mc,"cracks-full"); shot=2; }
        }
        if (stage==0 && mc.screen instanceof TitleScreen) {
            stage++;
            mc.options.renderDistance().set(13);
            mc.options.simulationDistance().set(5);
            mc.options.pauseOnLostFocus=false;
            mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.FANCY);
            CreateWorldScreen.openFresh(mc,mc.screen);
        } else if (stage==1 && mc.screen instanceof CreateWorldScreen screen) {
            var ui = screen.getUiState();
            require(ui.getSettings().selectedDimensions().overworld() instanceof SkyGenerator,"Wrong default");
            require(ui.getWorldType().preset().is(SkyWorld.PRESET),"Wrong preset");
            System.out.println("SKY DEFAULT "+ui.getName());
            String id = world = "sky-smoke-"+now;
            stage++;
            mc.createWorldOpenFlows().createFreshLevel(id,
                new LevelSettings(id,GameType.CREATIVE,false,Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
                new WorldOptions(4217,true,false),
                a->a.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(SkyWorld.PRESET).value().createWorldDimensions(),new TitleScreen());
        } else if (stage==2 && mc.screen!=null && mc.screen.getClass().getSimpleName().equals("CharacterSelectionScreen")) {
            mc.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow().setValue("Stariver");
            mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(b->b.getMessage().getContents() instanceof TranslatableContents k && k.getKey().endsWith(".confirm"))
                    .findFirst().orElseThrow().onPress();
            stage++;
        } else if (stage==3 && mc.player!=null && mc.level!=null && mc.screen==null) {
            var server=mc.getSingleplayerServer();
            if (entering==0) { entering=now; shot=0; }
            if (shot<MOMENTS.length) {
                if (now-entering>=MOMENTS[shot]) photo(mc,"fall-"+(shot++));
                return;
            }
            if (now-entering<3000 || preview<47) return;
            System.out.println("SKY PREVIEW "+preview);
            mc.options.hideGui=true;
            result=server.submit(()->check(server.overworld()));
            stage++;
        } else if (stage==4 && result.isDone()) {
            System.out.println("SKY CHECK "+result.join());
            stage++; until=now+9500;
        } else if (stage==5 && now>until) {
            photo(mc,"home");
            var server=mc.getSingleplayerServer();
            result=server.submit(()->{
                var level=server.overworld();
                level.players().getFirst().teleportTo(level,0,8,150,180,-8);
                return "underside";
            });
            stage=12;
            until=now+3500;
        } else if (stage==12 && result.isDone() && now>until) {
            result.join();
            photo(mc,"underside");
            var server=mc.getSingleplayerServer();
            result=server.submit(()->outer(server.overworld()));
            stage=5;
            stage++;
        } else if (stage==6 && result.isDone()) {
            System.out.println("SKY OUTER "+result.join());
            stage++; until=now+7000;
        } else if (stage==7 && now>until) {
            photo(mc,"outer");
            var server=mc.getSingleplayerServer();
            result=server.submit(()->structures(server.overworld()));
            stage++;
        } else if (stage==8 && result.isDone()) {
            System.out.println("SKY STRUCTURES "+result.join());
            stage++; until=now+7500;
        } else if (stage==9 && now>until) {
            photo(mc,"village");
            structureReport=result.join();
            stage=13;
        } else if (stage==13) {
            var server=mc.getSingleplayerServer();
            result=server.submit(()->view(server.overworld(),frame));
            stage=14;
        } else if (stage==14 && result.isDone()) {
            System.out.println("SKY VIEW "+result.join());
            stage=15; until=now+5000;
        } else if (stage==15 && now>until) {
            var phase=com.xxttcrystal.cube_tale_dimensional_rescue.client.PhaseSky.phase();
            require(PHOTOS[frame].startsWith(phase.name().toLowerCase(java.util.Locale.ROOT)),"sky phase "+phase);
            System.out.println("SKY CAMERA "+PHOTOS[frame]+" pitch="+mc.player.getXRot()+" time="+mc.level.getDayTime());
            photo(mc,PHOTOS[frame++]);
            if (frame<PHOTOS.length) stage=13;
            else {
                stage=10;
                mc.level.disconnect();
                mc.disconnect(new TitleScreen());
            }
        } else if (stage==10 && mc.level==null && mc.screen instanceof TitleScreen) {
            stage++;
            mc.createWorldOpenFlows().openWorld(world,()->{throw new AssertionError("reopen");});
        } else if (stage==11 && mc.player!=null && mc.level!=null && mc.screen==null) {
            var server=mc.getSingleplayerServer();
            require(SkyWorld.active(server.overworld()) && server.getLevel(Level.NETHER)==null
                    && server.getLevel(Level.END)!=null,"saved dimensions");
            System.out.println("SKY REOPEN OK");
            Files.writeString(mc.gameDirectory.toPath().resolve("sky-report.txt"),"default, pillars, landings, clock, dimensions, reopen, phase blocks, frozen pools, lava, day and night skies, "+structureReport);
            stage=-1;
            mc.stop();
        }
    }

    private static void photo(Minecraft mc,String id) throws Exception {
        try(var shot=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            shot.writeToFile(mc.gameDirectory.toPath().resolve(id+".png"));
        }
    }

    private static String check(ServerLevel level) {
        var server=level.getServer();
        require(SkyWorld.active(level),"generator");
        require(server.getLevel(Level.NETHER)==null && server.getLevel(Level.END)!=null,"dimensions "+server.levelKeys());
        require(Math.abs(level.getDayTimePerTick()-1f/3)<.0001,"time");
        var spawn=level.getSharedSpawnPos();
        require(spawn.getY()==65 && level.getBlockState(spawn.below()).is(Blocks.GRASS_BLOCK),"spawn "+spawn);
        require(level.getBiome(spawn).unwrapKey().orElseThrow().location().getPath().equals("rebirth_plains"),"biome");
        var spikes=SpikeFeature.getSpikesForLevel(level);
        require(spikes.size()==10,"pillars");
        for (var s:spikes) {
            var top=new BlockPos(s.getCenterX(),s.getHeight(),s.getCenterZ());
            require(level.getBlockState(top).is(Blocks.BEDROCK),"cap "+top);
            for (int y=0;y<s.getHeight();y++) require(!level.getBlockState(top.atY(y)).isAir(),"core "+top+" "+y);
        }
        require(level.getCurrentDifficultyAt(spawn).getEffectiveDifficulty()<4,"safe difficulty");
        require(level.getCurrentDifficultyAt(new BlockPos(960,100,0)).getEffectiveDifficulty()==4,"outer difficulty");
        require(SkyWorld.attempts(13000)==3 && SkyWorld.attempts(15000)==4 && SkyWorld.attempts(18000)==5,"night");
        int logs=0, ores=0;
        for (int x=-6;x<=6;x++) for(int z=-6;z<=6;z++) {
            var chunk=level.getChunk(x,z);
            for(var section:chunk.getSections()) {
                if (section.maybeHas(state->state.is(net.minecraft.tags.BlockTags.LOGS))) logs++;
                if (section.maybeHas(state->state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES))) ores++;
            }
        }
        require(logs>0 && ores==0,"home trees and ores");
        System.out.println("SKY HOME trees in "+logs+" sections and zero ore sections");
        var player=level.players().getFirst();
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level,0,165,119,180,39);
        level.setDayTime(3500);
        return "10 caps and shafts, spawn, difficulty, daylight, dimensions OK";
    }

    private static String structures(ServerLevel level) {
        var source=level.getChunkSource();
        var sky=(SkyGenerator)source.getGenerator();
        var map=sky.layout();
        var registry=level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        boolean foundNether=false, foundCrystal=false;
        int sand=0, red=0, frost=0, ice=0, lava=0, magma=0, frozen=0, blue=0, hot=0;
        for (var biome:sky.getBiomeSource().possibleBiomes()) {
            for (var step:sky.getBiomeGenerationSettings(biome).features()) for (var entry:step)
                require(!entry.unwrapKey().orElseThrow().location().getPath().startsWith("monster_room"),"dungeon");
        }
        for (var set:source.getGeneratorState().possibleStructureSets()) {
            for (var entry:set.value().structures()) {
                var name=entry.structure().unwrapKey().orElseThrow().location().getPath();
                require(!name.startsWith("mineshaft") && !name.equals("trial_chambers"),"banned "+name);
            }
        }
        for(int x=-170;x<=170;x+=2) for(int z=-170;z<=170;z+=2) {
            if(!SkyLayout.outer(SkyLayout.phase(x,z))) continue;
            int u=x*16+8, v=z*16+8;
            var col=sky.getBaseColumn(u,v,level,source.randomState());
            int top=sky.getBaseHeight(u,v,Heightmap.Types.OCEAN_FLOOR_WG,level,source.randomState())-1;
            var surface=col.getBlock(top);
            var phase=SkyLayout.phase(x,z);
            if (phase==SkyLayout.Phase.FIRE) {
                require(!map.biome(u,v,map.plan(x,z)).contains("ocean"),"hot ocean");
                if (col.getBlock(top+1).is(Blocks.LAVA)) lava++;
                if (col.getBlock(top-7).is(Blocks.MAGMA_BLOCK)) magma++;
                if (surface.is(PhaseBlocks.FIRE.turf.get())) hot++;
                require(!col.getBlock(top+1).is(Blocks.WATER),"hot water");
            }
            if (phase==SkyLayout.Phase.ICE) {
                if (col.getBlock(top-7).is(Blocks.BLUE_ICE)) blue++;
                if (col.getBlock(top-7).is(PhaseBlocks.ICE.stone.get())) frozen++;
                if (surface.is(Blocks.ICE)) {
                    ice++;
                    do { surface=col.getBlock(--top); } while (surface.is(Blocks.WATER));
                }
            }
            net.minecraft.world.level.block.Block base;
            if (surface.is(PhaseBlocks.FIRE.sand.get())) { red++; base=PhaseBlocks.FIRE.sandstone.get(); }
            else if (surface.is(PhaseBlocks.ICE.sand.get())) { frost++; base=PhaseBlocks.ICE.sandstone.get(); }
            else if (surface.is(Blocks.SAND)) { sand++; base=Blocks.SANDSTONE; }
            else continue;
            for (int y=top-1;y>=level.getMinBuildHeight() && !col.getBlock(y).isAir();y--)
                require(col.getBlock(y).is(base),"sandstone "+u+","+y+","+v);
        }
        System.out.println("SKY SAND "+sand+" RED "+red+" FROST "+frost+" ICE "+ice+" BLUE "+blue+" FROZEN "+frozen+
                " MAGMA "+magma+" LAVA "+lava+" FIRE TURF "+hot);
        require(sand>0 && red>0 && frost>0 && ice>0 && blue>frozen && frozen>0 && magma>0 && lava>0 && hot>0,"phase sample");
        ChunkPos village=null;
        int checked=0;
        for (int r=1;r<380 && (village==null || !foundNether || !foundCrystal);r++) {
            for(int i=-r;i<=r;i++) for(int j=0;j<4;j++) {
                int x=j==0 ? -r : j==1 ? r : i, z=j==2 ? -r : j==3 ? r : i;
                var plan=map.plan(x,z);
                if (!foundCrystal && plan.crystal()!=null) {
                    BlockPos pos=plan.crystal();
                    require(level.getBlockState(pos).isAir(),"crystal core");
                    for(var side:net.minecraft.core.Direction.values()) require(level.getBlockState(pos.relative(side)).is(Blocks.BEDROCK),"crystal");
                    System.out.println("SKY CRYSTAL "+pos);
                    foundCrystal=true;
                }
                boolean town=village==null && new ChunkPos(x,z).equals(plan.village());
                boolean fortress=false;
                if (!foundNether && plan.phase()==SkyLayout.Phase.FIRE) {
                    var set=level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET)
                        .get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("nether_complexes"));
                    fortress=set.placement().isStructureChunk(source.getGeneratorState(),x,z);
                }
                if (!town && !fortress) continue;
                var chunk=source.getChunk(x,z,net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS,true);
                for (var entry:chunk.getAllStarts().entrySet()) {
                    String id=registry.getKey(entry.getKey()).getPath();
                    if (id.equals("fortress") || id.equals("bastion_remnant")) {
                        System.out.println("SKY NETHER "+id+" "+chunk.getPos());
                        foundNether=true;
                    }
                    if (!id.startsWith("village_")) continue;
                    village=chunk.getPos();
                    var box=entry.getValue().getBoundingBox();
                    for (int u=box.minX();u<=box.maxX();u++) for(int v=box.minZ();v<=box.maxZ();v++) {
                        require(sky.getBaseHeight(u,v,Heightmap.Types.WORLD_SURFACE_WG,level,source.randomState())>75,"village hole "+u+","+v);
                        checked++;
                    }
                    System.out.println("SKY VILLAGE "+id+" "+village+" "+box);
                }
            }
        }
        require(village!=null && foundNether && foundCrystal,"structure selection");
        var center=level.getChunk(village.x,village.z);
        var town=center.getAllStarts().entrySet().stream().filter(e->registry.getKey(e.getKey()).getPath().startsWith("village_"))
                .findFirst().orElseThrow().getValue().getBoundingBox();
        int solid=0;
        for(int x=town.minX();x<=town.maxX();x++) for(int z=town.minZ();z<=town.maxZ();z++) {
            // Probe after decoration as well. A column must contain a real foundation under the village.
            var pos=new BlockPos(x,90,z);
            boolean ground=false;
            for(int y=90;y>=63 && !ground;y--) ground=level.getBlockState(pos.atY(y)).isSolidRender(level,pos.atY(y));
            if (ground) solid++;
        }
        require(solid==checked,"incomplete village "+solid+"/"+checked);
        System.out.println("SKY SOLID "+solid+" after decoration");
        level.players().getFirst().teleportTo(level,village.getMiddleBlockX(),187,village.getMiddleBlockZ()+80,180,47);
        return "village footprint "+checked+" columns, nether structure, crystal passed";
    }

    private static String view(ServerLevel level,int frame) {
        String id=PHOTOS[frame];
        boolean night=id.contains("night");
        boolean skyward=night || id.endsWith("sun");
        if (id.endsWith("pines")) return forest(level,id.startsWith("ice"));
        int x=id.startsWith("strange") ? -950 : 8;
        int z=id.startsWith("fire") ? 952 : id.startsWith("ice") ? -952 : 8;
        level.setDayTime(night ? 18000 : 6000);
        level.setWeatherParameters(6000,0,false,false);
        level.players().getFirst().teleportTo(level,x,skyward ? 200 : z>50 ? 124 : 144,z,skyward ? 0 : z>50 ? 0 : 180,skyward ? -90 : 23);
        return id;
    }

    private static String forest(ServerLevel level,boolean cold) {
        var source=level.getChunkSource();
        var sky=(SkyGenerator)source.getGenerator();
        var palette=cold ? PhaseBlocks.ICE : PhaseBlocks.FIRE;
        for (int cz=58;cz<=68;cz++) for (int cx=-17;cx<=17;cx++) {
            int x=cx*16+8,z=(cold ? -cz : cz)*16+8;
            var col=sky.getBaseColumn(x,z,level,source.randomState());
            int top=sky.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,level,source.randomState())-1;
            if (!col.getBlock(top).is(palette.turf.get())) continue;
            var chunk=level.getChunk(x>>4,z>>4);
            boolean leaves=false,logs=false,grass=false;
            for (var section:chunk.getSections()) {
                leaves|=section.maybeHas(s->s.is(palette.leaves.get()));
                logs|=section.maybeHas(s->s.is(palette.log.get()));
                grass|=section.maybeHas(s->s.is(palette.grass.get()));
            }
            if (logs && leaves && grass) {
                level.players().getFirst().teleportTo(level,x+4,top+16,z+21,168,27);
                return "natural "+(cold ? "ice" : "fire")+" logs, leaves, grass at "+x+","+top+","+z;
            }
        }
        throw new AssertionError("no natural trees "+cold);
    }

    private static String outer(ServerLevel level) {
        for (int[] offset:new int[][]{{59,0},{0,59},{-59,0},{0,-59}}) {
            var chunk=level.getChunk(offset[0],offset[1]);
            var pos=chunk.getPos().getMiddleBlockPosition(100);
            int height=level.getHeight(Heightmap.Types.WORLD_SURFACE,pos.getX(),pos.getZ());
            require(height>20,"empty landing "+pos);
            System.out.println("SKY "+pos+" "+level.getBiome(pos).unwrapKey().orElseThrow().location()+" "+height);
        }
        level.players().getFirst().teleportTo(level,962,185,104,180,36);
        return "default, spawn, pillars, clock, four landings and dimensions passed";
    }
}
