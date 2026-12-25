package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.fabric.version.Spellings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.world.ServerWorld;

public final class LevelEntities {
    private LevelEntities() {
    }

    public static List<Object> findAll() {
        List<Object> found = new ArrayList<>();
        ClientWorld level = Spellings.findWorld();
        if (level != null) {
            found.addAll(level.entities);
        }

        IntegratedServer server = Spellings.findServer();
        if (server != null && server.worlds != null) {
            for (ServerWorld one : server.worlds) {
                if (one != null) {
                    found.addAll(one.entities);
                }
            }
        }
        return found;
    }
}
