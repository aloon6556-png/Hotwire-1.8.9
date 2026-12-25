package dev.moon.hotwire.fabric.mixin.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.moon.hotwire.registration.OffModSaves;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Group;

// Its saving is each block's own method, so that is run as on by what asks for it: the chunk's save.
@Mixin(BlockEntity.class)
public abstract class BlockEntityMixin {
    @Group(name = "loadAsOn")
    @WrapMethod(method = "fromNbt")
    private static BlockEntity hotwire$loadAsOn(NbtCompound tag, Operation<BlockEntity> original) {
        return OffModSaves.run(() -> original.call(tag));
    }
}
