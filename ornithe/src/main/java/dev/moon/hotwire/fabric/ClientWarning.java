package dev.moon.hotwire.fabric;

import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.ui.ModifiedClients;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class ClientWarning {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClientWarning.class);
    private static final long ASK_EVERY_MS = 200;
    private static volatile boolean opened;

    private ClientWarning() {
    }

    static void register() {
        FabricLoader loader = FabricLoader.getInstance();
        String client = ModifiedClients.isDawn(loader::isModLoaded,
                file -> ClientWarning.class.getClassLoader().getResource(file) != null) ? ModifiedClients.DAWN
                : ModifiedClients.find(loader::isModLoaded);
        if (client == null) {
            return;
        }
        LOGGER.warn("[Hotwire] running in a modified client: {}", client);
        ModifiedClients.setCurrent(client);
        MinecraftClientEvents.READY.register(ClientWarning::waitToOpen);
    }

    private static void waitToOpen(Minecraft game) {
        Thread waiter = new Thread(() -> {
            while (!opened) {
                Spellings.execute(ClientWarning::openWhenReady);
                try {
                    Thread.sleep(ASK_EVERY_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }, "hotwire-client-prompt");
        waiter.setDaemon(true);
        waiter.start();
    }

    private static void openWhenReady() {
        if (opened || ModViews.openScreen() == null) {
            return;
        }
        opened = true;
        HotwireClient.getEngine().open();
    }
}
