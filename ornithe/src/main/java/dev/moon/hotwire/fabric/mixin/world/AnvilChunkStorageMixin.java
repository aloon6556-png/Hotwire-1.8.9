package dev.moon.hotwire.fabric.mixin.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.moon.hotwire.registration.OffModSaves;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.chunk.storage.AnvilChunkStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Group;

@Mixin(AnvilChunkStorage.class)
public abstract class AnvilChunkStorageMixin {
    @Group(name = "writeAsOn")
    @WrapMethod(method = "writeChunkToNbt")
    private void hotwire$writeAsOn(WorldChunk chunk, World world, NbtCompound tag, Operation<Void> original) {
        OffModSaves.run(() -> original.call(chunk, world, tag));
    }

    @Group(name = "readAsOn")
    @WrapMethod(method = "createChunkFromNbt")
    private WorldChunk hotwire$readAsOn(World world, NbtCompound tag, Operation<WorldChunk> original) {
        return OffModSaves.run(() -> original.call(world, tag));
    }
}
