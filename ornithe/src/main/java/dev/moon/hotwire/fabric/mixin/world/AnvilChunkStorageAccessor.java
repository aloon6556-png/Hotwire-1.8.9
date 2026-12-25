package dev.moon.hotwire.fabric.mixin.world;

import java.util.Map;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.storage.AnvilChunkStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AnvilChunkStorage.class)
public interface AnvilChunkStorageAccessor {
    @Accessor("chunkSaveQueue")
    Map<ChunkPos, NbtCompound> hotwire$getSaveQueue();
}
