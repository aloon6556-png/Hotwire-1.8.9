package dev.moon.hotwire.ui.panels;

import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.RemovalPlan;
import dev.moon.hotwire.ui.widgets.Canvas;
import dev.moon.hotwire.ui.widgets.Kit;
import dev.moon.hotwire.ui.widgets.Line;
import dev.moon.hotwire.ui.widgets.Palette;
import dev.moon.hotwire.ui.widgets.Sheet;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

public final class DeletePanel extends Sheet {
    private static final int LIST_TALL = 110;

    private final Consumer<List<String>> remove;
    private final Runnable cancel;
    private final Function<String, String> names;
    private final Function<String, Canvas.@Nullable Image> icons;

    public DeletePanel(Consumer<List<String>> remove, Runnable cancel, Function<String, String> names,
            Function<String, Canvas.@Nullable Image> icons) {
        super(360, cancel);
        this.remove = remove;
        this.cancel = cancel;
        this.names = names;
        this.icons = icons;
    }

    public void present(RemovalPlan plan) {
        List<String> asked = plan.asked();
        int count = plan.findAll().size();
        this.setRefused(!plan.refusal().isEmpty());
        this.title.set(asked.size() == 1 ? Lang.get("hotwire.remove.title", this.names.apply(asked.getFirst()))
                : Lang.get("hotwire.remove.title_many", asked.size()));
        this.body.clear();
        this.buttons.clear().with(Kit.space());
        if (!plan.refusal().isEmpty()) {
            this.body.with(Kit.text(plan.refusal()).wrap());
            this.buttons.with(this.setLead(Kit.push(Lang.get("hotwire.button.close"), this.cancel)));
            this.show();
            return;
        }
        this.body.with(Kit.text(Lang.get(count == 1 ? "hotwire.delete.body" : "hotwire.remove.body_many",
                Lang.get(System.getProperty("os.name", "").startsWith("Windows") ? "hotwire.delete.bin"
                        : "hotwire.delete.trash"))).wrap());
        if (!plan.needing().isEmpty()) {
            Line list = Kit.column().gap(4);
            plan.needing().forEach(id -> list.with(Kit.row(Kit.picture(() -> this.icons.apply(id),
                    this.names.apply(id), 12), Kit.text(this.names.apply(id)).grow(1)).gap(6)
                    .cross(Line.Cross.CENTER)));
            this.body.with(Kit.text(Lang.get(asked.size() == 1 ? "hotwire.remove.needing"
                    : "hotwire.remove.needing_many"), Palette.WARN).wrap(),
                    Kit.column(Kit.scroll(list).capAt(LIST_TALL)).pad(8, 6).face(Palette.HAIRLINE));
        }
        if (!plan.atClose().isEmpty()) {
            List<String> later = plan.findAll().stream().filter(plan.atClose()::contains).map(this.names).toList();
            this.body.with(Kit.dim(count == 1 ? Lang.get("hotwire.remove.later")
                    : Lang.get("hotwire.remove.later_some", String.join(", ", later))).wrap());
        }
        this.buttons.with(Kit.push(Lang.get("hotwire.button.cancel"), this.cancel), this.setLead(Kit.lead(count == 1
                ? Lang.get("hotwire.row.remove") : Lang.get("hotwire.remove.confirm_many", count), () -> {
                    this.dismiss();
                    this.remove.accept(asked);
                }).ink(Palette.BAD)));
        this.show();
    }
}
