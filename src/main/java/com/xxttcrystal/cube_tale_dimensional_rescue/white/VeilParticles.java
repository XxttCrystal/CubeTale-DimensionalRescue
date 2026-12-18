package com.xxttcrystal.cube_tale_dimensional_rescue.white;

import net.minecraft.world.entity.player.Player;

/** Carry the actual emitting player across vanilla particle calls, which otherwise
 * only receive coordinates. Never infer ownership by proximity. */
public final class VeilParticles {
    private static final ThreadLocal<Player> SOURCE=new ThreadLocal<>();
    private VeilParticles() {}

    public static Player source() { return SOURCE.get(); }

    public static void from(Player player,Runnable emit) {
        Player previous=SOURCE.get();
        if(previous==player) { emit.run(); return; }
        SOURCE.set(player);
        try { emit.run(); }
        finally {
            if(previous==null) SOURCE.remove();
            else SOURCE.set(previous);
        }
    }
}
