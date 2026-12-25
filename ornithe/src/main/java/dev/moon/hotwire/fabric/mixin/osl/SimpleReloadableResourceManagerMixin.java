package dev.moon.hotwire.fabric.mixin.osl;

import dev.moon.hotwire.fabric.registration.LivePacks;
import dev.moon.hotwire.fabric.registration.ReloadListenerRecorder;
import java.util.List;
import java.util.Map;
import net.ornithemc.osl.core.api.util.NamespacedIdentifier;
import net.ornithemc.osl.resource.loader.api.resource.pack.ResourcePack;
import net.ornithemc.osl.resource.loader.api.resource.reload.ResourceReloader;
import net.ornithemc.osl.resource.loader.impl.resource.manager.FallbackResourceManager;
import net.ornithemc.osl.resource.loader.impl.resource.manager.LegacyResourceManager;
import net.ornithemc.osl.resource.loader.impl.resource.manager.SimpleReloadableResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SimpleReloadableResourceManager.class, remap = false)
public abstract class SimpleReloadableResourceManagerMixin implements LivePacks {
    @Shadow
    @Final
    private List<ResourceReloader> registeredReloaders;
    @Shadow
    @Final
    private List<ResourceReloader> recentlyRegisteredReloaders;
    @Shadow
    @Final
    private Map<NamespacedIdentifier, ResourceReloader> identifiableReloaders;
    @Shadow
    @Final
    private List<ResourcePack> resourcePacks;
    @Shadow
    @Final
    private Map<String, FallbackResourceManager> resourceManagers;
    @Shadow
    @Final
    private LegacyResourceManager legacyResourceManager;

    @Shadow
    public abstract void add(ResourcePack pack);

    @Group(name = "record")
    @Inject(method = {"addReloader", "addReloadedReloader", "registerIdentifiableReloader"}, at = @At("RETURN"))
    private void hotwire$record(CallbackInfo ci) {
        ReloadListenerRecorder.onAdded(this.registeredReloaders, this.identifiableReloaders);
    }

    @Override
    public void hotwire$setPacks(List<ResourcePack> packs) {
        this.resourcePacks.clear();
        this.resourceManagers.clear();
        this.legacyResourceManager.clear();
        packs.forEach(this::add);
    }

    @Override
    public boolean hotwire$hasNewReloaders() {
        return !this.recentlyRegisteredReloaders.isEmpty();
    }
}
