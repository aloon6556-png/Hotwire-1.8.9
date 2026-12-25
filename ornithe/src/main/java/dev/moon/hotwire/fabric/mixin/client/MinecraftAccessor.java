package dev.moon.hotwire.fabric.mixin.client;

import java.util.List;
import java.util.Queue;
import java.util.concurrent.FutureTask;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resource.model.ModelManager;
import net.minecraft.client.resource.pack.ResourcePack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Accessor("tasks")
    Queue<FutureTask<?>> hotwire$getTasks();

    @Accessor("modelManager")
    @Nullable ModelManager hotwire$getModelManager();

    @Accessor("requiredResourcePacks")
    List<ResourcePack> hotwire$getRequiredPacks();
}
