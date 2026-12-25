package dev.moon.hotwire.fabric;

import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.notices.Notices;
import java.util.List;
import net.minecraft.client.options.GameOptions;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps the packs the player chose. The game empties the choice, in its options file too, when a reload throws, which
 * after a mod change says nothing of the packs.
 */
final class PackChoices {
    private static final Logger LOGGER = LoggerFactory.getLogger(PackChoices.class);

    private static @Nullable List<String> chosen;
    private static List<String> incompatible = List.of();

    private PackChoices() {
    }

    static void note(GameOptions options) {
        chosen = List.copyOf(options.resourcePacks);
        incompatible = List.copyOf(options.incompatibleResourcePacks);
    }

    static void putBack(GameOptions options) {
        List<String> packs = chosen;
        chosen = null;
        if (packs == null || packs.isEmpty() || !options.resourcePacks.isEmpty()) {
            return;
        }
        options.resourcePacks.addAll(packs);
        options.incompatibleResourcePacks.addAll(incompatible);
        options.save();
        LOGGER.info("[Hotwire] the reload failed, and the player's choice of {} packs stays in options.txt",
                packs.size());
        Notices.show("Hotwire", Lang.get("hotwire.reload.packs_kept"));
    }
}
