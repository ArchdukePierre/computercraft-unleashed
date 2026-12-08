# Building and installing

## Build

The build needs Java 25 (Fabric Loom 1.19 refuses to run on anything older). The mod itself
still targets Java 17, like every 1.20.1 mod. Temurin 25 is unpacked at
`%USERPROFILE%\.jdks\jdk-25.0.5.1+2`; `build.ps1` points Gradle at it.

```powershell
.\build.ps1
```

The jars land in `projects\forge\build\libs\` and `projects\fabric\build\libs\`. Use the one
without `-sources` or `-dev` in its name.

Other tasks:

```powershell
.\build.ps1 check
```

runs the Java tests, the Lua tests (including the editor's) and the in-game tests on a
headless server for both loaders. One test, `http.checkURL accepts well formed domains`, fails
on networks whose DNS answers unknown names with a private address (some VPNs do this); it
passes elsewhere.

```powershell
.\build.ps1 :fabric:runClient
```

starts a development client with the mod loaded.

```powershell
.\build.ps1 :forge:runGametestClient
```

opens a game window and runs the rendering tests (about two minutes, with the game muted). Two
tests, `turtle_test.shulker_push_pull` and `pocket_computer_test.sync_state`, fail on unmodified
CC: Tweaked too. Screenshots of the home screen and the new blocks are saved in
`projects/forge/build/gametest/runGametestClient/screenshots/`.

### Language tests

```powershell
.\build.ps1 :core:test --tests 'dan200.computercraft.core.lang.*'
```

runs every language's compiler and test programs (a few minutes). Where the real toolchain is installed
(Python 3.10, a JDK, .NET 8, rustc, clang), the differential tests also run each test program through it and
compare the output; without it they are skipped.

```powershell
.\build.ps1 :core:test --tests 'dan200.computercraft.core.ComputerTestDelegate'
```

runs the Lua tests on an emulated computer, including each language's runner. Run it on its own rather than in
the same command as the language tests: its computer gets 10 seconds to start, and a busy machine can miss that.

Checkstyle needs more memory than its default now that the compilers add several megabytes of Java; the build
gives it 2 GiB.

New server tests go in a batch of their own (`batch = "..."`). Adding them to the default batch moves the
other tests around the shared test world, and `turtle_test.resists_entity_explosions` then sometimes
finds no creeper.

## Install

Replace the CC: Tweaked jar in a Minecraft 1.20.1 instance with the matching jar (Forge or
Fabric). The mod id is still `computercraft`, so existing worlds, computers and addon mods
keep working. Do not install both jars side by side.

Back up the world first. The only change to saved data is a new `PlacedBy` tag on computers
(their owner), which older versions ignore. This build has not been played on a real server
yet.

## Config to look at on a server

New or changed settings in `computercraft-server.toml`:

| Setting | Default | Notes |
|---|---|---|
| `computer_space_limit` | 1 GiB (was 1 MB) | 0 means no limit. Existing config files keep their old value. |
| `floppy_space_limit` | 64 MiB (was 125 KB) | 0 means no limit. |
| `upload_max_size` | 16 MiB (was 512 KiB) | Largest single paste, import or "paste to file". Up to 1 GiB. |
| `clipboard_access` | true | Lets programs copy to the clipboard of the player typing on them. |
| `file_access` | `OWNER` | Who may use a computer's files from outside its program (file browser, paste to file, import), link a Code Tablet, or use the Turtle Dock on it. `OWNER`: the player who placed it, operators and the single-player host. `OPERATORS`: only those last two. `EVERYONE`: anyone who can open it. |
| `code_tablet_range` | 256 | Blocks. 0 means anywhere in the same dimension. |

On a public server, consider lower disk limits: every computer can now fill 1 GiB of the
server's disk.

Each player can also set `clipboard_from_computers` (default true) in
`computercraft-client.toml` to stop programs copying to their clipboard.

Players can turn off "start on the home screen" in the home screen's Settings app. It is saved in
`.minecraft\computercraft\home_screen.properties`.
