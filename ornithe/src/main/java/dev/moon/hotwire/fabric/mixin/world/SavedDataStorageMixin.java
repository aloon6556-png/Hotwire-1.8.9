package dev.moon.hotwire.fabric.mixin.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.moon.hotwire.registration.OffModSaves;
import net.minecraft.world.saveddata.SavedData;
import net.minecraft.world.storage.SavedDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Group;

@Mixin(SavedDataStorage.class)
public abstract class SavedDataStorageMixin {
    @Group(name = "loadAsOn")
    @WrapMethod(method = "load")
    private SavedData hotwire$loadAsOn(Class<? extends SavedData> type, String id, Operation<SavedData> original) {
        return OffModSaves.run(() -> original.call(type, id));
    }

    @Group(name = "saveAsOn")
    @WrapMethod(method = "save(Lnet/minecraft/world/saveddata/SavedData;)V")
    private void hotwire$saveAsOn(SavedData data, Operation<Void> original) {
        OffModSaves.run(() -> original.call(data));
    }
}
