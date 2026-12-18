package com.xxttcrystal.cube_tale_rescue_smoke;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = CharacterSmokeFixtures.MOD_ID, value = Dist.CLIENT)
public final class BeaconStudioClient {
    private static final String[] SHOTS = {"first-light", "beacon-gate", "approach"};
    private static final int DECK = 166;
    private static int stage, wait, camera;
    private static Path output;
    private static long deadline;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws Exception {
        if (!Boolean.getBoolean("cubetale.beaconStudio") || stage < 0) return;
        var client = Minecraft.getInstance();
        if (deadline == 0) deadline = System.currentTimeMillis() + 240000;
        if (System.currentTimeMillis() > deadline) throw new IllegalStateException("Studio timeout: " + stage);
        if (stage == 0) {
            if (client.getOverlay() != null || client.screen == null || !(client.screen instanceof TitleScreen)
                    && !client.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen")) return;
            String name = "Fold-Beacon-" + UUID.randomUUID().toString().substring(0, 8);
            output = client.gameDirectory.toPath().resolve("shoots").resolve(name);
            Files.createDirectories(output);
            client.options.pauseOnLostFocus = false;
            client.options.onboardAccessibility = false;
            client.options.renderDistance().set(8);
            client.options.fov().set(63);
            var rules = new GameRules();
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
            rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
            stage = 1;
            client.createWorldOpenFlows().createFreshLevel(name,
                    new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
                    new WorldOptions(74211, false, false), access -> access.registryOrThrow(Registries.WORLD_PRESET)
                    .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), new TitleScreen());
        } else if (stage == 1) {
            if (client.screen == null || !client.screen.getClass().getSimpleName().equals("CharacterSelectionScreen") || ++wait < 24) return;
            capture(client, "character");
            client.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(button -> button.getMessage().getContents() instanceof TranslatableContents text
                            && text.getKey().equals("character.cube_tale_dimensional_rescue.confirm"))
                    .findFirst().orElseThrow().onPress();
            wait = 0; stage = 2;
        } else if (client.player != null && client.screen == null && client.getOverlay() == null && client.getSingleplayerServer() != null) {
            var server = client.getSingleplayerServer();
            var identity = client.player.getUUID();
            if (stage == 2) {
                client.options.hideGui = true;
                server.submit(() -> {
                    var player = server.getPlayerList().getPlayer(identity);
                    build(player.serverLevel());
                    player.setGameMode(GameType.SPECTATOR);
                    placeCamera(player, 0);
                }).join();
                stage = 3;
            } else if (++wait >= 120) {
                capture(client, SHOTS[camera]);
                if (++camera == SHOTS.length) {
                    Files.writeString(output.resolve("complete.txt"), output.getFileName() + "\nseed=74211\ndeck=166\n");
                    stage = -1; client.stop();
                } else {
                    server.submit(() -> placeCamera(server.getPlayerList().getPlayer(identity), camera)).join(); wait = 0;
                }
            }
        }
    }

    private static void capture(Minecraft client, String name) throws Exception {
        try (var image = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
            image.writeToFile(output.resolve(name + ".png"));
        }
    }

    private static void placeCamera(ServerPlayer player, int index) {
        double[][] points = {{18,180,-38,0,170,7},{8,170,-29,-2,172,12},{-19,169,-29,-6,172,8}};
        var pose = points[index];
        double deltaX = pose[3]-pose[0], deltaZ = pose[5]-pose[2];
        float yaw = (float) Math.toDegrees(Math.atan2(-deltaX,deltaZ));
        float pitch = (float) -Math.toDegrees(Math.atan2(pose[4]-pose[1]-1.62,Math.hypot(deltaX,deltaZ)));
        player.serverLevel().setDayTime(new long[]{22500,12120,11500}[index]);
        player.connection.teleport(pose[0],pose[1],pose[2],yaw,pitch);
    }

    private static void put(ServerLevel level, int east, int up, int south, Block block) {
        level.setBlock(new BlockPos(east,up,south),block.defaultBlockState(),2);
    }

    private static void island(ServerLevel level, int east, int south, int top, int radius) {
        for (int dx=-radius;dx<=radius;dx++) for (int dz=-radius;dz<=radius;dz++) {
            double distance=Math.hypot(dx,dz*.94)/radius;
            double edge=.95+.06*Math.sin(dx*1.7+dz*.6);
            if (distance>edge) continue;
            int depth=2+(int)((1-distance)*radius*.95)+Math.floorMod(dx*13+dz*7,3);
            for(int layer=0;layer<depth;layer++) put(level,east+dx,top-layer,south+dz,
                    layer==0?Blocks.MOSS_BLOCK:layer<=2?Blocks.MOSSY_COBBLESTONE:layer+2<depth?Blocks.TUFF:Blocks.DEEPSLATE);
            if(distance>.65 && Math.floorMod(dx*13+dz*7,17)==0) put(level,east+dx,top+1,south+dz,Blocks.FLOWERING_AZALEA);
        }
    }

    private static void tower(ServerLevel level,int east,int south,int base,int height) {
        for(int row=1;row<=height;row++)for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
            Block block=row==height?Blocks.OXIDIZED_COPPER:row%6==0?Blocks.CUT_COPPER:Blocks.DEEPSLATE_TILES;
            if(dx==0 && dz==-1 && row%6==4) block=Blocks.SEA_LANTERN;
            put(level,east+dx,base+row,south+dz,block);
        }
        put(level,east,base+height+1,south,Blocks.SEA_LANTERN);
        put(level,east,base+height+2,south,Blocks.LIGHTNING_ROD);
    }

    private static void build(ServerLevel level) {
        island(level,-12,13,DECK,16); island(level,4,-27,DECK,10);
        int[][] satellites={{22,33,171,8},{-38,30,175,7},{-26,56,184,11},{36,63,181,12},{3,57,168,6},{-51,10,160,8},{22,-8,160,5}};
        for(var rock:satellites){island(level,rock[0],rock[1],rock[2],rock[3]);tower(level,rock[0],rock[1],rock[2],rock[3]-2);}
        for(int south=-30;south<=12;south++){
            int centre=4-(south+30)*16/42;
            for(int width=-3;width<=3;width++)put(level,centre+width,DECK+1,south,
                    Math.abs(width)==3?Blocks.OXIDIZED_CUT_COPPER:Math.abs(width)==2?Blocks.POLISHED_DEEPSLATE:Blocks.DEEPSLATE_BRICKS);
            if(south%6==0)for(int side:new int[]{-3,3}){
                put(level,centre+side,DECK+2,south,Blocks.DEEPSLATE_BRICK_WALL);
                put(level,centre+side,DECK+3,south,Blocks.SOUL_LANTERN);
            }
        }
        tower(level,-18,13,DECK,15);tower(level,-6,13,DECK,15);
        for(int east=-19;east<=-5;east++)for(int south=12;south<=14;south++){
            put(level,east,DECK+15,south,Blocks.DEEPSLATE_TILES);
            put(level,east,DECK+16,south,east%4==0?Blocks.CUT_COPPER:Blocks.OXIDIZED_COPPER);
        }
        for(int east=-16;east<=-8;east++)for(int up=2;up<=14;up++)put(level,east,DECK+up,13,
                (east+up)%5==0?Blocks.LIGHT_BLUE_STAINED_GLASS:Blocks.CYAN_STAINED_GLASS);
        for(int east=-15;east<=-9;east+=3)put(level,east,DECK+14,12,Blocks.END_ROD);
        for(int east=-20;east<=-4;east++)for(int south=8;south<=16;south++)put(level,east,DECK+1,south,
                south==8||east==-20||east==-4?Blocks.CUT_COPPER:Blocks.POLISHED_DEEPSLATE);
        for(int east:new int[]{-22,-2})tower(level,east,7,DECK,5);
    }
}
