package dev.moon.hotwire.fabric;

import dev.moon.hotwire.engine.HotwireEngine;
import dev.moon.hotwire.engine.WorldContentRecord;
import dev.moon.hotwire.fabric.registration.WorldContent;
import dev.moon.hotwire.fabric.version.Saves;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class WorldContentNotes {
    private static final Logger LOGGER = LoggerFactory.getLogger(WorldContentNotes.class);
    private static final Set<String> GAME_ITSELF = Set.of("minecraft", "java", "fabricloader");
    private WorldContentNotes() {
    }

    public static void noteAtStart(MinecraftServer server, @Nullable HotwireEngine engine) {
        if (server.isDedicated()) {
            return;
        }
        List<String> on = new ArrayList<>();
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            String id = mod.getMetadata().getId();

            if ((engine == null || engine.isOn(id)) && !GAME_ITSELF.contains(id)) {
                on.add(id);
            }
        }
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        List<WorldContentRecord.Entry> content = new ArrayList<>();
        Set<String> noted = WorldContent.findNoted(on);

        noted.forEach(id -> content.add(new WorldContentRecord.Entry(id, findNameOf(id), findVersionOf(id), today)));
        FabricLoader loader = FabricLoader.getInstance();
        try {
            Path world = Saves.findFolder().resolve(server.getWorldSaveName()).toAbsolutePath().normalize();
            WorldContentRecord.note(world, content, openHistory(String.valueOf(world.getFileName())),
                    id -> loader.isModLoaded(id) ? (engine != null && !engine.isOn(id) ? "turned off in Hotwire"
                            : "on, but its content is no longer in the game") : "not installed");
        } catch (IOException e) {
            LOGGER.warn("[Hotwire] the world's mods could not be written into it", e);
        }
    }

    static boolean isThere(String id, @Nullable HotwireEngine engine) {
        return FabricLoader.getInstance().isModLoaded(id)
                && (engine == null || engine.isOn(id));
    }

    static WorldContentRecord.History openHistory(String world) {
        return new WorldContentRecord.History(FabricLoader.getInstance().getGameDir().resolve("hotwire")
                .resolve(WorldContentRecord.History.FILE), world);
    }

    private static String findVersionOf(String id) {
        return FabricLoader.getInstance().getModContainer(id).map(mod -> mod.getMetadata().getVersion()
                .getFriendlyString()).orElse("?");
    }

    private static String findNameOf(String id) {
        return FabricLoader.getInstance().getModContainer(id).map(mod -> mod.getMetadata().getName()).orElse(id);
    }
}
