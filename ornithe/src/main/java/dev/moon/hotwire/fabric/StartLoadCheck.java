package dev.moon.hotwire.fabric;

import dev.moon.hotwire.fabric.version.Spellings;
import net.minecraft.client.Minecraft;

final class StartLoadCheck {
    static volatile boolean made;

    private StartLoadCheck() {
    }

    // 1.8.9 loads everything before its first screen, with no overlay over a menu that is there already.
    static boolean isLoaded() {
        return made && Minecraft.getInstance() != null
                && (Spellings.openScreen() != null || Spellings.findWorld() != null);
    }
}
