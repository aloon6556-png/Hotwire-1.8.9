package dev.moon.hotwire.fabric.mixin.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.moon.hotwire.registration.OffModSaves;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Group;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Group(name = "saveAsOn")
    @WrapMethod(method = "writeNbtWithoutId")
    private void hotwire$saveAsOn(NbtCompound tag, Operation<Void> original) {
        OffModSaves.run(() -> original.call(tag));
    }

    @Group(name = "loadAsOn")
    @WrapMethod(method = "readNbt")
    private void hotwire$loadAsOn(NbtCompound tag, Operation<Void> original) {
        OffModSaves.run(() -> original.call(tag));
    }
}
