package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.config.OptionLines;
import dev.moon.hotwire.fabric.mixin.client.options.KeyBindingAccessor;
import dev.moon.hotwire.registration.RecorderSupport;
import dev.moon.hotwire.registration.Registration;
import dev.moon.hotwire.registration.SequenceOrder;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;

public final class KeyBindingRegistration implements Registration {
    private final KeyBinding binding;
    private boolean listed;

    KeyBindingRegistration(KeyBinding binding) {
        this.binding = binding;
    }

    @Override
    public String getKind() {
        return "key binding";
    }

    @Override
    public String describe() {
        return this.binding.getName();
    }

    @Override
    @SuppressWarnings("ReferenceEquality")
    public void remove() {
        List<KeyBinding> all = KeyBindingAccessor.hotwire$getAll();
        synchronized (all) {
            if (!all.removeIf(key -> key == this.binding)) {
                return;
            }
            GameOptions options = KeyBindingRecorder.findOptions();
            this.listed = options != null && KeyBindingRecorder.isListed(options, this.binding);
            if (this.listed) {
                OptionLines.keep("key_" + this.binding.getName(), Integer.toString(this.binding.getKeyCode()));
                KeyBindingRecorder.list(options, Arrays.stream(options.keyBindings)
                        .filter(key -> key != this.binding).toList());
            }
            if (options != null) {
                KeyBindingRecorder.dropEmptyCategory(options, this.binding.getCategory());
            }
            KeyBinding.resetMapping();
        }
    }

    @Override
    @SuppressWarnings("ReferenceEquality")
    public void restore() {
        List<KeyBinding> all = KeyBindingAccessor.hotwire$getAll();
        synchronized (all) {
            if (all.stream().anyMatch(key -> key == this.binding)) {
                return;
            }
            // The game reads this list from its end, so the last of two keys on one button is the one that works.
            all.add(this.binding);
            GameOptions options = KeyBindingRecorder.findOptions();
            if (this.listed && options != null && !KeyBindingRecorder.isListed(options, this.binding)) {
                KeyBindingRecorder.list(options, SequenceOrder.insert(List.of(options.keyBindings), this.binding,
                        KeyBindingRegistration::findPlace));
            }
            KeyBindingAccessor.hotwire$getCategories().add(this.binding.getCategory());
            KeyBinding.resetMapping();
        }
    }

    // The game's own keys are in no journal, and stand before every mod's.
    private static long findPlace(KeyBinding key) {
        long sequence = RecorderSupport.getSequenceOf(key);
        return sequence == Long.MAX_VALUE ? Long.MIN_VALUE : sequence;
    }
}
