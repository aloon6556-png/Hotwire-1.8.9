package dev.moon.hotwire.registration;

import dev.moon.hotwire.redefine.FieldSlots;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Type;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Mods keep the world they drew last in a static until they draw the next one. All that lives in it would count as
// alive, and make a mod look as if only a restart could change it.
final class LeftWorldStatics {
    private static final Logger LOGGER = LoggerFactory.getLogger(LeftWorldStatics.class);

    private LeftWorldStatics() {
    }

    static List<FieldSlots.Slot> find(Class<?>[] loaded, Predicate<Class<?>> isInitialized,
            Function<String, byte @Nullable []> originalBytes, Predicate<Object> isOfLeftWorld) {
        List<FieldSlots.Slot> found = new ArrayList<>();
        for (Class<?> type : loaded) {
            if (Owners.findModOf(type) == null || !isInitialized.test(type)) {
                continue;
            }
            for (FieldSlots.Slot field : Fields.getReferenceFields(type, true)) {
                try {
                    Object value = field.get(null);
                    if (value == null || !isOfLeftWorld.test(value)) {
                        continue;
                    }
                    byte[] original = originalBytes.apply(Type.getInternalName(type));
                    if (!Modifier.isFinal(field.getModifiers()) && original != null && ClassFileSummary.startsEmpty(
                            original, field.getName(), field.getType().descriptorString())) {
                        found.add(field);
                    } else {
                        LOGGER.info("[Hotwire] {} keeps the world that was left: it is never empty", field);
                    }
                } catch (IllegalAccessException | RuntimeException | LinkageError e) {
                    LOGGER.debug("[Hotwire] {} could not be asked for the world that was left", field, e);
                }
            }
        }
        return found;
    }
}
