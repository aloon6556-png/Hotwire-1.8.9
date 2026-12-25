package dev.moon.hotwire.fabric.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.moon.hotwire.engine.CrashGuard;
import dev.moon.hotwire.switching.CrashPolicy;
import net.minecraft.entity.Entity;
import net.minecraft.util.Tickable;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// One loop ticks everything of a world: what threw is passed over, and the others go on.
@Mixin(World.class)
public abstract class WorldMixin {
    @WrapOperation(method = "tickEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/World;tickEntity(Lnet/minecraft/entity/Entity;)V"), require = 0)
    @SuppressWarnings("checkstyle:IllegalCatch")
    private void hotwire$catchEntityThrow(World world, Entity entity, Operation<Void> original) {
        try {
            original.call(world, entity);
        } catch (RuntimeException | Error e) {
            if (!CrashGuard.handle(e, CrashPolicy.Site.ENTITY)) {
                throw e;
            }
        }
    }

    @WrapOperation(method = "tickEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/Entity;tick()V"), require = 0)
    @SuppressWarnings("checkstyle:IllegalCatch")
    private void hotwire$catchGlobalEntityThrow(Entity entity, Operation<Void> original) {
        try {
            original.call(entity);
        } catch (RuntimeException | Error e) {
            if (!CrashGuard.handle(e, CrashPolicy.Site.ENTITY)) {
                throw e;
            }
        }
    }

    @WrapOperation(method = "tickEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Tickable;tick()V"), require = 0)
    @SuppressWarnings("checkstyle:IllegalCatch")
    private void hotwire$catchBlockEntityThrow(Tickable block, Operation<Void> original) {
        try {
            original.call(block);
        } catch (RuntimeException | Error e) {
            if (!CrashGuard.handle(e, CrashPolicy.Site.BLOCK_ENTITY)) {
                throw e;
            }
        }
    }
}
