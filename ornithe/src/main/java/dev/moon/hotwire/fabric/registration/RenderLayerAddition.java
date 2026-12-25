package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.registration.Registration;
import java.lang.ref.WeakReference;
import java.util.List;
import net.minecraft.client.render.entity.layer.EntityRenderLayer;
import org.jspecify.annotations.Nullable;

final class RenderLayerAddition implements Registration {
    private final WeakReference<List<EntityRenderLayer<?>>> layers;
    private final WeakReference<EntityRenderLayer<?>> before;
    private final WeakReference<EntityRenderLayer<?>> layer;
    private final String name;

    private @Nullable EntityRenderLayer<?> out;

    RenderLayerAddition(List<EntityRenderLayer<?>> layers, @Nullable EntityRenderLayer<?> before, EntityRenderLayer<?> layer) {
        this.layers = new WeakReference<>(layers);
        this.before = new WeakReference<>(before);
        this.layer = new WeakReference<>(layer);
        this.name = layer.getClass().getName();
    }

    @Override
    public String getKind() {
        return "render layer";
    }

    @Override
    public String describe() {
        return this.name;
    }

    @Override
    public void remove() {
        List<EntityRenderLayer<?>> list = this.layers.get();
        EntityRenderLayer<?> mine = this.layer.get();
        int at = list == null || mine == null ? -1 : indexOf(list, mine);
        if (list != null && at >= 0) {
            list.remove(at);
            this.out = mine;
        }
    }

    @Override
    public void restore() {
        List<EntityRenderLayer<?>> list = this.layers.get();
        EntityRenderLayer<?> mine = this.out == null ? this.layer.get() : this.out;
        this.out = null;
        if (list == null || mine == null || indexOf(list, mine) >= 0) {
            return;
        }
        EntityRenderLayer<?> lead = this.before.get();
        int at = lead == null ? -1 : indexOf(list, lead);
        list.add(at + 1, mine);
    }

    @Override
    public boolean isInGame() {
        List<EntityRenderLayer<?>> list = this.layers.get();
        EntityRenderLayer<?> mine = this.layer.get();
        return list != null && mine != null && indexOf(list, mine) >= 0;
    }

    @SuppressWarnings("ReferenceEquality")
    static int indexOf(List<EntityRenderLayer<?>> layers, EntityRenderLayer<?> layer) {
        for (int i = 0; i < layers.size(); i++) {
            if (layers.get(i) == layer) {
                return i;
            }
        }
        return -1;
    }
}
