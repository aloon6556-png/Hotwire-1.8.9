package dev.moon.hotwire.fabric.add;

import dev.moon.hotwire.fabric.AssetNeeds;
import java.io.InputStream;
import java.util.Set;
import net.fabricmc.loader.api.ModContainer;
import net.ornithemc.osl.core.api.util.NamespacedIdentifier;
import net.ornithemc.osl.core.api.util.function.IOSupplier;
import net.ornithemc.osl.resource.loader.api.resource.ResourceType;
import net.ornithemc.osl.resource.loader.api.resource.pack.ResourceConsumer;
import net.ornithemc.osl.resource.loader.impl.resource.pack.ModResourcePack;
import org.jspecify.annotations.Nullable;

/** The assets of a mod that is off, without its words and without what it puts over others' files. */
final class HiddenModPack extends ModResourcePack {
    private final Set<String> replacing;

    HiddenModPack(ModContainer mod, Set<String> replacing) {
        super(mod);
        this.replacing = replacing;
    }

    boolean isTrimmed() {
        return !this.replacing.isEmpty();
    }

    private boolean isOut(NamespacedIdentifier location) {
        return location.identifier().startsWith("lang/") || (!this.replacing.isEmpty() && this.replacing.contains(
                location.namespace() + "/" + AssetNeeds.stripMeta(location.identifier())));
    }

    @Override
    public boolean hasResource(ResourceType type, NamespacedIdentifier location) {
        return !this.isOut(location) && super.hasResource(type, location);
    }

    @Override
    public @Nullable IOSupplier<InputStream> getResource(ResourceType type, NamespacedIdentifier location) {
        return this.isOut(location) ? null : super.getResource(type, location);
    }

    @Override
    public void findResources(ResourceType type, String namespace, String directory, ResourceConsumer consumer) {
        super.findResources(type, namespace, directory, (location, resource) -> {
            if (!this.isOut(location)) {
                consumer.accept(location, resource);
            }
        });
    }
}
