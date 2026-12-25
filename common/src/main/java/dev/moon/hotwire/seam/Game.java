package dev.moon.hotwire.seam;

import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

public interface Game {
    int REGISTRY = 1;
    int LEFT_TO_OTHERS = 2;
    int ID = 4;
    int KEY = 8;
    int ENTITY = 16;
    int CREATIVE_TAB = 32;

    int NOT_ENTERED = 64;

    int NETWORK = 128;

    int findBitsOf(Class<?> type);

    @Nullable String findNamespaceOf(Object named);

    Object getRoot();

    @Nullable Object getWorld();

    <T> T reopenAround(Supplier<T> work, boolean byPlayer) throws InterruptedException;

    default <T> T closeAround(Supplier<T> work, boolean byPlayer, Predicate<T> staysClosed)
            throws InterruptedException {
        return this.reopenAround(work, byPlayer);
    }

    Object getModelManager();

    List<Object> getEntities();

    List<Object> getPipelineObjects();

    Set<Object> getRegistered();

    default GameTables getTables() {
        return GameTables.NONE;
    }

    default IdentityHashMap<Object, String> findOutContent() {
        return new IdentityHashMap<>();
    }

    long findRegistrySizes();

    boolean isStoppedSound(@Nullable Object sound);

    Iterable<?> getCreativeTabs();

    void forgetCreativeTabItems();

    boolean isOnGameThread();

    /** Adds the starts of a mod's new entrypoints that are not of the loader's own kinds. */
    default void collectOtherStarts(String id, Set<String> added, List<Runnable> into) {
    }

    void runOnGame(Runnable work);

    void copyToClipboard(String text);

    default String readClipboard() {
        return "";
    }

    int getFrameRate();

    /** Has the game draw as many frames as it can, without a change to the player's own settings. */
    default void liftFrameLimit(boolean lifted) {
    }

    /** Where the player stands and looks, in words that stay the same as long as nothing of it changes. */
    default String findView() {
        return "";
    }

    double findServerTickMillis();

    void openFolder(Path folder);

    String describeFlipKey();

    /** A key as the game's own key settings name it, or below zero a button of the mouse, less a hundred. */
    default String nameKey(int key) {
        return "";
    }

    /** What the game and its mods do on this key already, in the words of the key settings. */
    default List<String> findUsesOf(int key) {
        return List.of();
    }

    void setFlipKey(int code);

    void setOriginalsFallback(Function<String, byte @Nullable []> reader);

    boolean isShippedUnderOtherNames();

    void runOnGameAndWait(Runnable work);

    Runnable hold();

    @Nullable Runnable holdOrRefuse();

    void runUnheld(Runnable work);

    boolean isHoldOverBudget();

    <T> T runUnbudgeted(Supplier<T> work);

    Runnable runAtNextHold(Runnable work);

    List<Object> findLongLived();

    Set<String> getStartupMethods(String className);

    Set<String> getJoinMethods(String className);

    Set<String> getLoadFinishedMethods(String className);

    boolean isOfClosedWorld(Object made);

    boolean isReloadMaking();

    List<String> findHealthProblems();

    Reloads getReloads();

    boolean isGamePaused();

    long countFrames();

    boolean runBeforeFrameAndWait(Runnable work, String what);

    void runSoon(Runnable work);

    void drawHoldFrame();

    default Runnable openRegistries() {
        return () -> { };
    }

    void showScreen(@Nullable Object screen);

    boolean isHotwireShown();

    boolean isServerSaving();

    @Nullable Object findWorldServer();

    void openLink(String link);

    boolean isPlaying();

    Optional<String> findReopenRefusal();

    boolean isWorldShared();

    int countOthers();

    boolean isUsedByOthers(String mod);

    void tellOthers(String line);

    void offerOthers(List<SharedChange> changes);
}
