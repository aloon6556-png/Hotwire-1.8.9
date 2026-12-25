package dev.moon.hotwire.fabric.registration;

import java.util.List;
import net.ornithemc.osl.resource.loader.api.resource.pack.ResourcePack;

/** Ornithe's resource manager, whose packs can be listed anew without a reload. */
public interface LivePacks {
    void hotwire$setPacks(List<ResourcePack> packs);

    /** Whether a listener was registered that no reload has run yet. */
    boolean hotwire$hasNewReloaders();
}
