package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.registration.GameRegistrations;
import dev.moon.hotwire.registration.RecorderSupport;
import dev.moon.hotwire.registration.Registration;
import dev.moon.hotwire.registration.RegistrationJournal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.ornithemc.osl.core.api.util.NamespacedIdentifier;
import net.ornithemc.osl.resource.loader.api.resource.reload.ResourceReloader;
import net.ornithemc.osl.resource.loader.impl.resource.manager.SimpleReloadableResourceManager;
import org.jspecify.annotations.Nullable;

/** Writes down which mod listens to the resources' reloads, through Ornithe or the game's own list. */
public final class ReloadListenerRecorder {
    public static final String KIND = "resource reloader";

    private ReloadListenerRecorder() {
    }

    // The one just added stands last.
    public static void onAdded(List<ResourceReloader> listed, Map<NamespacedIdentifier, ResourceReloader> named) {
        if (listed.isEmpty()) {
            return;
        }
        ResourceReloader added = listed.getLast();
        RecorderSupport.record(added, new Listed(listed, named, added));
    }

    /** Has the mods' own listeners read the resources again, one by one. */
    public static void runAgain(Collection<String> mods) {
        for (String id : mods) {
            for (RegistrationJournal.Entry entry : GameRegistrations.getJournal().getLive(id)) {
                if (entry.registration() instanceof Listed listed) {
                    SimpleReloadableResourceManager.client().singleReload(listed.reloader);
                }
            }
        }
    }

    private static final class Listed implements Registration {
        private final List<ResourceReloader> listed;
        private final Map<NamespacedIdentifier, ResourceReloader> named;
        private final ResourceReloader reloader;

        private List<ResourceReloader> before = List.of();
        private @Nullable NamespacedIdentifier name;

        Listed(List<ResourceReloader> listed, Map<NamespacedIdentifier, ResourceReloader> named,
                ResourceReloader reloader) {
            this.listed = listed;
            this.named = named;
            this.reloader = reloader;
        }

        @Override
        public String getKind() {
            return KIND;
        }

        @Override
        public String describe() {
            return this.reloader.getName();
        }

        @Override
        public boolean isInGame() {
            return this.findPlace() >= 0;
        }

        @SuppressWarnings("ReferenceEquality")
        private int findPlace() {
            for (int at = 0; at < this.listed.size(); at++) {
                if (this.listed.get(at) == this.reloader) {
                    return at;
                }
            }
            return -1;
        }

        @Override
        @SuppressWarnings("ReferenceEquality")
        public void remove() {
            int place = this.findPlace();
            if (place < 0) {
                return;
            }
            this.before = List.copyOf(this.listed.subList(0, place));
            this.listed.remove(place);
            this.named.entrySet().removeIf(entry -> {
                if (entry.getValue() != this.reloader) {
                    return false;
                }
                this.name = entry.getKey();
                return true;
            });
        }

        // After the last of those that stood before it: the game's own have no number to sort by.
        @Override
        @SuppressWarnings("ReferenceEquality")
        public void restore() {
            if (this.findPlace() >= 0) {
                return;
            }
            int place = 0;
            for (int at = 0; at < this.listed.size(); at++) {
                ResourceReloader one = this.listed.get(at);
                if (this.before.stream().anyMatch(earlier -> earlier == one)) {
                    place = at + 1;
                }
            }
            this.listed.add(place, this.reloader);
            NamespacedIdentifier name = this.name;
            if (name != null) {
                this.named.put(name, this.reloader);
            }
            this.before = List.of();
            this.name = null;
        }
    }
}
