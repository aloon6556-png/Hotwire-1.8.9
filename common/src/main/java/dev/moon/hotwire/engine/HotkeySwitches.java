package dev.moon.hotwire.engine;

import dev.moon.hotwire.api.SwitchResult;
import dev.moon.hotwire.config.Hotkeys;
import dev.moon.hotwire.config.ProfileStore;
import dev.moon.hotwire.seam.Games;
import dev.moon.hotwire.switching.PlayerMessages;
import dev.moon.hotwire.switching.SwitchHistory;
import dev.moon.hotwire.ui.FpsTest;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.notices.Notice;
import dev.moon.hotwire.ui.notices.Notices;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** What a hotkey does while the player plays on: a mod goes off or comes back, or a profile is switched to. */
final class HotkeySwitches {
    private static final Logger LOGGER = LoggerFactory.getLogger(HotkeySwitches.class);
    // One card for all of them, so that a key pressed often doesn't fill the corner.
    private static final String CARD = "hotkey";
    private static final float REST_SECONDS = 2.5f;
    private static final float LONGEST_SECONDS = 60;
    private static final int SLOW_MILLIS = 700;

    private final HotwireEngine engine;
    private final InstalledMods installed;
    private final SwitchRequests switches;
    private final ProfileStore profiles;
    private final Map<String, List<String>> wentAlong = new HashMap<>();
    private boolean underWay;

    HotkeySwitches(HotwireEngine engine, InstalledMods installed, SwitchRequests switches, ProfileStore profiles) {
        this.engine = engine;
        this.installed = installed;
        this.switches = switches;
        this.profiles = profiles;
    }

    void press(Hotkeys.Target target) {
        if (FpsTest.isUnderWay()) {
            tellForNow(Lang.get("hotwire.fps.runs"), Lang.get("hotwire.fps.runs.detail"), 2 * REST_SECONDS);
        } else if (this.underWay || this.engine.getProgress().isBusy()) {
            tellForNow(Lang.get("hotwire.screen.still_switching"), "", REST_SECONDS);
        } else if (target.isProfile()) {
            this.switchTo(target.name());
        } else {
            this.flip(target.name());
        }
    }

    private void flip(String id) {
        String name = this.installed.nameOf(id);
        if (this.installed.isDeleted(id)
                || (!this.installed.isInstalled(id) && this.installed.findDisabled(id).isEmpty())) {
            tell(Notice.Kind.BAD, Lang.get("hotwire.hotkey.gone", name), Lang.get("hotwire.hotkey.gone.mod"));
            return;
        }
        boolean off = this.engine.isOn(id);
        // Those that can't run without it went off with it, so the same key brings them back with it.
        List<String> ids = new ArrayList<>(List.of(id));
        if (!off) {
            this.wentAlong.getOrDefault(id, List.of()).stream().filter(other -> !this.engine.isOn(other))
                    .forEach(ids::add);
        }
        LOGGER.info("[Hotwire] a hotkey turns {} {}", ids, off ? "off" : "on");
        CompletableFuture<SwitchResult> switching = this.switches.switchFor(off, ids, true);
        sayIfSlow(switching, Lang.get(off ? "hotwire.hotkey.turning_off" : "hotwire.hotkey.turning_on", name));
        this.run(switching, result -> {
            List<String> others = result.switched().stream().filter(other -> !other.equals(id)).toList();
            List<String> named = others.stream().filter(PlayerMessages::isListed).toList();
            if (!result.isDone()) {
                tell(findKind(result), Lang.get(off ? "hotwire.hotkey.stays_on" : "hotwire.hotkey.stays_off", name),
                        explain(result));
                return;
            }
            this.wentAlong.remove(id);
            if (off) {
                this.wentAlong.put(id, others);
            }
            this.note(result.switched(), off);
            tell(off ? Notice.Kind.DONE : Notice.Kind.ON, Lang.get(off ? "hotwire.hotkey.off" : "hotwire.hotkey.on",
                    name), named.isEmpty() ? "" : Lang.get("hotwire.hotkey.others", PlayerMessages.joinNames(named,
                    this.installed::nameOf)));
        });
    }

    private void note(List<String> switched, boolean off) {
        SwitchHistory.get().record(switched, off, System.currentTimeMillis(), SwitchHistory.Cause.PLAYER, "");
        try {
            this.profiles.follow(switched, off);
        } catch (IOException e) {
            LOGGER.warn("[Hotwire] the switch could not be written into the profile", e);
        }
    }

    private void switchTo(String profile) {
        if (!this.profiles.getNames().contains(profile)) {
            tell(Notice.Kind.BAD, Lang.get("hotwire.hotkey.gone", profile), Lang.get("hotwire.hotkey.gone.profile"));
            return;
        }
        ProfileStore.ProfilePlan plan = this.engine.planProfile(profile);
        if (plan.isEmpty()) {
            this.engine.noteProfile(profile);
            tell(Notice.Kind.ON, Lang.get("hotwire.hotkey.profile_already", profile), "");
            return;
        }
        tellForNow(Lang.get("hotwire.hotkey.profile_begins", profile), plan.describe(), LONGEST_SECONDS);
        this.run(this.engine.applyQuietly(profile, plan), result -> {
            boolean whole = result.isDone() && this.engine.planProfile(profile).isEmpty();
            String title = whole ? "hotwire.hotkey.profile" : result.appliedNow().isEmpty()
                    ? "hotwire.hotkey.profile_not_yet" : "hotwire.hotkey.profile_part";
            tell(whole ? Notice.Kind.ON : findKind(result), Lang.get(title, profile),
                    whole ? plan.describe() : explain(result));
        });
    }

    @SuppressWarnings("FutureReturnValueIgnored")
    private void run(CompletableFuture<SwitchResult> switching, Consumer<SwitchResult> then) {
        this.underWay = true;
        switching.whenComplete((result, error) -> Games.getNow().runOnGame(() -> {
            this.underWay = false;
            then.accept(result != null ? result : new SwitchResult(SwitchResult.Kind.FAILED, List.of(),
                    Lang.get("hotwire.failed", String.valueOf(error))));
        }));
    }

    // Many mods take a few seconds, and without a word it would look as if the key did nothing.
    private static void sayIfSlow(CompletableFuture<SwitchResult> switching, String title) {
        CompletableFuture.delayedExecutor(SLOW_MILLIS, TimeUnit.MILLISECONDS).execute(() ->
                Games.getNow().runOnGame(() -> {
                    if (!switching.isDone()) {
                        tellForNow(title, "", LONGEST_SECONDS);
                    }
                }));
    }

    private static Notice.Kind findKind(SwitchResult result) {
        return result.kind() == SwitchResult.Kind.NEEDS_REOPEN ? Notice.Kind.ASK : Notice.Kind.BAD;
    }

    private static String explain(SwitchResult result) {
        return result.kind() == SwitchResult.Kind.NEEDS_REOPEN
                ? Lang.get("hotwire.hotkey.needs_reopen") : result.message();
    }

    private static void tell(Notice.Kind kind, String title, String detail) {
        LOGGER.info("[Hotwire] a hotkey told the player: {} {}", title, detail);
        Notices.show(new Notice(kind, title, detail, CARD)
                .makeResting(detail.isEmpty() ? REST_SECONDS : 2 * REST_SECONDS));
    }

    private static void tellForNow(String title, String detail, float seconds) {
        Notices.showForNow(new Notice(Notice.Kind.ASK, title, detail, CARD).makeResting(seconds));
    }
}
