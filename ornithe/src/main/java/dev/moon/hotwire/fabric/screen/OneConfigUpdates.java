package dev.moon.hotwire.fabric.screen;

import dev.moon.hotwire.engine.HotwireEngine;
import dev.moon.hotwire.fabric.screen.OneConfigKit.Block;
import dev.moon.hotwire.fabric.screen.OneConfigKit.Ink;
import dev.moon.hotwire.fabric.screen.OneConfigKit.Style;
import dev.moon.hotwire.ui.CacheFill;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.update.UpdateOffer;
import dev.moon.hotwire.update.UpdateTree;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import kotlin.Unit;
import kotlin.jvm.functions.Function1;
import org.jspecify.annotations.Nullable;

/**
 * The updates in OneConfig's menu, as Hotwire's own menu lists them. Getting them and asking about them is left to
 * OneConfig, which has a window for that.
 */
final class OneConfigUpdates implements OneConfigTools.Page {
    private static final int REVIEW = 0x48570030;
    private static final int PROGRESS_TICKS = 4;
    private static final float ACROSS = 12;
    private static final float DOWN = 8;
    private static final float INDENT = 24;
    private static final int ICON = 32;
    private static final int MOST_NOTES = 2500;

    private static final Pattern PICTURE = Pattern.compile("!\\[[^\\]]*]\\([^)]*\\)");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]*)]\\([^)]*\\)");
    private static final Pattern TAG = Pattern.compile("<!--.*?-->|<[^>]+>", Pattern.DOTALL);
    private static final Pattern MARK = Pattern.compile("(?m)^\\s{0,3}#{1,6}\\s*|\\*\\*|__|`");
    private static final Pattern ITEM = Pattern.compile("(?m)^(\\s*)[*+-]\\s+");
    private static final Pattern GAPS = Pattern.compile("(\\s*\\n){3,}");

    private @Nullable Parts parts;
    private final Set<String> unpicked = new HashSet<>();
    private final Set<String> leftForLoader = new HashSet<>();
    private final Set<String> opened = new HashSet<>();
    private String getting = "";
    private int clock;
    private boolean busy;

    /** What OneConfig finds, fetches and asks with. */
    private record Parts(Object updates, Method found, Method unbox, Method modId, Method checking, Method check,
            Method planning, Method tag, Method reviewed, Method review, Method accept, Method dismiss, Method dropStale,
            MethodHandle dialog, Method downloads, Method fraction, Method paused, Method pause, Method progress) {
        static Parts find(OneConfigKit kit) throws ReflectiveOperationException {
            Class<?> updates = kit.find(OneConfigKit.PAGES + "screens.HotwireUpdates");
            Class<?> review = kit.find(OneConfigKit.PAGES + "screens.HotwireUpdates$Review");
            Class<?> bridge = kit.find(OneConfigKit.PAGES + "api.HotwireBridge");
            Class<?> download = kit.find(OneConfigKit.PAGES + "api.HotwireBridge$DownloadProgress");
            Class<?> pages = kit.find(OneConfigKit.PAGES + "screens.HotwireKt");
            return new Parts(updates.getField("INSTANCE").get(null), updates.getMethod("getFound-xLWZpok"),
                    kit.find("kotlin.Result").getMethod("unbox-impl"),
                    kit.find(OneConfigKit.PAGES + "api.HotwireBridge$StoreUpdate").getMethod("getModId"),
                    updates.getMethod("getChecking"), updates.getMethod("check"), updates.getMethod("getPlanning"),
                    updates.getMethod("getPlanTag"), updates.getMethod("getReview"),
                    updates.getMethod("reviewUpdates", List.class, Function1.class),
                    updates.getMethod("acceptReview"), updates.getMethod("dismissReview"),
                    updates.getMethod("dropStaleReview"),
                    MethodHandles.privateLookupIn(pages, MethodHandles.lookup()).findStatic(pages,
                            "UpdateReviewDialog", MethodType.methodType(void.class, review,
                                    kit.find("androidx.compose.runtime.Composer"), int.class)),
                    bridge.getMethod("downloadProgress", String.class), download.getMethod("getFraction"),
                    download.getMethod("getPaused"), bridge.getMethod("pauseDownloads", String.class, boolean.class),
                    bridge.getMethod("progress"));
        }
    }

    void find(OneConfigKit kit) throws ReflectiveOperationException {
        this.parts = Parts.find(kit);
    }

    private Parts parts() {
        Parts found = this.parts;
        if (found == null) {
            throw new IllegalStateException("OneConfig's updates were not looked for");
        }
        return found;
    }

    private static Object call(Method method, Object on, Object... values) {
        try {
            return method.invoke(on, values);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw OneConfigKit.sneak(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("OneConfig's updates cannot be asked", e);
        }
    }

    @Override
    public String getTitle() {
        return Lang.get("hotwire.screen.updates");
    }

    @Override
    public void open(HotwireEngine engine) {
        this.opened.clear();
        Parts of = this.parts();
        // The player asked for it, so it looks even where it does not do so by itself.
        if (call(of.found(), of.updates()) == null && !(boolean) call(of.checking(), of.updates())) {
            call(of.check(), of.updates());
        }
    }

    @Override
    public void openElsewhere(HotwireEngine engine) {
        engine.getScreens().openOnUpdates();
    }

    @Override
    public boolean isDue(HotwireEngine engine) {
        return false;
    }

    @Override
    public void tick(HotwireEngine engine, boolean shown) {
        if (!shown) {
            return;
        }
        Parts of = this.parts();
        call(of.dropStale(), of.updates());
        boolean now = engine.getProgress().isBusy();
        boolean moves = now || (boolean) call(of.planning(), of.updates());
        if (now != this.busy || (moves && ++this.clock % PROGRESS_TICKS == 0)) {
            this.busy = now;
            OneConfigTools.redraw();
        }
    }

    /** OneConfig's own word for each mod that has an update, by the mod. */
    private Map<String, Object> findUpdates() {
        Parts of = this.parts();
        Map<String, Object> updates = new LinkedHashMap<>();
        // Asking for it while a page is drawn also has that page drawn again when something else is found.
        Object found = call(of.found(), of.updates());
        if (found != null && call(of.unbox(), found) instanceof List<?> list) {
            for (Object update : list) {
                updates.put((String) call(of.modId(), update), update);
            }
        }
        return updates;
    }

    /** What the tile says about them. */
    String describe(HotwireEngine engine) {
        return engine.getScreens().describeUpdates(this.findUpdates().keySet());
    }

    private @Nullable String findFailure() {
        Parts of = this.parts();
        Object found = call(of.found(), of.updates());
        Object inside = found == null ? null : call(of.unbox(), found);
        return inside == null || inside instanceof List<?> ? null : String.valueOf(found);
    }

    @Override
    public void draw(OneConfigKit ui, HotwireEngine engine, Object composer) throws ReflectiveOperationException {
        Parts of = this.parts();
        String typed = ui.getSearch(composer).strip().toLowerCase(Locale.ROOT);
        Map<String, Object> updates = this.findUpdates();
        List<UpdateOffer> offers = engine.getScreens().findUpdates(updates.keySet());
        this.leaveOutUnfit(offers);
        List<Block> blocks = new ArrayList<>();
        blocks.add(OneConfigPieces.panel(ui, "top", (panel, inner) -> this.drawTop(ui, engine, updates, offers,
                inner)));
        for (UpdateTree.Node node : UpdateTree.of(offers)) {
            this.addRow(ui, engine, node, List.of(), typed, blocks);
        }
        int ignored = engine.getIgnoredUpdates().size();
        if (ignored > 0) {
            blocks.add(new Block("ignored", (item, inner) -> ui.row(inner, ui.padded(ui.wide(ui.plain()), 2, 2),
                    OneConfigPieces.GAP, (row, within) -> {
                        ui.column(within, ui.share(row), 0, (column, words) -> ui.line(words,
                                Lang.get("hotwire.updates.ignored", ignored), Ink.DIM, OneConfigPieces.NOTE));
                        ui.button(within, Lang.get("hotwire.updates.show_ignored"), null, Style.Ghost, true, () -> {
                            engine.setIgnoredUpdates(List.of());
                            call(of.check(), of.updates());
                            OneConfigTools.redraw();
                        });
                    })));
        }
        ui.page(composer, OneConfigPieces.GAP, blocks);
        Object review = call(of.reviewed(), of.updates());
        if (review != null) {
            ui.group(composer, REVIEW, (any, inner) -> drawReview(of, review, inner));
        }
    }

    @SuppressWarnings("checkstyle:IllegalCatch")
    private static void drawReview(Parts of, Object review, Object composer) {
        try {
            of.dialog().invokeWithArguments(review, composer, 0);
        } catch (Throwable e) {
            throw OneConfigKit.sneak(e);
        }
    }

    // As in Hotwire's own menu: what may not fit is not picked until the player picks it.
    private void leaveOutUnfit(List<UpdateOffer> offers) {
        for (UpdateOffer offer : offers) {
            if (!(offer.loaderNeeded().isEmpty() && offer.madeFor().isEmpty())
                    && this.leftForLoader.add(offer.versionId())) {
                this.unpicked.add(offer.projectId());
            }
        }
    }

    private void drawTop(OneConfigKit ui, HotwireEngine engine, Map<String, Object> updates, List<UpdateOffer> offers,
            Object composer) throws ReflectiveOperationException {
        Parts of = this.parts();
        if ((boolean) call(of.planning(), of.updates())) {
            ui.group(composer, 1, (any, inner) -> this.drawGetting(ui, inner));
            return;
        }
        if (engine.getProgress().isBusy()) {
            Object bridge = ui.findBridge();
            Float part = bridge == null ? null : (Float) call(of.progress(), bridge);
            ui.group(composer, 2, (any, inner) -> {
                ui.words(inner, Lang.get("hotwire.progress.heading.updating"), Ink.TEXT, OneConfigPieces.TITLE);
                ui.progress(inner, part);
            });
            return;
        }
        ui.group(composer, 3, (any, inner) -> this.drawSummary(ui, updates, offers, inner));
    }

    private void drawGetting(OneConfigKit ui, Object composer) throws ReflectiveOperationException {
        Parts of = this.parts();
        Object bridge = ui.findBridge();
        String tag = (String) call(of.tag(), of.updates());
        Object progress = bridge == null ? null : call(of.downloads(), bridge, tag);
        boolean paused = progress != null && (boolean) call(of.paused(), progress);
        ui.words(composer, this.getting, Ink.TEXT, OneConfigPieces.TITLE);
        ui.progress(composer, progress == null ? null : (Float) call(of.fraction(), progress));
        OneConfigPieces.buttons(ui, composer, (row, inner) -> {
            ui.button(inner, Lang.get(paused ? "hotwire.updates.resume" : "hotwire.updates.pause"), null,
                    Style.Secondary, progress != null, () -> {
                        if (bridge != null) {
                            call(of.pause(), bridge, tag, !paused);
                            OneConfigTools.redraw();
                        }
                    });
            ui.button(inner, Lang.get("hotwire.updates.stop"), null, Style.Danger, true,
                    () -> call(of.dismiss(), of.updates()));
        });
    }

    private void drawSummary(OneConfigKit ui, Map<String, Object> updates, List<UpdateOffer> offers, Object composer)
            throws ReflectiveOperationException {
        Parts of = this.parts();
        boolean checking = (boolean) call(of.checking(), of.updates());
        List<UpdateOffer> picked = offers.stream().filter(offer -> !this.unpicked.contains(offer.projectId()))
                .toList();
        String failure = this.findFailure();
        String said;
        if (checking) {
            said = Lang.get("hotwire.updates.asking");
        } else if (failure != null) {
            said = Lang.get("hotwire.api.plan_failed", failure);
        } else if (offers.isEmpty()) {
            said = Lang.get("hotwire.updates.none");
        } else {
            // With none picked it says what there is.
            List<UpdateOffer> counted = picked.isEmpty() ? offers : picked;
            said = CacheFill.describeUpdates(counted.size(), counted.stream().mapToLong(UpdateOffer::size).sum());
        }
        ui.words(composer, said, failure != null && !checking ? Ink.WARN : Ink.TEXT, OneConfigPieces.TITLE);
        ui.words(composer, Lang.get("hotwire.updates.only_changed"), Ink.DIM, OneConfigPieces.NOTE);
        if (checking) {
            ui.progress(composer, null);
        }
        OneConfigPieces.buttons(ui, composer, (row, inner) -> {
            if (!offers.isEmpty()) {
                boolean all = picked.size() == offers.size() && picked.size() > 1;
                ui.button(inner, all ? Lang.get("hotwire.updates.all")
                        : Lang.get("hotwire.updates.picked", picked.size()), null, Style.Primary,
                        !checking && !picked.isEmpty(), () -> this.update(updates, picked));
            }
            ui.button(inner, Lang.get("hotwire.updates.check"), "refresh", Style.Secondary, !checking, () -> {
                call(of.check(), of.updates());
                OneConfigTools.redraw();
            });
        });
    }

    private void update(Map<String, Object> updates, List<UpdateOffer> picked) {
        Parts of = this.parts();
        UpdateOffer first = picked.getFirst();
        this.getting = picked.size() == 1 ? Lang.get("hotwire.updates.getting", first.name(), first.newVersion())
                : Lang.get("hotwire.updates.getting_all", picked.size());
        Function1<Object, Unit> done = changed -> {
            OneConfigTools.redraw();
            return Unit.INSTANCE;
        };
        call(of.review(), of.updates(), picked.stream().map(offer -> updates.get(offer.id())).toList(), done);
        OneConfigTools.redraw();
    }

    private void addRow(OneConfigKit ui, HotwireEngine engine, UpdateTree.Node node, List<UpdateTree.Node> above,
            String typed, List<Block> blocks) {
        UpdateOffer offer = node.offer();
        boolean open = this.opened.contains(offer.projectId());
        if (offer.name().toLowerCase(Locale.ROOT).contains(typed)) {
            Runnable turn = () -> {
                if (!this.opened.remove(offer.projectId())) {
                    this.opened.add(offer.projectId());
                }
                OneConfigTools.redraw();
            };
            blocks.add(new Block("update " + offer.projectId(), (item, composer) -> ui.row(composer,
                    ui.wide(ui.plain()), 0, (row, inner) -> {
                        if (!above.isEmpty()) {
                            ui.space(inner, ui.narrow(ui.plain(), above.size() * INDENT));
                        }
                        ui.card(inner, ui.share(row), turn, offer.name(), (card, within) -> ui.column(within,
                                ui.padded(ui.wide(ui.plain()), ACROSS, DOWN), DOWN, (column, lines) -> {
                                    this.drawUpdate(ui, node, above, lines);
                                    if (open) {
                                        this.drawNotes(ui, engine, offer, lines);
                                    }
                                }));
                    })));
        }
        // A search looks through what is folded away as well.
        if (open || !typed.isEmpty()) {
            List<UpdateTree.Node> under = new ArrayList<>(above);
            under.add(node);
            node.under().forEach(child -> this.addRow(ui, engine, child, under, typed, blocks));
        }
    }

    private void drawUpdate(OneConfigKit ui, UpdateTree.Node node, List<UpdateTree.Node> above, Object composer)
            throws ReflectiveOperationException {
        UpdateOffer offer = node.offer();
        ui.row(composer, ui.wide(ui.plain()), ACROSS, (row, inner) -> {
            ui.checkbox(inner, !this.unpicked.contains(offer.projectId()), true, offer.name(),
                    () -> this.togglePicked(node, above));
            ui.modIcon(inner, offer.id(), offer.installedVersion(), ICON);
            ui.column(inner, ui.share(row), 1, (column, words) -> {
                ui.line(words, offer.name(), Ink.TEXT, OneConfigPieces.TEXT);
                ui.row(words, ui.plain(), 6, (versions, within) -> {
                    ui.line(within, offer.installedVersion(), Ink.DIM, OneConfigPieces.NOTE);
                    ui.line(within, "→", Ink.DIM, OneConfigPieces.NOTE);
                    ui.line(within, offer.newVersion(), Ink.GOOD, OneConfigPieces.NOTE);
                });
                if (node.isLibrary()) {
                    ui.line(words, Lang.get("hotwire.updates.needed_by", node.neededBy()), Ink.DIM,
                            OneConfigPieces.NOTE);
                }
                if (!offer.loaderNeeded().isEmpty()) {
                    ui.words(words, Lang.get("hotwire.updates.needs_loader", offer.loaderNeeded()), Ink.BAD,
                            OneConfigPieces.NOTE);
                }
                if (!offer.madeFor().isEmpty()) {
                    ui.words(words, Lang.get("hotwire.updates.made_for", offer.madeFor()), Ink.BAD,
                            OneConfigPieces.NOTE);
                }
            });
            ui.line(inner, CacheFill.describeBytes(node.findTotalSize()), Ink.DIM, OneConfigPieces.NOTE);
        });
    }

    private void drawNotes(OneConfigKit ui, HotwireEngine engine, UpdateOffer offer, Object composer)
            throws ReflectiveOperationException {
        String notes = cleanNotes(offer.changelog());
        ui.words(composer, notes.isEmpty() ? Lang.get("hotwire.updates.no_changelog") : notes, Ink.DIM,
                OneConfigPieces.NOTE);
        OneConfigPieces.buttons(ui, composer, (row, inner) -> {
            ui.button(inner, Lang.get("hotwire.updates.ignore_version"), null, Style.Secondary, true,
                    () -> ignore(engine, offer.projectId() + "@" + offer.versionId()));
            ui.button(inner, Lang.get("hotwire.updates.ignore_mod"), null, Style.Secondary, true,
                    () -> ignore(engine, offer.projectId()));
        });
    }

    /** A changelog as plain words: OneConfig has no part that draws one. */
    static String cleanNotes(String changelog) {
        String plain = TAG.matcher(changelog.replace("\r", "")).replaceAll("");
        plain = LINK.matcher(PICTURE.matcher(plain).replaceAll("")).replaceAll("$1");
        plain = ITEM.matcher(plain).replaceAll("$1• ");
        plain = GAPS.matcher(MARK.matcher(plain).replaceAll("")).replaceAll("\n\n").strip();
        return plain.length() <= MOST_NOTES ? plain : plain.substring(0, MOST_NOTES) + "…";
    }

    private static void ignore(HotwireEngine engine, String entry) {
        List<String> now = new ArrayList<>(engine.getIgnoredUpdates());
        if (!now.contains(entry)) {
            now.add(entry);
        }
        engine.setIgnoredUpdates(now);
        OneConfigTools.redraw();
    }

    private void togglePicked(UpdateTree.Node node, List<UpdateTree.Node> above) {
        boolean pick = this.unpicked.contains(node.offer().projectId());
        this.setPicked(node, pick);
        if (pick) {
            above.forEach(library -> this.unpicked.remove(library.offer().projectId()));
        }
        OneConfigTools.redraw();
    }

    private void setPicked(UpdateTree.Node node, boolean pick) {
        if (pick) {
            this.unpicked.remove(node.offer().projectId());
        } else {
            this.unpicked.add(node.offer().projectId());
        }
        node.under().forEach(child -> this.setPicked(child, pick));
    }
}
