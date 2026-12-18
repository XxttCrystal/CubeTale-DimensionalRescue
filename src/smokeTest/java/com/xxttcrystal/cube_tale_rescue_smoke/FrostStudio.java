package com.xxttcrystal.cube_tale_rescue_smoke;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

/** Opt-in visual review only. Runs exclusively in IceSmokeClient's disposable flat world. */
final class FrostStudio {
    static final boolean ENABLED = Boolean.getBoolean("cubetale.iceCapture");
    private final ArrayDeque<CompletableFuture<Void>> writes = new ArrayDeque<>();
    private Path output;
    private long lastTick = -1;
    private int count;

    void capture(Minecraft mc, int step) throws IOException {
        if (step < 1 || step > 23 && (step < 90 || step > 93) && step < 100 || mc.level.getGameTime() == lastTick) return;
        lastTick = mc.level.getGameTime();
        if (output == null) output = Files.createTempDirectory(mc.gameDirectory.toPath(),"ice-take-");
        if (writes.size() >= 4) writes.removeFirst().join();
        var path = output.resolve("%04d-%02d.png".formatted(count++,step));
        var image = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        writes.add(CompletableFuture.runAsync(() -> {
            try (image) { image.writeToFile(path); }
            catch (IOException e) { throw new UncheckedIOException(e); }
        }));
    }

    void flush() {
        while (!writes.isEmpty()) writes.removeFirst().join();
    }

    private static void place(ServerLevel level, int x, int y, int z, Block b) {
        var state = b.defaultBlockState();
        if (b instanceof LeavesBlock) state = state.setValue(LeavesBlock.PERSISTENT,true);
        level.setBlock(new BlockPos(x,y-61,z),state,Block.UPDATE_CLIENTS);
    }

    // A quiet central floor for checking contrast against vanilla packed ice, snow and spruce silhouettes.
    static void build(ServerLevel world) {
        world.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,world.getServer());
        world.setDayTime(12880);
        var rng = new Random(5562);
        for (int x=-28;x<=28;x++) for (int z=-26;z<=30;z++) {
            int dx=Math.abs(x), dz=Math.abs(z-2);
            int d=Math.max(Math.max(dx,dz), (dx+dz)*7/10);
            var material = d<=13 ? Blocks.POLISHED_DEEPSLATE : Blocks.SNOW_BLOCK;
            if (d==13 || d==16) material = Blocks.PACKED_ICE;
            if (d==14 || d==15) material = Blocks.DEEPSLATE_BRICKS;
            if (d==15 && Math.min(dx,dz)%6==0 || d<=12 && dx%8==4 && dz%8==4)
                material = Blocks.SEA_LANTERN;
            place(world,x,0,z,material);
            if (d>18 && rng.nextInt(4)==0) place(world,x,1,z,Blocks.SNOW);
        }
        for (int i=0;i<36;i++) {
            double a=i*Math.PI/18;
            int r=19+rng.nextInt(7);
            int x=(int)Math.round(Math.sin(a)*r), z=(int)Math.round(Math.cos(a)*r)+2;
            int height=5+rng.nextInt(6);
            if (i%4==1) {
                for (int j=1;j<=height;j++) {
                    int w=j<height*.56?1:0;
                    for (int u=-w;u<=w;u++) for (int v=-w;v<=w;v++)
                        if (u*u+v*v<2) place(world,x+u,j,z+v,Blocks.PACKED_ICE);
                }
            } else {
                for (int j=1;j<=height;j++) {
                    if (j>1) {
                        int w=Math.min(1+(height-j)%2,height+1-j);
                        for (int u=-w;u<=w;u++) for (int v=-w;v<=w;v++) {
                            if (Math.abs(u)+Math.abs(v)>w+1) continue;
                            place(world,x+u,j,z+v,Blocks.SPRUCE_LEAVES);
                            if (w==2 || j==height) place(world,x+u,j+1,z+v,Blocks.SNOW);
                        }
                    }
                    place(world,x,j,z,Blocks.SPRUCE_LOG);
                }
                place(world,x,height+1,z,Blocks.SPRUCE_LEAVES);
                place(world,x,height+2,z,Blocks.SNOW);
            }
        }
    }
}
