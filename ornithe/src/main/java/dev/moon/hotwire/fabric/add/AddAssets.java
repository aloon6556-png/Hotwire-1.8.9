package dev.moon.hotwire.fabric.add;

import dev.moon.hotwire.add.ModAdder;
import dev.moon.hotwire.add.ReloadHooks;
import dev.moon.hotwire.fabric.AssetNeeds;
import dev.moon.hotwire.fabric.GameParts;
import dev.moon.hotwire.fabric.ResourceReload;
import dev.moon.hotwire.fabric.registration.LivePacks;
import dev.moon.hotwire.fabric.registration.ModLifecycle;
import dev.moon.hotwire.fabric.registration.ReloadListenerRecorder;
import dev.moon.hotwire.jar.ZipBytes;
import dev.moon.hotwire.registration.GameRegistrations;
import dev.moon.hotwire.registration.RegistrationJournal;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.resource.manager.ResourceReloadListener;
import net.ornithemc.osl.resource.loader.api.resource.reload.ResourceReloader;
import net.ornithemc.osl.resource.loader.impl.resource.manager.SimpleReloadableResourceManager;
import org.jspecify.annotations.Nullable;

public final class AddAssets {
    private static final String FOLDER = "assets/";

    // Only ever touched on the game thread, where both steps of an add run.
    private static boolean packsCame;

    private AddAssets() {
    }

    private static List<String> findIds(Collection<ModAdder.Part> parts) {
        return parts.stream().map(part -> part.jar().manifest().id()).toList();
    }

    /** The mods' assets, readable from here on. Their packs of their own come with the reload. */
    static void openPacks(Collection<ModAdder.Part> parts) {
        ModLifecycle lifecycle = GameParts.getLifecycle();
        RegistrationJournal journal = GameRegistrations.getJournal();
        packsCame = false;
        for (String id : findIds(parts)) {
            packsCame |= lifecycle.addPacks(id, journal);
        }
        if (parts.stream().anyMatch(part -> ZipBytes.shipsAssets(part.path()))) {
            GameParts.getPacks().repack();
        }
    }

    static void reloadForAssets(Collection<ModAdder.Part> parts) {
        ModLifecycle lifecycle = GameParts.getLifecycle();
        RegistrationJournal journal = GameRegistrations.getJournal();
        List<String> ids = findIds(parts);
        boolean awaited = false;
        for (String id : ids) {
            lifecycle.addReloaders(id, journal);
            awaited |= lifecycle.awaitsReload(id, journal);
        }
        Set<String> files = new TreeSet<>();
        for (String id : ids) {
            FabricLoader.getInstance().getModContainer(id)
                    .ifPresent(mod -> files.addAll(GameParts.getPacks().findAssets(mod)));
        }
        AssetNeeds needs = AssetNeeds.of(files);
        if (packsCame || parts.stream().anyMatch(part -> ReloadHooks.isIn(part.path(), AddAssets::isListener))) {
            needs = needs.withWhole();
        }
        ResourceReload.refresh(ids + " bring assets", needs);

        // Ornithe runs what was registered since the last reload on its own, as it does at the end of a launch.
        SimpleReloadableResourceManager resources = SimpleReloadableResourceManager.client();
        if (!needs.whole() && (awaited || ((Object) resources instanceof LivePacks live
                && live.hotwire$hasNewReloaders()))) {
            resources.partialReload();
        }
    }

    private static boolean isListener(String type) {
        try {
            Class<?> target = Class.forName(type, false, AddAssets.class.getClassLoader());
            return ResourceReloadListener.class.isAssignableFrom(target)
                    || ResourceReloader.class.isAssignableFrom(target);
        } catch (ClassNotFoundException | LinkageError absent) {
            return false;
        }
    }

    public static void reloadForUpdated(Map<String, Path> jars, Map<String, Path> running, Runnable then) {
        Set<String> files = new TreeSet<>();
        List<String> changed = new ArrayList<>();
        List<String> listening = new ArrayList<>();
        boolean whole = jars.values().stream().anyMatch(jar -> ReloadHooks.isIn(jar, AddAssets::isListener));
        for (Map.Entry<String, Path> entry : jars.entrySet()) {
            String id = entry.getKey();
            if (GameRegistrations.getJournal().countByKind(id).containsKey(ReloadListenerRecorder.KIND)) {
                listening.add(id);
            }
            if (!ZipBytes.shipsAssets(entry.getValue())) {
                continue;
            }
            Set<String> assets = findChangedAssets(running.get(id), entry.getValue());
            if (assets == null) {
                whole = true;
                changed.add(id);
            } else if (!assets.isEmpty()) {
                files.addAll(assets);
                changed.add(id);
            }
        }
        if (changed.isEmpty() && listening.isEmpty()) {
            then.run();
            return;
        }
        AssetNeeds needs = AssetNeeds.of(files);
        if (whole && !changed.isEmpty()) {
            needs = needs.withWhole();
        }
        ResourceReload.refreshAfterHold(changed.isEmpty() ? listening + " listen to the reloads"
                : changed + " bring new assets", needs, () -> ReloadListenerRecorder.runAgain(listening));
        ResourceReload.runAfterReload(then);
    }

    /** Named {@code namespace/path}, or nothing if the jars cannot be compared. */
    private static @Nullable Set<String> findChangedAssets(@Nullable Path running, Path jar) {
        if (running == null) {
            return null;
        }
        try {
            Set<String> changed = new TreeSet<>();
            for (String file : ZipBytes.findChangedEntries(running, jar, FOLDER)) {
                changed.add(file.substring(FOLDER.length()));
            }
            return changed;
        } catch (IOException e) {
            return null;
        }
    }
}
