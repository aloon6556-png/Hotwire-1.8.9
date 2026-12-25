package dev.moon.hotwire.fabric;

import dev.moon.hotwire.fabric.rebuild.LivePluginShapes;
import dev.moon.hotwire.fabric.registration.EntityHolders;
import dev.moon.hotwire.fabric.registration.GameHold;
import dev.moon.hotwire.fabric.registration.MixinPlugins;
import dev.moon.hotwire.fabric.registration.ModelReloadCheck;
import dev.moon.hotwire.fabric.registration.NetworkHandlers;
import dev.moon.hotwire.fabric.registration.OneConfigHuds;
import dev.moon.hotwire.fabric.registration.WorldContent;
import dev.moon.hotwire.fabric.registration.WorldWrappers;
import dev.moon.hotwire.registration.GameRegistrations;
import dev.moon.hotwire.seam.SwitchUnits;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * What each kind of a mod's objects in the game is taken out and put back with. 1.8.9 has no registries that freeze, no
 * window callbacks, shaders of its own pipeline or lists a reload builds, so those units have nothing to do.
 */
final class GameSwitchUnits implements SwitchUnits {
    private final MixinPlugins plugins;
    private final WorldWrappers worldWrappers = new WorldWrappers();
    private final LivePluginShapes shapes;
    private final EntityHolders holders = new EntityHolders();

    GameSwitchUnits(MixinPlugins plugins, LivePluginShapes shapes) {
        this.plugins = plugins;
        this.shapes = shapes;
    }

    @Override
    public void readModelsAhead(Collection<String> mods) {
        ModelReloadCheck.readAhead(mods);
    }

    @Override
    public void readModelsAheadUnlessStanding(Collection<String> mods) {
        ModelReloadCheck.readAheadUnlessStanding(mods);
    }

    @Override
    public void unwrapModels(Collection<String> mods) {
        ModelReloadCheck.unwrapModels(mods);
    }

    @Override
    public void takeRegistryKeysOnce() {
    }

    @Override
    public void checkRegistriesAfter(Set<String> switched) {
    }

    @Override
    public Map<String, List<String>> findWorldContent(Collection<String> mods) {
        return WorldContent.find(mods);
    }

    @Override
    public Map<String, String> findEntityHolders(Collection<String> mods, Predicate<Object> reached) {
        return this.holders.find(mods, reached);
    }

    @Override
    public @Nullable String findOnWire(Collection<String> mods) {
        return NetworkHandlers.findOnWireAmong(mods);
    }

    @Override
    public void rememberPluginAnswers(Collection<String> mods) {
        this.shapes.rememberAnswers(mods);
    }

    @Override
    public void takeOutPlugins(Collection<String> mods) {
        this.plugins.takeOut(mods);
    }

    @Override
    public void putBackPlugins(Collection<String> mods) {
        this.plugins.putBack(mods);
    }

    @Override
    public void takeOutSounds(Collection<String> mods) {
        GameParts.getSounds().takeOut(mods);
    }

    @Override
    public void takeOutReloadedLists(Collection<String> mods) {
    }

    @Override
    public void takeOutOptions(Collection<String> mods) {
    }

    @Override
    public void chooseCursorAgainFor(Set<String> patched) {
    }

    @Override
    public void takeOutHuds(Collection<String> mods) {
        OneConfigHuds.takeOut(mods);
    }

    @Override
    public void takeOutNetworkHandlers(Collection<String> mods) {
        NetworkHandlers.takeOut(mods);
    }

    @Override
    public void takeOutRendererProviders(Collection<String> mods) {
    }

    @Override
    public boolean takeRenderersChanged() {
        return false;
    }

    @Override
    public void takeOutTasks(Collection<String> mods) {
        GameParts.getTasks().takeOut(mods);
    }

    @Override
    public void takeOutTasksAgain(Collection<String> mods) {
        GameParts.getTasks().takeOutAgain(mods);
    }

    @Override
    public void putBackTasks(Collection<String> mods) {
        GameParts.getTasks().onBack(mods);
    }

    @Override
    public void markCommandsGoingOff(Predicate<String> off) {
    }

    @Override
    public void takeOutCommands(Predicate<String> off) {
    }

    @Override
    public void onCommandsWatched() {
    }

    @Override
    public void takeOutWorldWrappers(Collection<String> mods) {
        this.worldWrappers.takeOut(mods);
    }

    @Override
    public void takeOutGlfwCallbacks(Collection<String> mods) {
    }

    @Override
    public void putBackGlfwCallbacks(Collection<String> mods) {
    }

    @Override
    public void takeOutGameModes(Collection<String> mods) {
    }

    @Override
    public void takeOutAttachments(Collection<String> mods) {
    }

    @Override
    public void giveBackAttachments(Collection<String> mods) {
    }

    @Override
    public void clearParticlesOf(Collection<String> mods) {
        ModViews.clearParticlesOf(mods);
    }

    @Override
    public void putBackTakes(Collection<String> mods, Predicate<String> on) {
        GameRegistrations.getJournal().putBackTakes(mods, on, GameHold::run);
    }

    @Override
    public void readShadersBefore(Collection<String> changed) {
    }

    @Override
    public void compileShadersAgainFor(Collection<String> changed) {
    }

    @Override
    public void rebuildPipelinesHolding(Collection<String> mods) {
    }

    @Override
    public void redrawChunks() {
        ChunkRedraw.run();
    }

    @Override
    public void closeViewsBefore(Collection<String> mods) {
        ModViews.closeBefore(mods);
    }

    @Override
    public List<String> closeViews(Collection<String> mods) {
        return ModViews.close(mods);
    }
}
