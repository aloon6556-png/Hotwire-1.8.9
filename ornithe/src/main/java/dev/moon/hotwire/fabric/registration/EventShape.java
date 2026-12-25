package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.fabric.mixin.osl.EventAccessor;
import net.ornithemc.osl.core.api.events.Event;
import org.jspecify.annotations.Nullable;

/** Whether Ornithe's events are the ones Hotwire knows how to take a listener out of. */
public final class EventShape {
    private EventShape() {
    }

    public static @Nullable String findFault() {
        return EventAccessor.class.isAssignableFrom(Event.class) ? null
                : "Ornithe's events were loaded without Hotwire's changes to them";
    }
}
