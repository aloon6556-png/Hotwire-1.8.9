package dev.moon.hotwire.engine;

import dev.moon.hotwire.concurrent.AheadWork;
import dev.moon.hotwire.report.CrashBlame;
import dev.moon.hotwire.report.ReportZips;
import dev.moon.hotwire.seam.Games;
import dev.moon.hotwire.ui.CacheFill;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.ModScreen;
import dev.moon.hotwire.ui.ScreenOpenTimer;
import dev.moon.hotwire.ui.panels.CrashPanel;
import dev.moon.hotwire.update.PendingChange;
import dev.moon.hotwire.update.SwapAtClose;
import dev.moon.hotwire.update.UpdateOffer;
import dev.moon.hotwire.update.UrgentUpdate;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class EngineScreens {
    private static final Logger LOGGER = LoggerFactory.getLogger(EngineScreens.class);
    private final HotwireEngine owner;

    private volatile CrashPanel.@Nullable Caught caught;
    private volatile @Nullable BooleanSupplier fpsResultPlace;

    EngineScreens(HotwireEngine owner) {
        this.owner = owner;
    }

    public Object makeScreen(@Nullable Object back) {
        ScreenOpenTimer timer = new ScreenOpenTimer();

        return this.owner.units.wrapScreen(() -> {
            ModScreen built = this.buildScreen(back, timer);
            AheadWork.ask();
            return built;
        }, timer);
    }

    public Object makeDeveloperSettings(@Nullable Object back) {
        ScreenOpenTimer timer = new ScreenOpenTimer();
        return this.owner.units.wrapScreen(() -> {
            ModScreen opened = this.buildScreen(back, timer);
            opened.openDeveloperSettings();
            return opened;
        }, timer);
    }

    private ModScreen buildScreen(@Nullable Object back, ScreenOpenTimer timer) {
        for (String remaining : SwapAtClose.getUnfinished(this.owner.updateQueue)) {
            this.owner.showMessage(remaining, true);
        }
        ModScreen.Place last = this.owner.screen != null ? this.owner.screen.findPlace()
                : this.owner.findLastPlace();
        ModScreen opened = new ModScreen(this.owner, this.owner.profiles);
        if (last != null) {
            opened.resumeFrom(last);
        }
        timer.onBuilt();
        this.owner.screen = opened;
        this.owner.under = back;
        opened.setUpdates(this.owner.storeJars.getOffers(), this.owner.storeJars.isChecked());
        this.showCaughtCrash(opened);
        if (this.owner.getSettings().isUpdateCheckOn()) {
            this.owner.storeJars.startCheck();
            this.owner.selfUpdate.start();
        }
        JvmParts parts = this.owner.findParts();
        if (parts != null) {
            parts.runner().preloadStatics(parts.instrumentation());
            parts.runner().lookAheadForAll();
        }
        return opened;
    }

    CompletableFuture<Path> writeReportZip(String title, String why) {
        return this.owner.tasks.submit("report a mod asked for", () -> {
            try {
                return this.owner.zips.writeZip(title, why, List.of());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    void onWorldClosed(boolean closed) {
        this.owner.progress.setWorldClosed(closed);
        ModScreen current = this.owner.screen;
        if (closed && current != null && !Games.getNow().isOnGameThread()) {
            Games.getNow().runOnGameAndWait(() -> Games.getNow().showScreen(
                    this.owner.units.wrapScreen(current, new ScreenOpenTimer())));
            LOGGER.info("[Hotwire] the world is closed for the work; Hotwire's screen is up until it opens"
                    + " again");
        }
    }

    public void openOnUrgentUpdate(UrgentUpdate urgent) {
        this.owner.open();
        ModScreen current = this.owner.screen;
        if (current != null) {
            current.showUrgentUpdate(urgent);
        }
    }

    public void openOnSelfUpdate(String version, @Nullable String urgent, String changes, int scrolled) {
        this.owner.open();
        ModScreen current = this.owner.screen;
        if (current != null) {
            current.showSelfUpdate(version, urgent, changes, scrolled);
        }
    }

    /** Hotwire's menu with the conflict finder open, for a button on another mod's page. */
    public void openOnFindBroken() {
        this.owner.open();
        ModScreen current = this.owner.screen;
        if (current != null) {
            current.openFindBroken();
        }
    }

    /** Hotwire's menu with the FPS test open, of these mods or, without any, of all of them. */
    public void openOnFpsTest(Collection<String> picked) {
        this.owner.open();
        ModScreen current = this.owner.screen;
        if (current != null) {
            current.openFpsTest(picked);
        }
    }

    /** Hotwire's menu on its page of updates. */
    public void openOnUpdates() {
        this.owner.open();
        ModScreen current = this.owner.screen;
        if (current != null) {
            current.openUpdates();
        }
    }

    /** Hotwire's menu with a report about a mod that a search found and that stays off. */
    public void openOnSearchReport(String name) {
        this.owner.open();
        ModScreen current = this.owner.screen;
        if (current != null) {
            current.showSearchReport(name);
        }
    }

    /**
     * Has the result of the FPS test that begins now open somewhere else than in Hotwire's menu, for a test begun
     * there. It says whether it could, and Hotwire's menu opens where it could not.
     */
    public void showFpsResultIn(BooleanSupplier place) {
        this.fpsResultPlace = place;
    }

    void openOnFpsResult(boolean open) {
        BooleanSupplier place = this.fpsResultPlace;
        this.fpsResultPlace = null;
        if (open && (place == null || !place.getAsBoolean())) {
            this.owner.open();
        }
    }

    /** What the Updates button says when these mods have an update. */
    public String describeUpdates(Collection<String> modIds) {
        List<UpdateOffer> offers = this.findUpdates(modIds);
        return offers.isEmpty() ? Lang.get("hotwire.updates.check") : CacheFill.describeUpdates(offers.size(),
                offers.stream().mapToLong(UpdateOffer::size).sum());
    }

    /** What was last found for these mods, without what the player skips and what waits for the next start already. */
    public List<UpdateOffer> findUpdates(Collection<String> modIds) {
        Set<String> left = new HashSet<>(this.owner.getIgnoredUpdates());
        for (PendingChange change : this.owner.getPendingChanges()) {
            if (change instanceof PendingChange.Update update) {
                left.add(update.modId());
            }
        }
        return this.owner.storeJars.getCheck().getLastFound().stream().filter(offer -> modIds.contains(offer.id())
                && !left.contains(offer.id()) && !left.contains(offer.projectId())
                && !left.contains(offer.projectId() + "@" + offer.versionId())).toList();
    }

    private static final long LEFT_WORLD_NANOS = 90_000_000_000L;

    private volatile long leftWorldAt;

    void offerCaughtCrash(CrashPanel.Caught crash) {
        this.caught = crash;
        Games.getNow().runOnGame(() -> {
            long left = this.leftWorldAt;
            if (left != 0 && System.nanoTime() - left < LEFT_WORLD_NANOS) {
                this.leftWorldAt = 0;
                this.owner.open();
            }
            ModScreen current = this.owner.screen;
            if (current != null && Games.getNow().isHotwireShown()) {
                this.showCaughtCrash(current);
            }
        });
    }

    void openForLeftWorld() {
        this.leftWorldAt = System.nanoTime();
        if (this.caught != null) {
            this.offerCaughtCrash(this.caught);
        }
    }

    private void showCaughtCrash(ModScreen screen) {
        CrashPanel.Caught due = this.caught;
        if (due != null) {
            this.caught = null;
            screen.showCaughtCrash(due);
        }
    }

    void openOnCrashReport(ReportZips.CrashWords words) {
        this.owner.open();
        ModScreen current = this.owner.screen;
        if (current != null) {
            current.showCrashReport(words.where(), words.isOurs(), words.answer() == CrashBlame.Answer.NOT_OURS);
        }
    }

    public @Nullable CompletableFuture<String> pressUpdateAll() {
        if (!this.owner.storeJars.isChecked()) {
            return null;
        }
        List<UpdateOffer> offers = this.owner.storeJars.getOffers();
        if (offers.size() < 2) {
            return CompletableFuture.completedFuture(offers.size() + " offered");
        }
        this.owner.updateAllFromStore(offers);
        return this.owner.storeJars.getAll().getLast().thenApply(StoreUpdates.Ran::describe);
    }
}
