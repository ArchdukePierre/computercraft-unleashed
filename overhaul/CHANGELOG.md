# Changelog: ComputerCraft: Unleashed (an unofficial fork of CC: Tweaked 1.122.0, Minecraft 1.20.1)

Same mod id (`computercraft`), same Lua APIs, same world format (computers gain one extra tag:
their owner). Existing worlds, programs and addon mods keep working.

## Safer compilers (12-08)

- Every language's compiler now stops when a compile runs past 30 seconds. Before, only Rust's did.
- A compile that uses more than 1 GiB of memory stops with "This program needs too much memory to compile", so a
  hostile program can not run a server out of memory.
- Stopping a C or C++ compile now stops its worker thread too. Before, it kept running in the background.
- A new test throws mangled and hostile programs at all eight compilers (macro bombs, template and generic recursion,
  60,000 nested brackets, megabyte expressions) and checks that each one finishes or stops in time.
- The source is public: https://github.com/ArchdukePierre/computercraft-unleashed

## ComputerCraft: Unleashed, part 8: the Handbook (12-07)

- **Handbook app** on every computer's home screen (the bookshelf). It is the whole handbook, in the game: 32
  chapters in four parts, with every machine, recipe, table, program and function. The chapters are listed on the
  left, each part in its own colour, with the sections of the chapter you are reading under it.
- **Search**: type anywhere and the list becomes what was found, headings and function names first. Enter opens the
  first result; a click opens any of them at the right place.
- **Recipes** are drawn with the real items (hover for a name). **Machine cards** give the tier, the casing, the
  power and what the machine starts with. Where the printed book has a picture, a click opens that scene in the guide.
- Left and Right turn to the chapter before and after. Page Up, Page Down, Home, End and the wheel scroll. Ctrl+F
  goes to the search box. The book opens where you left it.
- Someone watching a computer with its password can read the handbook too.
- **The printed handbook** (`overhaul/book/UNLEASHED_HANDBOOK.pdf`) has a new layout and the same words: a cover,
  a coloured page for each part, a band and a list of sections at the head of each chapter, thumb tabs, recipe grids
  and machine cards with the mod's own icons, pictures from the guide, and new chapters for the Vault, sharing,
  the teleporters and the Auto Sorter. Both are built from one source, so they can not drift apart:
  `python overhaul/book/build_book.py` makes the PDF and `python overhaul/book/export_ingame.py` the game's copy.

## ComputerCraft: Unleashed, part 7: the Auto Sorter (11-30)

- **Auto Sorter** (tier 1: bronze, a hopper, redstone, a comparator and a basic casing). Put it against your chests,
  barrels or shulker boxes: it looks after every container joined to it, and every container joined to those (up to
  256, within 16 blocks). Sophisticated Storage's chests, barrels, limited barrels and shulker boxes count too.
- **Put a chest or a barrel on top and drop anything in it.** Each item goes to the container that already holds it
  (the one with the most), or else a container holding things of its kind (tools, armor, food, farming, redstone,
  ores, ingots and gems, wood, stone, mob drops, building blocks...), or else an empty container, which then becomes
  that kind's home. Carry a Sophisticated backpack? Place it on top instead of the chest, and it empties into your
  storage.
- **It tidies each container in turn**: stacks of the same item merge, and everything is put in order (by kind, then
  by name), empty slots last. **It gathers** an item scattered over several containers into the one holding the most.
- Moving an item costs 1 FE. Sneak and use it with an empty hand to choose: sort everything, only put away, only tidy,
  or off. Its lights run while it works; use it with an empty hand to see how much it looks after.
- **For programs**, peripheral type `auto_sorter`: `getMode`, `setMode`, `sortNow`, `getStorage`, `getCategory`,
  `getMoved`, `getEnergy`.
- The chest on top of a sorter or a Vault Core is never sorted. Placed backpacks are never filled, only emptied.
- **In the guide**: a scene in the Storage group. A JEI page. An advancement: A Place for Everything.

## ComputerCraft: Unleashed, part 6: quantum teleporters (11-30)

- **Quantum Teleporter** (tier 4: exotic matter, an eye of ender, quantum processors, a diamond block, field coils and
  a reinforced casing). Put one crystal of an entangled pair in each of two teleporters. Stand on one: rings of light
  climb around you for two seconds, then you arrive on the other in a flash, at any distance and in any dimension.
  Animals, mobs and dropped items travel too. Sneak to stay put. A trip costs 1,000 FE plus 1 FE a block, or 20,000 FE
  to another dimension. Arrivals are not sent back until they step off. Teleporters keep their chunks loaded.
- **Quantum Item Teleporter** (steel plates, an eye of ender, quantum processors, a hopper and a reinforced casing).
  Linked the same way: items fed in (by a hopper, a pipe or by hand) arrive in the other and go into the container
  behind it, or a hopper under it can take them. Both ways work at once. 10 FE an item, 100 FE to another dimension.
- **Effects**: the pad's emitter pulses while linked; charging, four rings of light climb and spin faster, turning
  white inside a growing column; a trip ends in a shockwave across the floor, a pillar of light, a flash on the
  traveller's screen, sparks, portal dust and a chord of sounds at both ends. The item teleporter's crystal floats
  and turns above it; items leave in a beam and arrive in a burst.
- **For programs**: `quantum_teleporter` (`getCost`, `getPartner`, `getTrips`, a `quantum_teleport` event for each
  departure and arrival) and `quantum_item_teleporter` (`getSent`, `getReceived`, a `quantum_items` event).
- **In the guide**: two scenes in the "Quantum and physics" group. JEI pages. Advancements: Beam Me Across, No Portal
  Needed, Spooky Delivery.

## ComputerCraft: Unleashed, part 5: sharing computers (11-30)

- **Computers are private to the player who placed them** (and turtles): only their owner, the friends they add, and
  operators can use them. Servers can turn this off with `private_computers` in the server config.
- **Add a friend**: the new Sharing app on a computer's home screen lists the players in the world now, nearest
  first. Click one: they can use the computer and edit its files, as its owner does. Remove them as easily.
- **A password to watch**: set one in the Sharing app. Anyone else who opens the computer is asked for it, and with
  it they watch the computer live (its screen as it runs) and can read every file, in the file browser and in Quill,
  but cannot type, click, change a file, or turn it on or off. A "Watching" label says so. A new password locks every
  watcher out until they type it. Five wrong tries in a minute and they must wait.
- **Anyone can use this computer**: a switch in the Sharing app for shops and public terminals. Everyone can use its
  screen; its files stay the owner's and their friends'.
- Sharing changes take effect at once: a watcher whose password is changed, or a friend who is removed, is shown the
  door. Passwords are kept as salted hashes, never as text.
- **In the guide**: a scene, "Sharing a computer", in the Computers group.

## ComputerCraft: Unleashed, part 4: the Vault (11-30)

Your base works for you and reaches you anywhere.

- **Vault Core** (tier 1: bronze, chests, redstone and a basic casing). It keeps a list of everything in the chests,
  barrels and shulker boxes within 16 blocks (any block in the `computercraft:vault_storage` tag, so modpacks can add
  their own storage). Put a chest on top: what you take arrives there. Moving an item costs 1 FE. The core keeps its
  chunk loaded, so it can be reached from anywhere.
- **The Vault app**, on the home screen or as `vault`: type a few letters to find any item; Enter takes a stack, Tab
  takes one. Ctrl opens a menu: Put away empties the chest on top into storage, next to items of the same kind. The
  app is a short program written to be copied and changed (`rom/programs/vault.lua`), with its settings at the top.
- **Vault Link** (tier 2: steel plates, microchips, ender pearls and a wireless modem). Use it on your Vault Core,
  then craft it onto a pocket computer: the Vault app on that pocket computer reaches your storage from anywhere in
  the same dimension and puts what you take straight into your inventory. Each item costs 1 FE plus 1 FE for every 64
  blocks between you; with an entangled crystal in the core it reaches other dimensions too, at 64 FE an item. The
  pocket computer's light glows teal while the link is tuned. Near another core of yours, choose Link in the app's
  menu to tune it again.
- **For programs**, peripheral type `vault`, in every language: `list`, `find`, `count`, `pull(item, count, side)`,
  `store(side)`, `take`, `deliver` (to the core's owner, wherever they are), `getStorage`, `getEnergy`. Only a core's
  owner can link to it or take from it.
- **In the guide**: two scenes (the core and its app, the link) in a new "Storage" group. JEI information pages for
  both. Two advancements: Never Lost Again and Long Reach.

## ComputerCraft: Unleashed, part 3: the guide (11-30)

- **Hold G over any block or item of the mod** to see how it works: in any inventory, in a chest, or in JEI's list.
  The tooltip says "Hold G to see how it works" and fills a bar while you hold. G can be changed in Controls.
- **Each guide plays a scene.** A build appears block by block on a small floor, one step at a time, with notes
  pointing at the blocks, dots showing power and data moving through cables, and builds that grow: a monitor wall
  from one block to 8 by 6, a wind turbine from a 4-block tower to 48, the particle collider from 9 pipes to 81.
- **43 scenes, about 180 steps, covering every block of the mod:** computers, turtles, pocket computers, monitors,
  disk drives, printers, speakers, the code tablet, the logic analyzer, the turtle dock and the holoprojector;
  wired and wireless networks, GPS, fiber, the quantum relay and the redstone relay; the power grid, every generator,
  storage and lamp; factories, fission and fusion; the quantum processor, quantum links, the collider, the field
  generator and AR; the ores, storage blocks and the four tiers.
- **Notes say what a program must do and which functions it calls** (`setBurnRate`, `setControlRods`,
  `peripheral.find`), never the whole program.
- **Controls:** Left and Right (or A and D) move between steps, Space pauses, R replays, drag to look around, scroll
  to zoom, double-click to reset the view. Hover a block to see its name. Click the timeline to jump.
- **A Guide app** on the computer's home screen opens "All guides", every guide by group.

## ComputerCraft: Unleashed, part 2b: tiers and giant wind turbines (11-29)

- **Four tiers, built from ores.** Tin is a new ore, as common and shallow as copper. Three copper and one tin make
  four bronze. Every machine is now built around the casing of its tier: Basic (bronze and iron) for boilers,
  turbines, furnaces, crushers and the capacitor bank; Advanced (steel and lead) for wind turbines, batteries,
  centrifuges, RTGs and field generators (solar panels and AR need tier 2's silicon and steel); Reinforced (tungsten
  and steel) for reactors, quantum machines and the collider. Fusion needs superconducting coils, made from the collider's exotic matter. The arc furnace, the way into
  steel, runs on tungsten electrodes. Part 1's machines no longer craft from vanilla items alone. `help progress`.
- **Wind turbines at real size.** A turbine stands on a tower of Wind Turbine Tower sections, and everything follows
  the hub height as on real turbines: blades 0.55 times it, so a 48-block tower carries a rotor 54 blocks across,
  turning slower the bigger it is. Rated power grows with the swept area. The wind grows with height above the ground
  and on high ground. Every block the blades sweep must be clear. A tower built 3 by 3 joins into one round tube.
  New methods `getBladeLength`, `getRatedSpeed`, `getRatedPower` in Lua and all eight languages.
- **Balance:** hydro 6 and 12 FE/t (was 8 and 16), solar up to 40 FE/t (was 60), electric furnace 32 FE/t (was 16),
  so coal power beats a plain furnace by about 1.5 times instead of 3.
- **JEI:** pages for the Crusher, Arc Furnace and Centrifuge with every recipe, its time and power; the Electric
  Furnace on the smelting page; information pages for each new ore, the wind turbine and its tower.
- **Advancements:** Bronze Age, and Tall Tower for a turbine on a tower of 40 or more. The tree now runs bronze, then
  steel, then the atom.

## ComputerCraft: Unleashed, part 2: power, industry and light (11-29)

- **Programs run everything.** Every new machine does nothing until a program tells it to, and remembers what it
  was told: boilers start unlit, turbines with their valves shut, wind turbines braked, reactors with every rod in,
  factories idle, lamps off.
- **The power grid.** Copper and Superconducting Cable carry power and data. A Grid Interface next to a computer
  makes every machine and lamp on the grid one of its peripherals (`lamp_0`, `boiler_2` ...), as a wired modem does.
  Grids pay for lamps first, then machines, then charge storage; storage covers shortfalls; a grid with too little
  power turns all its lamps off together. No cable ticks; grids rebuild only when something next to them changes,
  and a grid used by a running computer keeps its chunks loaded (up to 16).
- **Generators:** Boiler (fuel or lava), Steam Turbine (hold 1800 RPM, trips at 2200), Wind Turbine (with a turning
  rotor; feather it in storms), Hydro Turbine, RTG (spent fuel), Battery Bank (16M FE).
- **Nuclear:** the Fission Reactor: point kinetics with delayed neutrons, fuel temperature feedback, xenon, burnup,
  a 3x3x3 shell of water, graphite and lead. Meltdowns turn the core into radioactive corium (config
  `unleashed.fission_meltdown` turns them into automatic shutdowns). Radiation Sickness, a new effect.
- **Factories:** Electric Furnace, Crusher (ore doubling), Arc Furnace (steel, silicon, graphite), Centrifuge
  (enriched uranium, D-T fusion fuel; its rotor must be run up past its resonances). Datapack recipe type
  `computercraft:machine`.
- **Lights:** Light Bulb, Table Lamp, Floor Lamp, Ceiling Lamp, Chandelier, Wall Lamp and Light Panel, any colour,
  powered through the block they are mounted on. Set hundreds at once from one program.
- **Materials:** lead, tungsten, lithium and uranium ores in the overworld; steel, silicon, graphite; dusts, plates,
  wires, coils, filaments, LEDs, microchips, turbine blades, fuel rods. Forge and Fabric common tags for other mods.
- **Advancements:** 13 more, from Forged in Fire to a hidden one for a meltdown.
- **Every language** has the new devices as typed classes, with their events. In-game help: `help power`,
  `help generators`, `help fission`, `help lighting`, `help factories`, `help materials`, and the `grid` program.

## ComputerCraft: Unleashed (11-29)

- **The name.** The mod is ComputerCraft: Unleashed, with its own logo. The mod list says it is an
  unofficial fork of CC: Tweaked and credits ComputerCraft and CC: Tweaked's authors.
- **Computers keep running when you walk away.** A computer or turtle that is on keeps its own chunk
  loaded at the lightest level that still runs blocks (no mobs, spawning or random ticks there). A
  turtle's chunk moves with it, a machine attached to a running computer keeps its chunk too, and
  everything comes back after a restart. Limits per player and per world (config `keep_loaded`), and
  `/computercraft kept` to see it all.
- **Machines:** Photovoltaic Panel, Capacitor Bank, Fusion Reactor (core, Field Coils, Deuterium
  Cells), Quantum Processor, Quantum Link and Entangled Crystals, Particle Collider and Beam Pipe
  (which can make Exotic Matter), Field Generator, AR Controller and AR Lens. All are peripherals,
  all run on FE, and on Forge they connect to other mods' energy, item pipes and hoppers.
- **Advancements:** a new tab with 13, from Free Power to Strange Matter and Never Sleeps.
- **Every language** has the new machines as typed devices, with their events.
- In-game help: `help unleashed`, `help energy`, `help fusion`, `help quantum`, `help collider`,
  `help fieldgenerator`, `help ar`.

## Home screen

Computers, pocket computers and the Code Tablet now open on a home screen: apps on frosted
glass over a small Minecraft landscape.

- **The landscape** is drawn from the game's own block textures, so resource packs show in it.
  The sky follows the time of day and the weather, with a sun or moon (in its phase) and drifting
  clouds. The Nether and the End get their own. Each computer has its own landscape. The glass
  shows a blurred copy of it, and darkens itself over bright areas so icons stay clear.
- **Apps.** The dock holds Terminal, Files, Quill (the code editor) and Lua, each with its name
  under it. The grid has Edit (the terminal's own editor), Paint (colour computers only), Worm,
  Adventure, Help, Paste, Settings and Power, then the computer's own programs
  (`.lua` files and files without an extension in its top folder). Each program gets an icon
  from its name: a pickaxe for `mine`, a door for `door`, a sapling for `tree` and so on.
  Right-click a program to open it in Quill.
- **Running programs.** An app that runs a program sends its command to the shell's prompt,
  exactly as if it had been typed there, and the terminal comes up. A computer that is busy
  running something else ignores it (the terminal then shows what is running). With
  multishell, only the tab you are looking at gets it. An app opened while the computer is off
  turns it on first. Programs see this as a new `home_launch` event.
- **Dialogs.** Edit and Paint ask for a file name and list the computer's files to pick from.
  Settings renames the computer and turns "start on the home screen" on or off. Power turns
  the computer off, restarts it, or turns it on. Files and Paste to file are glass dialogs now
  too, with everything the old screens did (export, import with a picker or by dropping files,
  asking before replacing a file); double-click a file in Files to edit it. The sidebar buttons
  and Ctrl+Shift+V open the same dialogs and go back to the terminal when they close. Escape
  closes a dialog, not the computer. Turtles keep the old screens.
- **Getting around.** A new top button in the sidebar switches between the home screen and the
  terminal. On the home screen, just typing switches to the terminal and types there. Arrow
  keys and Tab move between apps, Enter opens one, the mouse wheel or a sideways drag changes
  page.
- **Who sees it.** The owner sees the home screen first; other players (at a door or a shop)
  see the terminal, as before. Each computer reopens on whatever it was left on during the
  session. Files, Paste and renaming stay owner-only. The setting is saved in
  `.minecraft/computercraft/home_screen.properties`.

## Quill, the code editor

A full code editor for computers, opened from the home screen's dock (or by right-clicking one of
your programs, or double-clicking a file in Files). It works like the desktop editors most coders
use, under its own name and look: nothing in it is copied from any other product.

- **Explorer** on the left: the computer's folders as a tree. New file, new folder, rename and
  delete (with a confirmation), from the header buttons or a right-click menu.
- **Tabs** for open files, with a gold dot on unsaved ones. Closing a tab with changes asks first.
  Open files and their changes stay open when Quill or the computer is closed, for the whole game
  session, and the Quill icon on the home screen gets a gold dot while anything is unsaved.
- **The code view**: Lua colours, line numbers, indentation guides, matching brackets, the current
  line, find and replace (Ctrl+F, Ctrl+H) with every match marked, go to line (Ctrl+G).
- **Editing**: auto-indent (and `end`, `else`, `until` step back a level as you type them),
  brackets and quotes close themselves, Tab and Shift+Tab indent blocks, Ctrl+/ comments lines,
  Alt+Up/Down moves lines, Shift+Alt+Up/Down copies them, Ctrl+D selects the next match, Ctrl+X
  and Ctrl+C take the whole line when nothing is selected, undo and redo in sensible steps.
- **Suggestions** while typing: the functions of `term.`, `turtle.`, `fs.`, `peripheral.` and the
  other APIs, plus keywords and the words already in the file (Ctrl+Space to ask).
- **Errors** are found as you type, with the computer's own Lua compiler: a red underline, a dot
  by the line number, and the message when you point at it.
- **Run (F5)** saves the file and runs it at the shell prompt; the computer's terminal opens in a
  panel underneath (Ctrl+`) so you can watch it and type into it. Stop (Shift+F5) ends the
  program.
- **Sharp at any GUI scale**: Quill draws on its own grid of whole window pixels, so it fits plenty
  of code on screen. Ctrl+= and Ctrl+- zoom, Ctrl+0 resets. F1 lists every shortcut.
- Files keep their encoding (the computer's own character set, or UTF-8) and line endings.
- Only the computer's owner (and operators) can open Quill, like Files.

## Other languages

Computers now run programs written in Python, Ruby, Rust, Go, Java, C#, C and C++, as well as Lua.
Each language has a compiler, written in Java and part of the mod, which turns the program into Lua,
and a library in the ROM which the compiled program uses. Nothing is downloaded and nothing runs
outside the computer: a compiled program can do exactly what a Lua program can, and no more.

- **Running a program.** Type the file's name (`hello.py`, `main.rs one two`) as you would for a Lua
  program, or use the language's own program: `python`, `ruby`, `rust`, `golang`, `java`, `csharp`,
  `c` and `cpp`. Go's is `golang` because turtles already have a `go` program. `help languages`
  lists them, and each language has its own help page saying what works and what does not.
- **Mistakes first.** The program is checked before it runs. Mistakes are shown the way the real
  compiler shows them (CPython, Ruby, rustc, gc, javac, the C# compiler, clang), with the line and a
  marker under the place. Errors while it runs name the program's own file and line.
- **Output that matches the real thing.** Each language has test programs whose output was recorded
  from the real toolchain, and the computer's output must match it byte for byte: Python 56 programs
  and 534 snippets (CPython 3.10), Rust 64 programs (rustc 1.97), Java 93 programs and 50 compile
  errors (JDK 21), C# 118 programs and 54 compile errors (.NET 8), C 78 programs and 68 compile errors
  and C++ 117 programs and 73 compile errors (clang 21), Go 176 programs and 90 compile errors, Ruby 83
  sets of test cases. In all, over 2,000 tests check the compilers.
- **Tested by attackers.** After the languages were built, three separate testers spent their time
  trying to break them with real programs, computer programs, hostile input and Ctrl+T at every stage.
  They found 63 problems and fixed all but a handful; the known limits left are listed in each language's
  help page.
- **The computer.** Each language reaches the terminal, turtles, redstone, peripherals, rednet, files
  and events in its own way: modules in Python and Ruby, the `cc` crate in Rust, `cc/...` packages in
  Go, `cc` classes in Java and C#. Each also has a way to call any Lua function by name.
- **Long programs keep running.** A long computation pauses for a moment about once a second of real
  time, so the computer never stops it for running too long. Events which arrive meanwhile are kept
  for the program. Ctrl+T stops it, and catch-all handlers
  (`except:`, `catch (Exception)`, `catch (...)`) cannot swallow that, though `finally` blocks run.
- **Compiling in the background.** A compile runs on its own thread, so even a big program never
  freezes the computer, and events which arrive while it compiles are kept for the program. Ctrl+T
  stops a compile. Limits: 1 MiB of source, 30 seconds per compile, 8 compiles at once on one
  computer, and 2 compiler threads with at most 64 waiting compiles for the whole server.
- **Plain messages at Lua's limits.** Lua allows 200 levels of nesting and 200 local variables in one
  function. A program which passes one gets a plain message at its line ("This function has too many
  variables to run on a computer...") instead of a Lua error.
- **Quill** colours, indents and completes all eight languages (keywords, built-ins and the
  computer's APIs), shows their mistakes as you type, and runs them with F5.

What each language covers, in short (the help pages have the details):
- **Python 3.10**: the whole language, including classes, generators, decorators, f-strings, `match`
  and unlimited integers, with tracebacks like CPython's; 61 standard library modules, `open()` on
  the computer's files, and an interactive prompt. Not there: `async`/`await`, threads.
- **Ruby**: classes and modules, blocks, procs and lambdas, `Comparable`/`Enumerable`, exceptions with
  `retry` and `ensure`, pattern matching, heredocs, exact big integers, `Set` and `JSON`, and a prompt.
  Not there: threads, fibers, refinements, `eval` of strings, `Rational`/`Complex`.
- **Rust**: structs, enums, traits and generics, trait objects, closures and iterators, `?`, pattern
  matching, `Rc`/`RefCell`, the std collections, exact 64 and 128-bit integers with overflow checks,
  `Drop`, and the `rand` crate. Not there: the borrow checker, `macro_rules!`, threads, async.
- **Go 1.22**: the whole language including generics, goroutines, channels and `select`, `defer` and
  `recover`, exact 64-bit integers, and about 25 standard packages. Programs are one file.
- **Java 21**: classes, interfaces, records, enums, generics, lambdas, switch patterns, the collections,
  streams, `BigInteger`, regex, `String.format`, and threads which take turns.
- **C# 12**: classes, structs, records, properties, events, generics, LINQ, iterators, `async`/`await`,
  tuples, pattern matching, the collections, `BigInteger` and `Regex`.
- **C**: C99 to C17 with exact integer widths and wrapping, pointers and the memory model, VLAs, bit-fields,
  designated initializers, variadic functions, `printf`/`scanf` with every specifier, `FILE*` on the computer's
  files and glibc's `rand`. A crash ends with "Segmentation fault" as on a real machine, and `cc.h` reaches
  the computer. Not there: `setjmp`/`longjmp`, signals, threads, wide characters.
- **C++**: C++17 and C++20 as usually written: classes with constructors and destructors running at exactly the
  right moments, multiple and virtual inheritance, templates, lambdas, exceptions, `<=>`, and most of the
  standard library (strings, streams, `vector`, `map`, `unordered_map`, algorithms, smart pointers, `optional`,
  `variant`), with `<cc>` for the computer. Not there: pointers to members, coroutines, modules, ranges,
  `<format>`, `<regex>`.

## Pasting and files

- **Multi-line paste.** Ctrl+V now sends the whole clipboard: every line, tabs kept, CRLF and CR
  turned into LF. The `paste` event keeps the first line as its first argument, at most 512 bytes
  as before, so `read()` and old programs behave the same. The full text is a new second argument:
  `local _, firstLine, fullText = os.pullEvent("paste")`.
- **No paste limit.** Pastes up to 30 KiB go in one packet. Larger ones go through a new chunked
  transfer: 30 KiB chunks, at most 240 KiB in flight before the server acknowledges, checked
  with SHA-256, delivered as one `paste` event. Default limit 16 MiB (`upload_max_size`, up to
  1 GiB).
- **Owners.** A computer now remembers the player who placed it (turtles already did; a pocket
  computer belongs to whoever holds it). Paste to file, the file browser, the Code Tablet and the
  Turtle Dock's install, reboot and tool swap go around the computer's own program, so only its
  owner, operators and the host of a single-player world can use them. Server setting
  `file_access`: `OWNER` (default), `OPERATORS` or `EVERYONE`. Computers placed before this
  update have no owner: break one and place it again to own it.
- **Paste to file.** Ctrl+Shift+V, or the new sidebar button, writes the clipboard straight to a
  file on the computer. Works while a program is running and while the computer is off, so a
  broken `startup.lua` can be replaced without pastebin. Exact UTF-8 bytes or CC's charset,
  your choice. Asks before replacing a file.
- **File browser.** New sidebar button. Browse the computer's files, export a file to
  `.minecraft/computercraft/exports/computer_<id>/`, open that folder, import with a file picker
  or by dropping files on the browser. Imports go straight into the folder being browsed.
  Exports go out a few chunks at a time, as fast as the connection takes them, up to 256 MiB.
- **Clipboard API.** `clipboard.set(text)` copies text to the clipboard of the player typing on
  the computer (whoever typed on it in the last 5 seconds, while its screen is open), at most 4
  times a second. Programs can never read the clipboard. Server switch: `clipboard_access`.
  Player switch: `clipboard_from_computers`.
- **Bigger disks.** Computers default to 1 GiB, floppies to 64 MiB. 0 means no limit. Existing
  config files keep their old values. On a public server, set lower limits.

## Editor

`edit` is rewritten (modules in `rom/modules/main/cc/internal/edit/`):

- Selection with Shift + arrows/Home/End/PgUp/PgDn, Ctrl+A, mouse drag, double-click a word.
- Ctrl+C, Ctrl+X, Ctrl+V (multi-line, one undo step). Uses `clipboard.set` when available.
- Undo and redo: Ctrl+Z, Ctrl+Y, Ctrl+Shift+Z. Typing is grouped.
- Line numbers (`edit.line_numbers`), real tab display (`edit.tab_width`, files saved unchanged).
- Tab and Shift+Tab indent and unindent a selection. Auto-indent after `function`, `then`, `do`,
  `repeat` and open brackets; `end`, `else`, `until` move back a level as you type them.
- Highlighting that is right across multi-line strings and comments.
- Bracket and block matching (`function` ... `end`).
- Find (Ctrl+F), Replace and Replace all (Ctrl+H), Go to line (Ctrl+G), all in the menu too.
- The menu opens when you tap Ctrl (press and release), so Ctrl shortcuts work.
- Tested on a 10 MB, 252,000-line file: opens in under a second, 1 to 2 ms per keystroke.

## Performance

- **Incremental terminal sync.** Computers and monitors send only the rows that changed, plus how
  far the screen scrolled. One changed row on a 51 x 19 terminal is about 150 bytes instead of
  about 2 KB. A client that misses an update asks for a full copy and gets one. Viewers that
  share a base version share one update instead of one copy each.
- **Scrolling allocates nothing.** Row buffers are reused instead of rebuilt.
- **Wired networks.** Shortest-path routes are cached per node until the network changes,
  instead of being searched again for every packet.
- **Monitor bandwidth** now counts every copy sent, not one per monitor.
- **File work stays off the server thread.** Paste to file, the file browser and the Turtle Dock
  read and write files on their own thread, so a big file or folder never stalls the game.

## Fixes

- Turtle command queue was used from two threads without locking. Now thread safe.
- Replies (`task_complete`, `turtle_response`, HTTP results) were dropped when the event queue
  was full, leaving the waiting call stuck forever. They now get extra room.
- Drag-and-drop uploads allocated memory for client-declared sizes on the network thread. Memory
  is now allocated on the server thread, against a server-wide budget, after the upload is
  accepted. An upload that stalls for 30 seconds loses its room when someone else needs it.
- Each computer's event queue holds at most 64 MiB of pasted text and dropped files, on top of
  the old limit of 256 events.
- Upload slice bounds check could overflow.
- HTTP `max_download` and `max_upload` rules above 2 GiB wrapped around (4 GiB meant no limit,
  3 GiB blocked everything). A response size check could overflow.

## New blocks and items

Models and textures are built in Blender from `blender_assets/build_all.py`.

- **Code Tablet.** Sneak and use on a computer or turtle you own to link. Use anywhere in the same
  dimension (within `code_tablet_range`, 256 blocks) to open its full screen: console, typing,
  paste, paste to file, file browser, power and terminate. Access (owner and lock) is checked
  again on every use.
- **Logic Analyzer.** Use on a block to list its peripheral (types and every method, click to
  copy) and the wired network it is on. Sneak and use on a cable or modem to watch that network's
  packets in a corner of the screen, rednet messages decoded.
- **Fiber Optic Cable.** A six-way cable for wired networks. Lights up while packets cross it;
  the analyzer shows its packet rate.
- **Quantum Relay.** Bridges the wired network it touches to wireless and ender modems in every
  dimension. Relays never forward what another relay sent, so they cannot loop. Peripheral
  `quantum_relay`: `isEnabled`, `setEnabled`, `getStats`.
- **Turtle Dock.** Refuels every turtle next to it from its fuel slot. For turtles you own, it
  installs the files of a floppy disk and reboots them, reboots them on demand, and swaps the left
  or right tool of the turtle on top.
- **Holoprojector.** A terminal peripheral drawn as a floating, see-through screen above the
  block. Works with `term.redirect`. Extra functions: `setSize`, `setScale`, `getScale`,
  `setOpacity`, `getOpacity`.
- **Next-Gen look.** New models and textures for computers, turtles and wireless modems, as a
  built-in resource pack. On by default on Fabric; on Forge, turn it on under Resource Packs.

## Build

- Builds with Java 25 (Fabric Loom needs it); `build.ps1` points Gradle at the JDK.
- Javadoc on Windows failed on a multi-line footer; now one line.
- The Forge client test task (`runGametestClient`) lost the JVM's module flags under Gradle 9 and
  could not start; fixed. It now also builds the test mod first, and a second run no longer
  crashes when the test world from the first one is still there.
- `build.ps1` creates the folders the in-game test servers need before they start.
- The client test game is muted completely (it used to mute only music and ambient sound).
