package dev.moon.hotwire.fabric;

import dev.moon.hotwire.fabric.version.AlertScreen;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.ui.Lang;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.Screen;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class UnsupportedNotice {
    private static final Logger LOGGER = LoggerFactory.getLogger(UnsupportedNotice.class);

    private UnsupportedNotice() {
    }

    private static String findBridge() {
        return FabricLoader.getInstance().isModLoaded("connector") ? "Sinytra Connector" : "a loader bridge";
    }

    static void tellAtTitle() {
        String bridge = findBridge();
        LOGGER.warn("[Hotwire] Hotwire stays off: it only works on Fabric Loader itself, and this game loads Fabric"
                + " mods through {}", bridge);
        MinecraftClientEvents.READY.register(client -> Spellings.runSoon(() -> {
            Screen under = Spellings.openScreen();
            Spellings.show(new AlertScreen(() -> Spellings.show(under), Lang.get("hotwire.unsupported.title"),
                    Lang.get("hotwire.unsupported.body", bridge)));
        }));
    }
}
