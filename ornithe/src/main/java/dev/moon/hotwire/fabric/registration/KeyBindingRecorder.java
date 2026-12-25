package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.config.OptionLines;
import dev.moon.hotwire.fabric.mixin.client.options.KeyBindingAccessor;
import dev.moon.hotwire.fabric.version.SharedOptions;
import dev.moon.hotwire.registration.RecorderSupport;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import net.ornithemc.osl.keybinds.api.KeyBindingRegistry;
import net.ornithemc.osl.keybinds.impl.KeybindRegistryImpl;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Writes down whose a key is as it is made, and gives one made after the start its saved line. */
public final class KeyBindingRecorder {
    private static final Logger LOGGER = LoggerFactory.getLogger(KeyBindingRecorder.class);

    /** What a mod added live registers its keys with, as Ornithe hands one to those there at the start. */
    static final KeyBindingRegistry LATE = new KeyBindingRegistry() {
        @Override
        public KeyBinding register(String name, int defaultKeyCode, String category) {
            return KeybindRegistryImpl.register(name, defaultKeyCode, category);
        }

        @Override
        public KeyBinding register(KeyBinding keybind) {
            return KeybindRegistryImpl.register(keybind);
        }
    };

    private KeyBindingRecorder() {
    }

    public static void onMade(KeyBinding binding) {
        GameOptions options = findOptions();
        if (options != null) {
            applySaved(binding, options);
        }
        // The game makes its own keys with no mod below them, and those are not noted.
        if (options != null || RecorderSupport.findOwner() != null) {
            RecorderSupport.record(binding, new KeyBindingRegistration(binding));
        }
    }

    // Set once the options are built, which is after the keys of the start are made.
    static @Nullable GameOptions findOptions() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft == null ? null : minecraft.options;
    }

    private static void applySaved(KeyBinding binding, GameOptions options) {
        OptionLines.seedIfNeeded(Minecraft.getInstance().gameDir.toPath().resolve("options.txt"));
        String saved = OptionLines.find("key_" + binding.getName());
        if (saved == null) {
            return;
        }
        Integer code = SharedOptions.findKeyCode(saved);
        if (code == null) {
            LOGGER.info("[Hotwire] the saved key of {} is not one the game knows, so it keeps its default: {}",
                    binding.getName(), saved);
            return;
        }
        binding.setKeyCode(code);
        KeyBinding.resetMapping();
    }

    @SuppressWarnings("ReferenceEquality")
    static boolean isListed(GameOptions options, KeyBinding binding) {
        return Arrays.stream(options.keyBindings).anyMatch(key -> key == binding);
    }

    // The game's own keys first and the mods' after them, as they came.
    static void list(GameOptions options, List<KeyBinding> all) {
        options.keyBindings = all.toArray(KeyBinding[]::new);
    }

    // 1.8.9: the Controls menu keeps a row for every category the game knows, and draws them all: one without a key
    // left in it stays empty and crashes the menu.
    static void dropEmptyCategory(GameOptions options, String category) {
        if (Arrays.stream(options.keyBindings).noneMatch(key -> key.getCategory().equals(category))) {
            KeyBindingAccessor.hotwire$getCategories().remove(category);
        }
    }
}
