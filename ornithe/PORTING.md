# Hotwire on Minecraft 1.8.9 (Ornithe, OneClient)

An unofficial port, built from `dearIrene/hotwire-public` at `2f930af9` (0.9.8.2-beta.6). Hotwire is Moonshee's work
and its license (PolyForm Strict with extra terms, see `../LICENSE.md`) applies to this port too. The port has a version
of its own (`port_version`): its 0.9.8.3 is not a 0.9.8.3 of the original.

## Layout

- `../common` is the author's engine and UI. It is compiled as it is, with the changes listed below.
- `../fabric` is the author's side for newer versions. The files named in `reused.txt` have no Minecraft in them and
  are compiled from there.
- `src` holds the 1.8.9 versions of all other files of `fabric`, under the same package and class names, so that a
  newer Hotwire can be compared file by file.
- Mappings are Feather, events come from OSL 0.24.0, the shipped jar carries Ornithe's gen2 intermediary names.

## Building

    JAVA_HOME=<a JDK 25> ./gradlew build      # in this folder

The jar is `build/libs/hotwire-<port_version>+mc1.8.9.unofficial.jar`. If `meta.ornithemc.net` does not
answer, run it again. The game that Gradle compiles against also has the dedicated server's members, and the client's
jar does not: look for missing references against the shipped client jar before using a build.

## What must stay as it is

OneConfig has a page of its own for Hotwire. It finds it by the mod id `hotwire`, the version line, the package
`dev.moon.hotwire.api` and `META-INF/services/dev.moon.hotwire.api.HotwireApi`.

"Delete" on that page is put in from here (`OneConfigSwitchBarMixin`, `OneConfigDelete`): it is drawn with OneConfig's
own button and window, found by name, and does what the bin in Hotwire's own menu does. If OneConfig changes that page
so that it no longer fits, the button is left out and the rest goes on working.
The bar's arguments changed places between OneConfig 1.12.1 and 1.13.0, so both forms are named in full there, and
`LostHooks` does not count this hook as one that Hotwire needs.

"Find mod conflicts", "FPS test" and "Updates" at the top of that page come from here too (`OneConfigPageMixin`,
`OneConfigTiles`), drawn with OneConfig's cards. Each opens as a page of OneConfig's menu (`OneConfigFind`,
`OneConfigFps`, `OneConfigUpdates`), the FPS test with the mods picked on the page. The work behind them is the same as
in Hotwire's own menu; what both say stands in `SearchLooks` and `FpsWords`.

OneConfig's pages are routes of its own that cannot be added to, so such a page takes the place of the one for adding
mods while it is the one asked for (`OneConfigTools`): `OneConfigAddPageMixin` draws it, `OneConfigNavigationMixin`
notices when "Add mods" itself is opened, and `OneConfigHeaderMixin` names it. `OneConfigKit` finds OneConfig's parts by
name. If one is missing, the tiles are left out; if the page does not come, Hotwire's own window opens after two
seconds. A search may switch OneConfig itself off: Hotwire's own menu takes the answers then.

The memory of the last update check keeps up to 4000 characters of a changelog here, not only its first line.

OneConfig's list of Modrinth mods leaves out what the player has, so of the 20 that `searchStore` gives, only a few
were left. When OneConfig asks, a page goes on until it has 50 mods that can still be added
(`StoreApi.searchAddable`). Everyone else gets the 20 of `API.md`.

## What differs from newer versions

- **Always on:** Argentum, Pylon and ForgeCompat (`ModPolicy.ALWAYS_ON`). The window and the renderer come from them.
- **Only at the next start:** Cera and Sarcio (`EngineStart.OFF_AT_START`). Sarcio brings Netty 4.2, which stays
  loaded, and changes `PacketByteBuf` to fit: with it off, `array()` meets direct buffers and no server can be joined
  or pinged. For the same reason it is not added to a running game (`ModPolicy.isStartOnly`).
- **With the world reopened:** Starlight and SoundFix. The mark is a lasting one (`ModSwitcher.noteWorldBound`). On a
  server Hotwire leaves it instead, and the conflict finder says so and asks each time
  (`BrokenModRun.allowWorldReopen`).
- **Kept off over a restart**, a mod comes back by being added, not by being turned on. Then these only come at the
  next start: Async Logger and PolyPlus (they set themselves up before the game does), SoundFix, Sarcio and Windows
  Priority Boost (see JNA below). MinecraftCapes comes with the world reopened, as its hook wants the arguments of the
  player model's constructor (`InitHookReplay`, and see the trap below).
- Shader packs go to Cera, where the original asks Iris (`PackFolders`, `ProfileLookSide`).
- 1.8.9 has no data packs and no core shaders: those pages are left out. It has no tinyfd either. Pylon carries SDL 3,
  so the file window, the crash box (`Dialogs`) and files dropped onto the window (`FileDrops`) are SDL's, as on 26.3.
  Pylon also sets `java.awt.headless`, so Java's own windows and its `Desktop` are only used without Pylon, and links
  and folders are opened by the system's command.
- `/hotwire` and `/hotwire bug` answer in plain chat lines.
- Nothing is sent to servers. The channels of the original (rules of a server that runs Hotwire, mod lists of players
  in a shared world) are not ported, and the page of players stays hidden.
- Problems are written to `hotwire/reports` only. The sender of the original is never made.

## What this port has on top of the original

- **Any mod can be removed** (`ModDeletes`, `RemovalPlan`, `DeletePanel`). The jar goes to the Recycle Bin. A mod that
  does not go off while the game runs is removed as the game closes (`PendingChange.RemovedAtClose`, `JarSwapper`),
  and "Keep it" takes that back until then.
- **Doubled mods** (`DoubledMods`, `DoubledPanel`): every mod with two jars in the folder, which one runs, and the way
  to the other. The player is told once for each set of jars.
- **Going back a version** (`EarlierVersions`): the last two jars of each mod that ran are kept in
  `hotwire/earlier` beside the mods folder, as hard links, so they take no room as long as the mods folder has them.
  512 MB at most. The version that was left is not offered as an update again (`UpdateCheck.ignoreLeft`).
- **Watched folder** (`WatchedJars`, two settings under "Updates and cache"): a new jar in it is offered, or goes in by
  itself. The game reads a copy, so the folder's jar can be built again.
- **Hotkeys** for mods and profiles (`Hotkeys`, `HotkeySwitches`, `KeyBindingMixin`), kept in
  `config/hotwire/hotkeys.json`. They only work while playing, and never switch two things at once.
- **Sharing a profile** (`ProfileCode`, `ProfileShares`): a word with a checksum that names Modrinth projects, no jars
  and no links. What is read back is checked piece by piece, and every mod is looked up and checked like one from the
  store. Mods that need the world reopened share one reopening.
- **FPS test** (`FpsRun`, `FpsFigures`, `FpsPanel`): one mod after the other goes off and comes back, and each stretch
  without it is held against the ones before and after. A stretch is the fastest quarter of two seconds, as other
  programs only ever slow the game down. How far the stretches with everything on are apart says what is chance. A mod
  that stands out goes off four to six times more in a row, and is only named where the better half of those stretches
  and each one against its own neighbours both say so. With other programs at work the test finds less, but names no
  wrong ones, and the window says from which share on a cost would have shown. Mods are off only for the test
  (`BrokenModRun.isUnderWay`), and `FrameLimit` lifts the frame limit and VSync without a change to the options.
- **The controls of OneClient's own Hotwire page** in Hotwire's menu: arrows and the side buttons of the mouse
  (`PageTrail`, `NavSign`), Ctrl+K, and Tab with Space (`TabWalk`; a part that takes a click says so by `isStop`).
  The menu opens where it was closed, for as long as `RememberPage` says. Ticked mods can go both ways in one switch
  (`SwitchRequests.switchBoth`), which is told and undone as one, and the bar says beforehand what will happen:
  `ApiChanges.findOutlook` asks the planner that OneClient's page asks too.

## Changes in the author's part that are not about 1.8.9

- A mod whose adding failed left its libraries hidden, also those the game itself uses: `FailedAddJars` only hides
  what the game hasn't loaded from elsewhere.
- `ModManifestParser.KNOWN_BREAKS` names pairs that stop the game from starting though neither says so: Legacy LWJGL3
  and PolyCompose. Every way in asks it.
- A mod removed in this session counted as installed when it was picked again (`AddSupport.isInstalledJar`).
- `FrameClock` counted every frame as 1/240 of a second or more. At the thousands of frames that 1.8.9 draws in a
  second, a card meant to stay for nine seconds was gone after half of one. Frames that short now add up first.
- A profile switch that needed the world reopened stopped halfway, and a mod that was off at the start was not brought
  back by a profile (`HotwireEngine.finishProfile`, `SwitchRequests.runPlan`).
- Letters typed on a page without a search field went into the hidden one of the Mods page, so the key that opens the
  menu didn't close it there (`ModScreen.findSearchOf`).
- A message card left out every sentence after the first when there was a hint, and showed two lines of that one at
  most (`NoticeBar`). Several mods that come back at once are told as one (`SwitchRequests.tellAsOne`).
- What needs an answer was put to a menu that had been closed meanwhile, as when a profile makes the game leave a
  server, and nobody saw it. It is said as a message then (`SwitchRequests.findShown`).
- The texts of the Report page lay on top of each other in a small window. It scrolls there now (`ReportPage`).

## Traps found on the way

- 1.8.9 keeps its entity renderers in maps, and what a player model was made with is in none of its fields.
  `PlayerModelMixin` and `PlayerRendererMixin` note the arguments down (`StartArguments`), and
  `GameClasses.findLongLived` hands on the renderers. Without both, `InitHookReplay` can't make up for the constructor
  hook of a mod that comes in later, such as MinecraftCapes.
- Pylon wraps Mixin's transformer in one of its own that nothing can look into, so `TransformerChain` found no Mixin to
  stand behind. A new version with a mixin or an accessor that the running one lacks then ended in Mixin's
  `IllegalClassLoadError` and had to wait for the close. `TransformerChain.linkBefore` stands before Pylon's instead.
- Mods move the end of the FPS slider far beyond 260, so no fixed number means "unlimited": the frame limit of the FPS
  test was 260 at first and held the game at just that.
- The FPS test and Dynamic FPS ask `Display.isActive`: a game that is not in front is not measured.
- Dynamic FPS holds the game at 15 frames when nobody has moved for five minutes, and the FPS test asks for just that.
  `FrameLimitMixin` wraps the whole method, so that it has the last word on the limit. Mixin looks up the places of all
  injections before it puts the first one in, so one at `RETURN` never sees the return that another mod adds.
- OneClient's `.minecraft/mods/<cluster>` is a junction, and Knot knows the real paths. Compare jars by
  `KnotInternals.findOnClassPath`.
- Windows renames no jar that a `ZipFile` holds open: `ClassFacts.letGo`.
- `Minecraft.world` and `player` are lent a stand-in by OneClient's title screen while it draws. Ask
  `Spellings.findWorld`, `findPlayer` and `findConnection`.
- The game holds an `IntegratedServer` from its constructor on: `Spellings.findServer`.
- The mods folder can hold two jars of one mod: the launcher puts its own beside one made by hand. The loader runs the
  higher version. `EarlyModsReader.findRunning` takes that one too, and a mod that stays off takes its other jars
  along.
- A mod deleted in this session is still on the loader's list. `FolderJars` asks `isDeleted` like the other ways in,
  or its jar would be passed over in the mods folder. As in the original it comes back at once in the version it had,
  and in any other at the next start (`AddSupport.restoreDeleted`).
- OneClient keeps its own list of a cluster's mods (`user_data.db`). A jar that left the mods folder is only switched
  off there, and at every launch it puts each switched-off mod back as `.jar.disabled`; with the newest jar of a mod
  gone, that is an older one of the same mod. So a delete did not last. `LauncherMods` remembers the ids of the deleted
  mods in `hotwire/removed-mods.txt` beside the real mods folder and deletes what came back at each start, before
  the folder is read: only files that `.oneclient-mods.json` names with that same SHA-1. A mod that is live again
  is forgotten. The launcher still lists the mod as off, and it has no command to remove one. A hidden library
  of its bundles comes back switched on (`spare_hidden_libraries`), which counts as live here.
- Mods bring newer versions of the game's own libraries, and theirs win: JNA is 3.4.0 or 5.19.1, Netty 4.0 or 4.2. A
  field that `JarBin` sets has another type in each, so it is set by reflection. Test what touches a library with and
  without such mods.
- That holds at a start only. A jar added to a running game comes behind the game's own library, so a mod that carries
  a newer one gets the old: Windows Priority Boost calls a JNA 5 method, meets JNA 3.4.0 and does nothing.
  `CarriedNeeds.isNeededOverGames` looks for what the game's copy lacks and leaves such a mod for the next start.
- OSL keeps one "current server". When a world is opened while the one before is still saving, its events carry null.
- `options.txt` is shared with newer versions, which write keys by name. OneConfig translates the file both ways, but
  only one that it saw being loaded: switched off and on while the game runs, it saves in the old format, and the
  newer versions lose their keys. `SharedOptions` looks at what was written and translates it if need be. Its hooks
  sit in a mixin of their own (`SharedOptionsMixin`, priority 2000), outside of OneConfig's.
- OneConfig keeps the packs of 1.8.9 as `oneconfig_legacy_resourcePacks` in that file. `OptionLines` must not carry
  those lines along, or every new choice of packs is lost.
- OneConfig starts at its first page after `Screen.init(Minecraft, int, int)`; `resize` keeps the page
  (`Spellings.resize`).
- A mod's screen is closed before its mod goes off (`SwitchUnits.closeViewsBefore`). OneClient's menus are Compose
  scenes: closed after the off, they have no code left to end with, run on and make the mod look restart-only.
- `ComposeScreen` replaces `handleInputs` and only passes unused keys on to `keyPressed`, so Hotwire's key needs a
  hook there to work on OneClient's start screen (`ScreenMixin`, `OpenKey.pressAtHome`). `FirstMenu` tells which
  screen that is.
- PolyCompose, OneConfig and Fabric Language Kotlin are held by the game's own objects while in a world, but by
  nothing that uses them meanwhile: `FieldReferences.unusedMeanwhile`.
- The way back of a screen can be OneClient's lobby or pause menu with their mod off, which draw nothing.
  `ModViews.skipOff` opens the title screen or the game instead, but never amid a switch: a mod's hooks run again
  before it counts as on, and the two would open each other for ever.
- The Controls menu draws a row for every category the game knows and crashes on one without a key
  (`KeyBindingRecorder.dropEmptyCategory`). OneConfig hides that while it is on.
- Every built-in pack of OSL is a line in the Resource Packs screen, so the helper packs of mods that are off go into
  the pack that holds those of the mods (`BundledModResourcePacksMixin`). Packed Packs leaves packs without an icon
  behind.
- 1.8.9 connects as `ConnectScreen` is made, and OneClient's lobby makes one itself. `ConnectScreenMixin` therefore
  holds the join of a profile's server in there and makes a new screen after the switch.
- The thread that connects goes on before Netty's thread has set the new connection up, with no lock between them: one
  join in about seventy hung at "logging in" (`autoRead` on, but nothing read), with or without a held join. In
  `ConnectionMixin` it waits for the set-up as well.
- 1.8.9 turns `autoRead` off on the sending thread and on again on Netty's. Sarcio brings Netty 4.2, which queues the
  "off", so it can win: a host then reads nothing of a new guest and drops it after 30 s (18 of 30,000 tries outside
  the game, none on the game's own Netty 4.0). `ConnectionMixin` reads once more after `setProtocol`, as a task of its
  own and never on a world's in-memory connection: that one reads at once, before the next listener is set, and the
  join dies.
- A mod that can never be turned off is left out of profiles (`HotwireEngine.findProfileMods`, `ModsPage`): 1.8.9
  always has four of them, and a profile written without them was never fully in.
- Argentum gives the game's objects slots that other mods hand something to: LegacySkinLayers puts a function into
  every model part of a player it draws. Such a slot is a field of another mod's mixin, which the original leaves
  alone, so the mod went on drawing after its off and was taken for restart-only as soon as a player was in view.
  `FieldGiveBacks.isHandedToAnother` empties it, and a mod comes back on only when the search for what holds it is
  over (`SwitchRunner.isSearchOver`). An empty world hides this: test with players, mobs and items in view.
- The game leaves the world that was left in its renderer, its chunk storage, the particles and more until the next
  world comes. Newer versions clear them. A count of what a mod still holds then finds a whole world, so
  `ClosedWorldHolders.letGoOfGamesOwn` empties them first. OneClient's menu has a world of its own, which must stay.
- SoundFix makes the sound engine an object of its own class. After its off the game gets a new engine, which plays
  nothing until `SoundManager.reload` (`SoundRestart`), and the old one has to be closed, or its thread runs on.
- `inject-interface` lines only work as a class loads. `InjectedInterfaces` has the class rebuilt once with the mod
  that brings them. The code of such an interface moves to a class beside the game's: casts to the game's class need
  the game's own object (`ClassSplit.castObjects`), and the closed classes and members of the mod that it uses must be
  opened (`BatchShapes.findShutUses`). To see what is generated, start with `-Dhotwire.dump=<folder>`.
- Ornithe's config library loads options at two moments of the start. A mod added later would run on the defaults and
  save them over its file: `ScopedConfigManagerMixin` loads them as they are registered.
- OneConfig sets up its own on/off switch for other mods once, at the start. A mod added later has its page and the
  right values there, but gets that switch only at the next start.
- With two jars of one mod kept off, both are called `.disabled`, and which one the game ran cannot be told from the
  names any more. `DoubleJars` writes it down (`config/hotwire/double-jars.json`).
- A crash that repeats is taken for the same one by twelve frames (`CrashPolicy`), not by the first alone: a library
  throws from the same line whichever mod called it, and the wrong mod was turned off.
- 1.8.9 logs what the handling of a packet throws and goes on, and servers make it throw now and then. Sarcio even
  hides that line. On newer versions such a throw ends the connection, so the original takes one within 30 s of a
  switch for that switch's, and here it turned off mods that had nothing to do with it. `CrashGuard.handleLogged` only
  blames a mod that is in the trace, or one that was just switched and has a hook in a method of the trace. That is
  read from the class (`MergedMembers.findHooking`), as a hook that came in later runs in a hidden class, which stack
  traces leave out.
- The client and the world's own server share a plain list of types (`TypeInstanceMultiMap`) without a lock. The
  server adds to it as a world opens, and a chunk that the client makes at that moment throws and stays empty.
  `TypeInstanceMultiMapMixin` puts a list in its place that two threads may use.
- Older Ornithe mods with seven-digit names (`C_1234567`) cannot run on gen2 names. Hotwire refuses them.
- The world is saved with a pause of 10 ms for each chunk (`ChunkIo`), so waiting for it needs patience.
