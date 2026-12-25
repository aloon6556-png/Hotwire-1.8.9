package dev.moon.hotwire.fabric;

import dev.moon.hotwire.engine.HotwireEngine;
import dev.moon.hotwire.engine.WorldContentRecord;
import dev.moon.hotwire.fabric.registration.WorldContent;
import dev.moon.hotwire.fabric.version.Saves;
import dev.moon.hotwire.ui.Lang;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Formatting;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class WorldLossWarning extends ConfirmScreen {
    private static final Logger LOGGER = LoggerFactory.getLogger(WorldLossWarning.class);
    private static volatile @Nullable String allowed;

    private static final int ABOVE_BUTTONS = 28;
    private static final int UNDERSTOOD = 2;

    private boolean understood;

    private WorldLossWarning(Consumer<Boolean> answer, String title, String text) {
        super((open, id) -> answer.accept(open), title, text, Lang.get("hotwire.world_loss.open"),
                Lang.get("hotwire.world_loss.back"), 0);
    }

    // 1.8.9 has no checkbox, so a button that says whether it is ticked opens the way to the other one.
    @Override
    public void init() {
        this.buttons.clear();
        super.init();
        ButtonWidget open = this.buttons.get(0);
        open.active = this.understood;
        this.buttons.add(new ButtonWidget(UNDERSTOOD, (this.width - 200) / 2, open.y - ABOVE_BUTTONS,
                this.sayUnderstood()));
    }

    private String sayUnderstood() {
        return (this.understood ? "[x] " : "[ ] ") + Lang.get("hotwire.world_loss.understand");
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (button.id == UNDERSTOOD) {
            this.understood = !this.understood;
            button.message = this.sayUnderstood();
            this.buttons.get(0).active = this.understood;
            return;
        }
        super.buttonClicked(button);
    }

    public static void allowOnce(String level) {
        allowed = level;
    }

    public static void endAllowance(String level) {
        if (level.equals(allowed)) {
            allowed = null;
        }
    }

    public static boolean isAsking(String level) {
        if (level.equals(allowed)) {
            allowed = null;
            return false;
        }

        Minecraft client = Minecraft.getInstance();
        HotwireEngine engine = HotwireClient.findEngine();
        FabricLoader loader = FabricLoader.getInstance();

        List<String> older = engine == null ? List.of() : engine.findRunningOlder();
        if (!older.isEmpty()) {
            LOGGER.info("[Hotwire] the world {} waits for the player: this start runs older versions of {}", level,
                    older);
            Screen from = ModViews.openScreen();
            ModViews.show(new WorldLossWarning(open -> {
                if (!open) {
                    ModViews.show(from);
                    return;
                }
                LOGGER.info("[Hotwire] the player opened {} anyway, with older versions of {}", level, older);
                allowOnce(level);
                client.startGame(level, Saves.findName(level), null);
            }, Formatting.RED + Lang.get("hotwire.world_older.title"),
                    Lang.get("hotwire.world_older.text", String.join("\n", older))));
            return true;
        }
        Path world = Saves.findFolder().resolve(level);

        Predicate<String> on = id -> WorldContentNotes.isThere(id, engine);
        List<WorldContentRecord.Entry> missing = WorldContentRecord.findMissing(world,
                id -> on.test(id) && !WorldContent.findNoted(List.of(id)).isEmpty());
        if (missing.isEmpty()) {
            return false;
        }
        List<String> lines = missing.stream().map(one -> Lang.get(on.test(one.id()) ? "hotwire.world_loss.mod_empty"
                : loader.isModLoaded(one.id()) ? "hotwire.world_loss.mod_off" : "hotwire.world_loss.mod_gone",
                one.name())).toList();
        LOGGER.info("[Hotwire] the world {} holds content of mods not on now, so its open waits for the player: {}",
                level, String.join(", ", lines));
        Screen back = ModViews.openScreen();
        ModViews.show(new WorldLossWarning(open -> {
            if (!open) {
                ModViews.show(back);
                return;
            }

            WorldContentRecord.History history = WorldContentNotes.openHistory(level);
            missing.forEach(one -> history.add("x", one, "opened anyway without it"));
            LOGGER.info("[Hotwire] the player opened {} anyway, without {}", level, String.join(", ", lines));
            allowOnce(level);
            client.startGame(level, Saves.findName(level), null);
        }, Formatting.RED + Lang.get("hotwire.world_loss.title"),
                Lang.get("hotwire.world_loss.text", String.join("\n", lines))));
        return true;
    }

    public static boolean isShown(@Nullable Screen screen) {
        return screen instanceof WorldLossWarning;
    }
}
