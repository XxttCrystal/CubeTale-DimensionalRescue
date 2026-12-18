package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "cube_tale_rescue_smoke")
public final class CharacterAdmissionSmokeServer {
    private static int logins;
    private static int watched;
    private static int sent;
    private static boolean selectedOnLogin = true;

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (Boolean.getBoolean("cubetale.admissionSmokeServer")) {
            logins++;
            selectedOnLogin &= Characters.selectedId(event.getEntity()).filter(Characters.EMPTY::equals).isPresent();
        }
    }

    @SubscribeEvent public static void watched(ChunkWatchEvent.Watch event) {
        if (Boolean.getBoolean("cubetale.admissionSmokeServer")) watched++;
    }

    @SubscribeEvent public static void sent(ChunkWatchEvent.Sent event) {
        if (Boolean.getBoolean("cubetale.admissionSmokeServer")) sent++;
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) throws IOException {
        if (!Boolean.getBoolean("cubetale.admissionSmokeServer") || event.getServer().getTickCount() % 5 != 0) return;
        String state = event.getServer().getPlayerList().getPlayerCount() + " " + logins + " " + watched + " " + sent;
        Path temporary = Path.of("admission-state.tmp");
        Files.writeString(temporary, state);
        Files.move(temporary, Path.of("admission-state.txt"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        if (Files.exists(Path.of("admission-done.txt")) || event.getServer().getTickCount() >= 4800) {
            boolean passed = logins == 2 && selectedOnLogin && watched > 0 && sent > 0;
            Files.writeString(Path.of("admission-server-report.txt"), (passed ? "passed" : "failed")
                    + "\nplayers logins watched sent: " + state + "\nEmpty selected at each login: " + selectedOnLogin + "\n");
            event.getServer().halt(false);
        }
    }
}
