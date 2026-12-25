package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.registration.RecorderSupport;
import org.jspecify.annotations.Nullable;

/** Writes down which mod added which listener to Ornithe's events. */
public final class EventRecorder {
    private static int unowned;

    private EventRecorder() {
    }

    public static void onAdded(Object event, @Nullable Object listener) {
        if (listener == null) {
            return;
        }
        if (!RecorderSupport.record(listener, new EventRegistration(event, listener))) {
            synchronized (EventRecorder.class) {
                unowned++;
            }
        }
    }

    public static synchronized int countUnowned() {
        return unowned;
    }
}
