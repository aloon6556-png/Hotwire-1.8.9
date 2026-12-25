package dev.moon.hotwire.fabric.version;

import dev.moon.hotwire.config.AtomicFiles;
import dev.moon.hotwire.engine.HotwireEngine;
import dev.moon.hotwire.fabric.HotwireClient;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.8.9: options.txt may be shared with newer versions of the game, as OneClient does it. Those write keys by name, and
 * a few values another way. OneConfig reads and writes the file their way. While it is off this does, in its format:
 * the game would lose its keys at the start, and the newer versions theirs once it has saved. OneConfig only does it
 * for a file it saw being loaded, so one that came on while the game runs leaves the saves to this as well.
 */
public final class SharedOptions {
    private static final Logger LOGGER = LoggerFactory.getLogger(SharedOptions.class);

    private static final String ONECONFIG = "oneconfig";
    private static final String KEY = "key_";
    private static final String KEYBOARD = "key.keyboard.";
    private static final String MOUSE = "key.mouse.";
    private static final String NO_KEY = KEYBOARD + "unknown";
    private static final List<String> BUTTONS = List.of("left", "right", "middle");
    private static final int FIRST_BUTTON = -100;

    // The newer versions' packs stay under the plain names, and 1.8.9's are beside them.
    private static final String OWN = "oneconfig_legacy_";
    private static final List<String> PACKS = List.of("resourcePacks:", "incompatibleResourcePacks:");

    // The options' data versions from which the newer versions write it their way.
    private static final int NAMED_KEYS = 1446;
    private static final int LOWERCASE_LANGUAGE = 816;
    private static final int SMOOTH_LIGHT_ON_OR_OFF = 3214;

    private static final Map<Integer, String> NAMES = new HashMap<>();
    private static final Map<String, Integer> CODES = new HashMap<>();

    private static volatile @Nullable Set<String> ownPacks;

    static {
        name(1, "escape", "1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "minus", "equal", "backspace", "tab", "q",
                "w", "e", "r", "t", "y", "u", "i", "o", "p", "left.bracket", "right.bracket", "enter", "left.control",
                "a", "s", "d", "f", "g", "h", "j", "k", "l", "semicolon", "apostrophe", "grave.accent", "left.shift",
                "backslash", "z", "x", "c", "v", "b", "n", "m", "comma", "period", "slash", "right.shift",
                "keypad.multiply", "left.alt", "space", "caps.lock", "f1", "f2", "f3", "f4", "f5", "f6", "f7", "f8",
                "f9", "f10", "num.lock", "scroll.lock", "keypad.7", "keypad.8", "keypad.9", "keypad.subtract",
                "keypad.4", "keypad.5", "keypad.6", "keypad.add", "keypad.1", "keypad.2", "keypad.3", "keypad.0",
                "keypad.decimal");
        name(87, "f11", "f12");
        name(100, "f13", "f14", "f15", "f16", "f17", "f18");
        name(113, "f19");
        name(141, "keypad.equal");
        name(156, "keypad.enter", "right.control");
        name(161, "world.1", "world.2");
        name(181, "keypad.divide");
        name(183, "print.screen", "right.alt");
        name(197, "pause");
        name(199, "home", "up", "page.up");
        name(203, "left");
        name(205, "right");
        name(207, "end", "down", "page.down", "insert", "delete");
        name(219, "left.win", "right.win", "menu");
        name(309, "f20", "f21", "f22", "f23", "f24", "f25");
    }

    private SharedOptions() {
    }

    private static void name(int first, String... names) {
        for (int i = 0; i < names.length; i++) {
            NAMES.put(first + i, KEYBOARD + names[i]);
            CODES.put(KEYBOARD + names[i], first + i);
        }
    }

    /** The key a saved value stands for, written as 1.8.9 does it or as the newer versions do; null if it is neither. */
    public static @Nullable Integer findKeyCode(String saved) {
        String value = saved.trim();
        if (value.equals(NO_KEY)) {
            return 0;
        }
        if (value.startsWith(MOUSE)) {
            String button = value.substring(MOUSE.length());
            int named = BUTTONS.indexOf(button);
            Integer number = named >= 0 ? Integer.valueOf(named + 1) : findNumber(button);
            return number == null || number < 1 ? null : Integer.valueOf(FIRST_BUTTON + number - 1);
        }
        return value.startsWith(KEYBOARD) ? CODES.get(value) : findNumber(value);
    }

    private static @Nullable Integer findNumber(String value) {
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String nameKey(int code) {
        int button = code - FIRST_BUTTON;
        if (code < 0) {
            return button < 0 ? NO_KEY : MOUSE + (button < BUTTONS.size() ? BUTTONS.get(button) : button + 1);
        }
        return NAMES.getOrDefault(code, NO_KEY);
    }

    // The engine is made after the options are read. Until then what the loader started is on.
    private static boolean isOneConfigOn() {
        HotwireEngine engine = HotwireClient.findEngine();
        return FabricLoader.getInstance().isModLoaded(ONECONFIG) && (engine == null || engine.isOn(ONECONFIG));
    }

    public static void beginLoad(Path file) {
        ownPacks = null;
        if (isOneConfigOn() || !Files.isRegularFile(file)) {
            return;
        }
        try {
            Set<String> own = new HashSet<>();
            for (String line : AtomicFiles.readAllLines(file)) {
                PACKS.stream().filter(packs -> line.startsWith(OWN + packs)).forEach(own::add);
            }
            ownPacks = own;
        } catch (IOException e) {
            LOGGER.warn("[Hotwire] options.txt could not be read ahead, so what newer versions wrote stays unread", e);
        }
    }

    public static @Nullable String readLine(@Nullable String line) {
        Set<String> own = ownPacks;
        if (line == null || own == null) {
            return line;
        }
        if (line.startsWith(OWN)) {
            return line.substring(OWN.length());
        }
        return own.stream().anyMatch(line::startsWith) ? "" : toOwn(line);
    }

    private static String toOwn(String line) {
        if (line.startsWith(KEY)) {
            int value = line.lastIndexOf(':') + 1;
            Integer code = findKeyCode(line.substring(value));
            return code == null ? line : line.substring(0, value) + code;
        }
        if (line.startsWith("lang:")) {
            int region = line.lastIndexOf('_') + 1;
            return region == 0 ? line : line.substring(0, region) + line.substring(region).toUpperCase(Locale.ROOT);
        }
        return line.startsWith("renderClouds:") ? line.replace("\"", "") : line;
    }

    /** The lines a save is about to replace, or null if no newer version wrote them. */
    public static @Nullable List<String> beginSave(Path file) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            List<String> before = AtomicFiles.readAllLines(file);
            return findVersion(before) < NAMED_KEYS ? null : before;
        } catch (IOException e) {
            LOGGER.warn("[Hotwire] options.txt could not be read before this save", e);
            return null;
        }
    }

    public static void endSave(Path file, @Nullable List<String> before) {
        if (before == null) {
            return;
        }
        int version = findVersion(before);
        try {
            List<String> written = AtomicFiles.readAllLines(file);
            if (written.stream().noneMatch(SharedOptions::isOwnKey)) {
                return;
            }
            List<String> lines = new ArrayList<>();
            for (String line : written) {
                lines.add(isPacks(line) ? OWN + line : toNewer(line, version));
            }
            before.stream().filter(SharedOptions::isPacks).forEach(lines::add);
            AtomicFiles.writeUnforced(file, String.join(System.lineSeparator(), lines) + System.lineSeparator());
        } catch (IOException e) {
            LOGGER.warn("[Hotwire] options.txt could not be written the way newer versions read it", e);
        }
    }

    private static boolean isOwnKey(String line) {
        return line.startsWith(KEY) && findNumber(line.substring(line.lastIndexOf(':') + 1)) != null;
    }

    private static boolean isPacks(String line) {
        return PACKS.stream().anyMatch(line::startsWith);
    }

    private static int findVersion(List<String> lines) {
        for (String line : lines) {
            if (line.startsWith("version:")) {
                Integer version = findNumber(line.substring("version:".length()).trim());
                return version == null ? 0 : version;
            }
        }
        return 0;
    }

    private static String toNewer(String line, int version) {
        int value = (line.startsWith(KEY) ? line.lastIndexOf(':') : line.indexOf(':')) + 1;
        Integer number = findNumber(line.substring(value));
        if (line.startsWith(KEY) && number != null) {
            return line.substring(0, value) + nameKey(number);
        }
        if (line.startsWith("lang:") && version >= LOWERCASE_LANGUAGE) {
            return line.toLowerCase(Locale.ROOT);
        }
        if (line.startsWith("ao:") && version >= SMOOTH_LIGHT_ON_OR_OFF && number != null) {
            return "ao:" + (number != 0);
        }
        return line;
    }
}
