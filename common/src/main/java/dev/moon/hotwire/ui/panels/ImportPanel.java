package dev.moon.hotwire.ui.panels;

import dev.moon.hotwire.config.ProfileCode;
import dev.moon.hotwire.seam.Games;
import dev.moon.hotwire.ui.ImportStep;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.ModScreen;
import dev.moon.hotwire.ui.ModScreenGame;
import dev.moon.hotwire.ui.ProfileOffer.State;
import dev.moon.hotwire.ui.ProfileOffer;
import dev.moon.hotwire.ui.TakenProfile;
import dev.moon.hotwire.ui.widgets.Kit;
import dev.moon.hotwire.ui.widgets.Line;
import dev.moon.hotwire.ui.widgets.Palette;
import dev.moon.hotwire.ui.widgets.Part;
import dev.moon.hotwire.ui.widgets.Sheet;
import dev.moon.hotwire.ui.widgets.TextField;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/** Makes a profile out of a friend's code: shows what is in it, gets what is missing and saves it. */
public final class ImportPanel extends Sheet {
    private static final int LIST_TALL = 120;
    private static final int MOST_NAMED = 12;
    private static final int PASTE_KEY = 86;
    private static final int CONTROL = 2;

    private final ModScreen screen;
    private final ModScreenGame game;
    private final Consumer<String> onSwitch;
    private final Runnable onSaved;
    private @Nullable ImportStep shown;
    private boolean underWay;
    private boolean stopping;
    private int asked;

    @SuppressWarnings("this-escape")
    public ImportPanel(ModScreen screen, ModScreenGame game, Consumer<String> onSwitch, Runnable onSaved) {
        super(400, null);
        this.screen = screen;
        this.game = game;
        this.onSwitch = onSwitch;
        this.onSaved = onSaved;
        this.setMark("download");
    }

    /** Opens again what is going on when the screen was closed meanwhile. */
    public void resume() {
        if (this.game.findImportStep() != null) {
            this.follow();
            this.show();
            return;
        }
        // It ended while you played, which a notice said in one line.
        TakenProfile made = this.game.takeImportResult();
        if (made != null) {
            this.fillResult(made);
            this.show();
        }
    }

    public boolean isUnderWay() {
        return this.underWay;
    }

    public void present() {
        if (this.game.findImportStep() != null) {
            this.follow();
        } else if (ProfileCode.read(Games.getNow().readClipboard()) instanceof ProfileCode.Reading.Read read) {
            this.look(read.code());
        } else {
            this.askForCode("");
        }
        this.show();
    }

    private void head(String title, String sub) {
        this.title.set(title);
        this.setSub(sub);
        this.body.clear();
        this.buttons.clear();
    }

    private void askForCode(String wrong) {
        this.asked++;
        this.head(Lang.get("hotwire.import.title"), Lang.get("hotwire.import.sub"));
        if (!wrong.isEmpty()) {
            this.body.with(Kit.text(wrong, Palette.BAD).wrap());
        }
        this.body.with(Kit.text(Lang.get("hotwire.import.how")).wrap());
        this.buttons.with(Kit.space(), this.setLead(Kit.lead(Lang.get("hotwire.import.paste"), this::paste)),
                Kit.push(Lang.get("hotwire.button.cancel"), this::dismiss));
    }

    private void paste() {
        switch (ProfileCode.read(Games.getNow().readClipboard())) {
            case ProfileCode.Reading.Read read -> this.look(read.code());
            case ProfileCode.Reading.Bad bad -> this.askForCode(Lang.get(switch (bad.fault()) {
                case NONE_FOUND -> "hotwire.import.none_found";
                case NOT_WHOLE -> "hotwire.import.not_whole";
                case TOO_NEW -> "hotwire.import.too_new";
            }));
        }
    }

    @SuppressWarnings("FutureReturnValueIgnored")
    private void look(ProfileCode code) {
        int own = ++this.asked;
        this.head(Lang.get("hotwire.import.title_of", nameOf(code.name())), Lang.get("hotwire.import.sub"));
        this.body.with(Kit.dim(Lang.get("hotwire.import.looking")).wrap());
        this.buttons.with(Kit.space(), Kit.push(Lang.get("hotwire.button.cancel"), this::dismiss));
        this.game.lookAtProfile(code).whenComplete((offer, error) -> {
            if (own != this.asked) {
                return;
            }
            if (offer != null) {
                this.fill(offer);
                return;
            }
            Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause()
                    : error;
            this.body.clear().with(Kit.text(Lang.get("hotwire.share.failed", String.valueOf(cause.getMessage())),
                    Palette.BAD).wrap());
            this.buttons.clear().with(Kit.space(), this.setLead(Kit.lead(Lang.get("hotwire.share.again"),
                    () -> this.look(code))), Kit.push(Lang.get("hotwire.button.cancel"), this::dismiss));
        });
    }

    private static String nameOf(String profile) {
        return profile.isEmpty() ? Lang.get("hotwire.profiles.new_name") : profile;
    }

    private void fill(ProfileOffer offer) {
        int missing = offer.find(State.MISSING).size();
        this.head(Lang.get("hotwire.import.title_of", nameOf(offer.name())), Lang.get("hotwire.import.summary",
                offer.mods().size(), offer.find(State.HERE).size()));
        Line list = Kit.column().gap(2);
        offer.mods().forEach(mod -> list.with(this.makeRow(mod)));
        this.body.with(Kit.column(Kit.scroll(list).capAt(LIST_TALL)).pad(4, 4).face(Palette.HAIRLINE));
        String own = this.game.getGameVersion();
        if (!offer.game().isEmpty() && !own.isEmpty() && !offer.game().equals(own)) {
            this.body.with(Kit.text(Lang.get("hotwire.import.other_game", offer.game(), own), Palette.WARN).wrap());
        }
        if (!offer.find(State.NOT_LISTED).isEmpty()) {
            this.body.with(Kit.dim(Lang.get("hotwire.import.ask_friend")).wrap());
        }
        this.buttons.with(Kit.space(), this.setLead(Kit.lead(missing == 0 ? Lang.get("hotwire.import.save")
                : Lang.get("hotwire.import.get", missing), () -> this.take(offer, missing > 0))
                .active(!offer.mods().isEmpty())), Kit.push(Lang.get("hotwire.button.cancel"), this::dismiss));
    }

    private Part makeRow(ProfileOffer.Item mod) {
        String said = Lang.get(switch (mod.state()) {
            case MISSING -> "hotwire.import.missing";
            case NO_VERSION -> "hotwire.import.no_version";
            case GONE -> "hotwire.import.gone";
            case NOT_LISTED -> "hotwire.import.not_listed";
            case HERE -> "hotwire.import.here";
        });
        int ink = switch (mod.state()) {
            case MISSING -> Palette.ACCENT;
            case HERE -> Palette.FAINT;
            default -> Palette.WARN;
        };
        return Kit.row(Kit.picture(() -> mod.id().isEmpty() ? null : this.game.findIcon(mod.id()), mod.name(), 14),
                Kit.text(mod.name(), mod.state() == State.HERE ? Palette.DIM : Palette.TEXT).grow(1),
                Kit.text(said, ink)).gap(6).pad(4, 2).cross(Line.Cross.CENTER);
    }

    private void take(ProfileOffer offer, boolean downloads) {
        Runnable start = () -> {
            this.game.takeProfile(offer);
            this.follow();
            this.show();
        };
        if (downloads) {
            this.screen.runAfterWarning(start);
        } else {
            start.run();
        }
    }

    private void follow() {
        this.underWay = true;
        this.stopping = false;
        this.shown = this.game.findImportStep();
        this.fillStep();
    }

    private void fillStep() {
        ImportStep now = this.shown;
        this.head(Lang.get("hotwire.import.title"), Lang.get(now != null && !now.reopening().isEmpty()
                ? "hotwire.import.waits" : "hotwire.import.running"));
        if (now == null) {
            return;
        }
        if (!now.reopening().isEmpty()) {
            this.body.with(Kit.text(Lang.get("hotwire.import.reopen", String.join(", ", now.reopening()))).wrap());
            this.buttons.with(Kit.space(), Kit.push(Lang.get("hotwire.import.next_start"),
                    () -> this.game.answerImportReopen(false)), this.setLead(Kit.lead(
                    Lang.get("hotwire.import.reopen_now"), () -> this.game.answerImportReopen(true))));
            return;
        }
        this.body.with(Kit.text(now.name().isEmpty() ? Lang.get("hotwire.import.saving")
                : Lang.get("hotwire.import.step", now.at(), now.all(), now.name())).wrap(),
                Kit.meter(() -> now.all() == 0 ? 1 : (now.at() - 0.5) / now.all()));
        this.buttons.with(Kit.push(Lang.get(this.stopping ? "hotwire.import.stopping" : "hotwire.import.stop"), () -> {
            this.stopping = true;
            this.game.stopImport();
            this.fillStep();
        }).active(!this.stopping), Kit.space(), this.setLead(Kit.lead(Lang.get("hotwire.import.hide"),
                this::dismiss)));
    }

    @Override
    public void step(float dt) {
        if (this.underWay && this.open()) {
            ImportStep now = this.game.findImportStep();
            if (now == null) {
                this.underWay = false;
                TakenProfile made = this.game.takeImportResult();
                if (made == null) {
                    this.dismiss();
                } else {
                    this.fillResult(made);
                }
            } else if (!Objects.equals(now, this.shown)) {
                this.shown = now;
                this.fillStep();
            }
        }
        super.step(dt);
    }

    private void fillResult(TakenProfile made) {
        this.head(made.isSaved() ? Lang.get("hotwire.import.saved", made.profile())
                : Lang.get("hotwire.import.not_saved"), "");
        if (!made.added().isEmpty()) {
            this.body.with(Kit.text(made.added().size() > MOST_NAMED
                    ? Lang.get("hotwire.import.added_many", made.added().size())
                    : Lang.get("hotwire.import.added", String.join(", ", made.added())), Palette.ON).wrap());
        }
        if (!made.later().isEmpty()) {
            this.body.with(Kit.text(Lang.get("hotwire.import.later", String.join(", ", made.later())), Palette.WARN)
                    .wrap());
        }
        List<TakenProfile.Problem> problems = made.problems();
        if (!problems.isEmpty()) {
            Line list = Kit.column().gap(4);
            problems.forEach(one -> list.with(Kit.text(Lang.get("hotwire.import.problem", one.name(), one.why()),
                    Palette.BAD).wrap()));
            this.body.with(Kit.scroll(list).capAt(LIST_TALL));
        }
        if (made.isSaved()) {
            this.body.with(Kit.dim(Lang.get("hotwire.import.saved_line")).wrap());
        }
        this.buttons.with(Kit.space());
        if (made.isSaved()) {
            this.buttons.with(this.setLead(Kit.lead(Lang.get("hotwire.profiles.apply", made.profile()),
                    () -> this.onSwitch.accept(made.profile()))));
        }
        this.buttons.with(Kit.push(Lang.get("hotwire.button.done"), this::dismiss));
        this.onSaved.run();
    }

    @Override
    public boolean onKey(int key, int modifiers) {
        if (key == TextField.ESCAPE) {
            this.dismiss();
            return true;
        }
        if (key == PASTE_KEY && (modifiers & CONTROL) != 0 && !this.underWay) {
            this.paste();
            return true;
        }
        return super.onKey(key, modifiers);
    }
}
