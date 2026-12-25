package dev.moon.hotwire.fabric.update;

import dev.moon.hotwire.add.HostLists;
import dev.moon.hotwire.fabric.add.AddAssets;
import dev.moon.hotwire.fabric.add.LaunchSteps;
import dev.moon.hotwire.fabric.registration.RegisteredContent;
import dev.moon.hotwire.fabric.registration.RegistryEntries;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.update.UpdateGame;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class UpdateGameSide implements UpdateGame {
    private static final Logger LOGGER = LoggerFactory.getLogger(UpdateGameSide.class);

    private Set<String> withEntries = Set.of();
    private long withEntriesAt = -1;

    @Override
    public synchronized boolean hasRegistryEntries(String mod) {
        long sizes = RegisteredContent.findSizes();
        if (sizes != this.withEntriesAt) {
            this.withEntries = RegistryEntries.findModsWithEntries();
            this.withEntriesAt = sizes;
        }
        return this.withEntries.contains(mod);
    }

    // 1.8.9 sends its payloads by the name of their channel alone, with no type for the game to hold.
    @Override
    public Runnable takeOutOldPayloads(Set<String> mods) {
        return () -> { };
    }

    // Nor does it keep how a mod's saved data is read; the mod hands the class over each time.
    @Override
    public Runnable takeOutOldSavedData(Set<String> mods) {
        return () -> { };
    }

    @Override
    public void reloadForUpdated(Map<String, Path> jars, Map<String, Path> running, Runnable then) {
        AddAssets.reloadForUpdated(jars, running, then);
    }

    @Override
    public void runLaunchSteps(List<String> ids, Function<String, @Nullable Class<?>> findLoaded) {
        CompletableFuture<Void> steps = CompletableFuture.runAsync(() -> {
            try {
                HostLists.refreshScreens(ids);
                LaunchSteps.run("the update of " + ids,
                        LaunchSteps.planAfterStart(ids, findLoaded, new LinkedHashMap<>()),
                        Set.of("host lists", "entrypoint lists", "client-started listeners"));
            } catch (RuntimeException | LinkageError e) {
                LOGGER.warn("[Hotwire] the launch steps of {} did not run after their update", ids, e);
            }
        }, Spellings::execute);
        try {
            steps.get(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (TimeoutException e) {
            LOGGER.info("[Hotwire] the launch steps of {} run once the game thread gets to them", ids);
        } catch (ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }
}
