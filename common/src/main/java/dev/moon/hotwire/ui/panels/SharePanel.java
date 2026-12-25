package dev.moon.hotwire.ui.panels;

import dev.moon.hotwire.seam.Games;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.SharedProfile;
import dev.moon.hotwire.ui.widgets.Kit;
import dev.moon.hotwire.ui.widgets.Line;
import dev.moon.hotwire.ui.widgets.Palette;
import dev.moon.hotwire.ui.widgets.Sheet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Function;

/** Gives the player the code of a profile, and says which of its mods a friend can't get by it. */
public final class SharePanel extends Sheet {
    private static final int SHOWN_LETTERS = 44;

    private final Function<String, CompletableFuture<SharedProfile>> share;
    private String profile = "";
    // Counts the questions, so that a late answer isn't taken for the one that is waited for.
    private int asked;

    public SharePanel(Function<String, CompletableFuture<SharedProfile>> share) {
        super(360, null);
        this.share = share;
        this.setMark("link");
        this.setSub(Lang.get("hotwire.share.sub"));
    }

    public void present(String name) {
        this.profile = name;
        this.title.set(Lang.get("hotwire.share.title", name));
        this.ask();
        this.show();
    }

    @SuppressWarnings("FutureReturnValueIgnored")
    private void ask() {
        int own = ++this.asked;
        this.body.clear().with(Kit.dim(Lang.get("hotwire.share.looking")).wrap());
        this.buttons.clear().with(Kit.space(), Kit.push(Lang.get("hotwire.button.done"), this::dismiss));
        this.share.apply(this.profile).whenComplete((made, error) -> {
            if (own == this.asked && made != null) {
                this.fill(made, false);
            } else if (own == this.asked) {
                this.fail(error);
            }
        });
    }

    private void fail(Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause()
                : error;
        this.body.clear().with(Kit.text(Lang.get("hotwire.share.failed", String.valueOf(cause.getMessage())),
                Palette.BAD).wrap());
        this.buttons.clear().with(Kit.space(), this.setLead(Kit.lead(Lang.get("hotwire.share.again"), this::ask)),
                Kit.push(Lang.get("hotwire.button.done"), this::dismiss));
    }

    private void fill(SharedProfile made, boolean copied) {
        String code = made.code();
        boolean isEmpty = made.mods() == 0;
        this.body.clear();
        if (isEmpty) {
            this.body.with(Kit.dim(Lang.get("hotwire.share.empty")).wrap());
        } else {
            String shown = code.length() > SHOWN_LETTERS ? code.substring(0, SHOWN_LETTERS) + "..." : code;
            this.body.with(Kit.row(Kit.text(shown, Palette.ACCENT).grow(1)).pad(8, 8).cross(Line.Cross.CENTER)
                    .face(Palette.HAIRLINE), Kit.text(Lang.get("hotwire.share.count", made.mods(), code.length()))
                    .wrap());
        }
        if (!made.normal().isEmpty()) {
            this.body.with(Kit.dim(Lang.get("hotwire.share.normal", String.join(", ", made.normal()))).wrap());
        }
        if (!made.unlisted().isEmpty()) {
            this.body.with(Kit.text(Lang.get("hotwire.share.unlisted", String.join(", ", made.unlisted())),
                    Palette.WARN).wrap());
        }
        this.buttons.clear().with(Kit.space(), this.setLead(Kit.lead(Lang.get(copied ? "hotwire.share.copied"
                : "hotwire.share.copy"), () -> {
                    Games.getNow().copyToClipboard(code);
                    this.fill(made, true);
                }).active(!isEmpty)), Kit.push(Lang.get("hotwire.button.done"), this::dismiss));
    }
}
