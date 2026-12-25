package dev.moon.hotwire.fabric;

import dev.moon.hotwire.engine.LoadedMods;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.ui.Lang;
import net.minecraft.text.Formatting;
import net.minecraft.text.LiteralText;

public final class UpdateChat {
    private UpdateChat() {
    }

    public static void show(String newer) {
        sendLine("hotwire.self_update.chat", newer);
    }

    public static void showReady(String version) {
        sendLine("hotwire.self_update.ready_chat", version);
    }

    public static void showUrgent(String newer) {
        sendLine("hotwire.self_update.urgent_chat", newer);
    }

    // The chat of 1.8.9 knows sixteen colors, so the line is in the one nearest to Hotwire's own.
    private static void sendLine(String key, String newer) {
        if (Spellings.findPlayer() == null) {
            return;
        }
        LiteralText line = new LiteralText(Lang.get(key, stripBuild(newer),
                stripBuild(LoadedMods.findVersion("hotwire", "?"))));
        line.getStyle().setColor(Formatting.GOLD).setClickEvent(Spellings.makeCommandClick("/hotwire"));
        Spellings.tellPlayer(line);
    }

    private static String stripBuild(String version) {
        int build = version.indexOf('+');
        return build > 0 ? version.substring(0, build) : version;
    }
}
