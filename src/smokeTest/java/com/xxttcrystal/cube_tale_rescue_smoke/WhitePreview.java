package com.xxttcrystal.cube_tale_rescue_smoke;

import java.io.IOException;
import net.minecraft.client.Minecraft;

/** White Mage review footage, opt in with -PwhiteCapture=true. Only the game render target is read. */
final class WhitePreview {
    static final boolean ENABLED = Boolean.getBoolean("cubetale.whiteCapture");
    private final FrostStudio frames = new FrostStudio();
    private int view = -1;

    void frame(Minecraft mc, int age) throws IOException {
        int next = age < 1241 ? 0 : age < 1301 ? 1 : age < 1318 ? 2 :
                age < 1435 ? 3 : age < 1481 ? 4 : 5;
        mc.options.hideGui = next != 1;
        if (view != next) {
            switch (next) {
                case 0 -> IceActiveSmoke.camera(mc, 3.9, 2.35, -7.7, .1, 1.4, -3);
                case 1 -> mc.setCameraEntity(mc.player);
                case 2 -> IceActiveSmoke.camera(mc, 12.5, 2.3, 1.8, 0, 1.55, 2.6);
                case 3 -> IceActiveSmoke.camera(mc, 10.5, 4.6, -3, 0, 2.8, 3.6);
                case 4 -> IceActiveSmoke.camera(mc, 3, 2.2, 3.9, 0, 1.15, 0);
                case 5 -> IceActiveSmoke.camera(mc, 11.4, 9.5, -7.2, 1, .8, 1);
            }
            view = next;
        }
        if (age >= 1195 && age <= 1558) frames.capture(mc, age);
    }

    void flush() { frames.flush(); }
}
