package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.registration.RecorderSupport;
import java.util.List;
import net.minecraft.client.render.entity.layer.EntityRenderLayer;

public final class RenderLayerRecorder {
    private RenderLayerRecorder() {
    }

    public static void onAdded(List<EntityRenderLayer<?>> layers, EntityRenderLayer<?> layer) {
        if (RecorderSupport.isFirst(layer)) {
            int at = RenderLayerAddition.indexOf(layers, layer);
            RecorderSupport.record(layer, new RenderLayerAddition(layers, at > 0 ? layers.get(at - 1) : null, layer));
        }
    }
}
