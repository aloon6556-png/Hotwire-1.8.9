package dev.moon.hotwire.ui.panels;

import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.ModScreen;
import dev.moon.hotwire.ui.widgets.Kit;
import dev.moon.hotwire.ui.widgets.Line;
import dev.moon.hotwire.ui.widgets.Palette;
import dev.moon.hotwire.ui.widgets.Part;
import dev.moon.hotwire.update.UpdateMethod;
import dev.moon.hotwire.update.UpdatePreview;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

public final class UpdatePanel extends JarSheet<UpdatePreview> {
    /** Why another jar of a mod goes in, as its words are not the same. */
    public enum Reason {
        UPDATE("hotwire.update"), GO_BACK("hotwire.go_back"), OTHER_COPY("hotwire.other_copy");

        private final String words;

        Reason(String words) {
            this.words = words;
        }

        private String get(String end) {
            return Lang.get(this.words + end);
        }
    }

    private static final int MOST_LINES = 8;
    private static final int CARD = 0x14FFFFFF;

    private final BiConsumer<Path, UpdateMethod> onUpdate;
    private Reason reason = Reason.UPDATE;

    @SuppressWarnings("this-escape")
    public UpdatePanel(BiConsumer<Path, UpdateMethod> onUpdate, Runnable onChange, Runnable onCancel) {
        super(420, onChange, onCancel);
        this.onUpdate = onUpdate;
        this.setMark(ModScreen.Icons.UPDATES, null);
    }

    @Override
    public void read(Path jar, CompletableFuture<UpdatePreview> dryRun, boolean picked) {
        this.read(jar, dryRun, picked, Reason.UPDATE);
    }

    public void read(Path jar, CompletableFuture<UpdatePreview> dryRun, boolean picked, Reason why) {
        this.reason = why;
        super.read(jar, dryRun, picked);
    }

    @Override
    protected UpdatePreview makeFailed(Throwable cause) {
        return new UpdatePreview.Unreadable(this.getFileName());
    }

    @Override
    protected void fill(UpdatePreview preview, Path jar) {
        this.setRefused(!(preview instanceof UpdatePreview.Ready));
        this.body.clear();
        switch (preview) {
            case UpdatePreview.Ready ready -> this.fillReady(ready, jar);
            case UpdatePreview.SameVersion same -> this.refuse(same.name(),
                    Lang.get("hotwire.update.same_version", same.name(), same.version()));
            case UpdatePreview.Unreadable unreadable -> this.refuse(unreadable.fileName(),
                    Lang.get("hotwire.update.unreadable"));
            case UpdatePreview.Refused refused -> this.refuse(refused.name(), refused.reason());
        }
    }

    private void refuse(String name, String why) {
        this.title.set(this.reason.get(".lead.refused") + name).ink(Palette.BAD);
        this.body.with(Kit.text(why).wrap());
        this.setButtons(null);
    }

    private void fillReady(UpdatePreview.Ready ready, Path jar) {
        boolean now = ready.method() == UpdateMethod.IN_PLACE;
        this.title.set(this.reason.get(".lead.update") + ready.name()).ink(Palette.TEXT);

        this.body.with(makeCard(ready, Lang.get("hotwire.update.installed"), ready.installedVersion(), Palette.BAD),
                Kit.row(Kit.space(), Kit.dim("↓"), Kit.space()),
                makeCard(ready, ready.fileName(), ready.newVersion(), Palette.GOOD), new Part().height(2),
                Kit.text(this.reason.get(now ? ".when.now" : ".when.restart"),
                        now ? Palette.ON : Palette.BAD).wrap());
        if (this.reason == Reason.GO_BACK) {
            this.body.with(Kit.dim(Lang.get("hotwire.go_back.not_offered", ready.installedVersion())).wrap());
        }
        List<String> lines = ready.lines();

        boolean more = lines.size() > MOST_LINES;
        lines.subList(0, more ? MOST_LINES - 1 : lines.size()).forEach(line -> this.body.with(Kit.dim(line).wrap()));
        if (more) {
            this.body.with(Kit.dim(Lang.get("hotwire.panel.more_in_log")));
        }
        this.setButtons(Kit.lead(this.reason.get(now ? ".button.now" : ".button.restart"),
                () -> this.onUpdate.accept(jar, ready.method())));
    }

    private static Part makeCard(UpdatePreview.Ready ready, String source, String version, int ink) {
        return Kit.row(new Kit.Fill(ink).width(2), Kit.row(Kit.picture(ready::icon, ready.name(), 24),
                Kit.column(Kit.text(ready.name()), Kit.dim(source)).gap(3).grow(1), Kit.text(version, ink)).gap(8)
                .pad(8, 6).cross(Line.Cross.CENTER).grow(1)).cross(Line.Cross.STRETCH).face(CARD);
    }
}
