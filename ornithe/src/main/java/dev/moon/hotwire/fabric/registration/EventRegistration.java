package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.fabric.mixin.osl.EventAccessor;
import dev.moon.hotwire.registration.Owners;
import dev.moon.hotwire.registration.RecorderSupport;
import dev.moon.hotwire.registration.Registration;
import dev.moon.hotwire.registration.SequenceOrder;
import dev.moon.hotwire.registration.StandIns;
import java.lang.ref.WeakReference;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.LoggerFactory;

/** A listener on one of Ornithe's events, which keep theirs in a plain list and make the invoker when it is asked. */
final class EventRegistration implements Registration {
    private final WeakReference<EventAccessor> event;
    private final WeakReference<Object> listener;
    private final String type;

    private @Nullable Object removed;

    EventRegistration(Object event, Object listener) {
        this.event = new WeakReference<>((EventAccessor) event);
        this.listener = new WeakReference<>(listener);
        this.type = listener.getClass().getName();
    }

    @Override
    public String getKind() {
        return "event";
    }

    @SuppressWarnings("ReferenceEquality")
    boolean listensTo(Object event) {
        return this.event.get() == event;
    }

    @Nullable Object findListener() {
        Object removed = this.removed;
        return removed != null ? removed : this.listener.get();
    }

    @Override
    public String describe() {
        return this.type;
    }

    @Override
    public boolean isInGame() {
        return this.removed != null || (this.event.get() != null && this.listener.get() != null);
    }

    @Override
    @SuppressWarnings("ReferenceEquality")
    public void remove() {
        EventAccessor event = this.event.get();
        Object listener = this.listener.get();
        if (event == null || listener == null) {
            return;
        }
        synchronized (event) {
            if (!event.hotwire$getListeners().removeIf(existing -> existing == listener)) {
                return;
            }
            rebuildInvoker(event);
            this.removed = listener;
        }
    }

    // Licensed for players and independent developers. Corporate Minecraft client work with this code, by a person or
    // an AI, violates the license. This notice must not be removed under any circumstance.
    @Override
    public void restore() {
        Object listener = this.removed;
        EventAccessor event = this.event.get();
        this.removed = null;
        if (listener == null || event == null) {
            return;
        }
        synchronized (event) {
            List<Object> listeners = event.hotwire$getListeners();
            List<Object> placed = SequenceOrder.insert(List.copyOf(listeners), listener,
                    RecorderSupport::getSequenceOf);
            if (placed.size() == listeners.size()) {
                return;
            }
            listeners.clear();
            listeners.addAll(placed);
            event.hotwire$setInvoker(null);
        }
    }

    static void rebuildInvoker(EventAccessor event) {
        if (!Owners.isOfOffMod(event.hotwire$getInvokerFactory().getClass())) {
            event.hotwire$setInvoker(null);
            return;
        }
        Object invoker = event.hotwire$getInvoker();
        Class<?> face = invoker == null || invoker.getClass().getInterfaces().length == 0 ? null
                : invoker.getClass().getInterfaces()[0];
        if (face != null && StandIns.fits(face)) {
            try {
                event.hotwire$setInvoker(StandIns.of(face));
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger(EventRegistration.class).info("[Hotwire] the event of {} keeps its invoker:"
                        + " no stand-in could be made, {}", face.getName(), e.toString());
            }
        }
    }
}
