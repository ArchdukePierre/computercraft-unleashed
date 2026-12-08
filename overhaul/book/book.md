%part I | Basics

# About this book

## What it covers
This book covers ComputerCraft: Unleashed 1.122.0 for Minecraft 1.20.1, on Forge and on Fabric. It has four parts.

| Part | Contents |
|---|---|
| I. Basics | The mod, installing it, and the computer: home screen, Quill, files, paste. |
| II. Playing | Ores, tiers, the power grid, every machine, lights, advancements. |
| III. Programming | Running programs, the rules a program must follow, all nine languages, worked examples. |
| IV. Reference | Every device, API, library function, event and recipe, generated from the mod's source. |

## How entries are laid out
Every machine in Part II has the same fields, in the same order.

| Field | Meaning |
|---|---|
| Peripheral type | The name `peripheral.getType` gives. Programs find the machine by it. |
| Tier | The tier whose materials it is built from (chapter 5). |
| Casing | The machine casing in its recipe, if any. |
| Power | FE a tick it makes or uses. |
| Starts | What a program must do before the machine does anything. |

Every method in Part IV has the same fields: its call line, what it does, its arguments, and what it returns.

## Conventions
- `code` marks something typed on a computer, a file name, or a name in a program.
- Method names are given in Lua form (`getRotorSpeed`). Each language writes them its own way; section 16.4 gives the rule for each.
- In call lines, an argument in square brackets is optional: `start([count])`.
- Types: `number`, `string`, `boolean`, `table`, `nil`, `any`. `number|nil` means either.
- FE is Forge Energy, the power unit. FE/t is FE a tick; there are 20 ticks a second.
- y values are block heights. Sea level is y 63.
- "Tier 1" to "Tier 4" refer to the ladder in chapter 5.

# The mod

## What it is
ComputerCraft: Unleashed is an unofficial fork of CC: Tweaked. It keeps everything CC: Tweaked has: computers, turtles, monitors, modems, printers, speakers, disk drives, Lua and the CraftOS shell. It adds:
- computers and turtles that keep running when no player is near,
- a home screen of apps and Quill, a code editor,
- eight compiled languages next to Lua: Python, Ruby, Rust, Go, Java, C#, C and C++,
- a power grid with generators from a boiler to a fusion reactor,
- factories, lights, five new ores and four tiers of machines,
- quantum, particle physics, force field and AR machines,
- JEI pages for every machine recipe.

Every new machine is a peripheral. Every new machine does nothing until a program tells it to.

## Credits and license
ComputerCraft was created by Daniel Ratcliffe (dan200). CC: Tweaked is by SquidDev and its contributors. This fork is by Archduke. The code is under the Mozilla Public License 2.0. The original ComputerCraft art (textures, models, the terminal font, help pages) is under the ComputerCraft Public License, which forbids commercial use. The mod is free.

## Installing

| Loader | Needs |
|---|---|
| Forge | Forge 47.1.0 or newer (47.x) for Minecraft 1.20.1. |
| Fabric | Fabric Loader 0.14.21 or newer and Fabric API 0.86.1 or newer. |
| Both | Java 17. |

Put the jar in the `mods` folder. Do not install CC: Tweaked with it: both use the mod id `computercraft`, and this one replaces it. Worlds, programs and CC: Tweaked addons from CC: Tweaked 1.122.0 keep working.

Optional: JEI. With it, every crafting recipe and every machine recipe shows in game (chapter 8).

## Settings
Server settings are in the world's `serverconfig/computercraft-server.toml`. The ones this fork adds or changes:

| Setting | Default | Does |
|---|---|---|
| `keep_loaded` | on | Running computers and turtles keep their chunk loaded. Has limits per player and per world. |
| `file_access` | `OWNER` | Who may use the file browser, paste to file and the Code Tablet: `OWNER`, `OPERATORS` or `EVERYONE`. |
| `upload_max_size` | 16 MiB | Largest paste or upload. Up to 1 GiB. |
| `clipboard_access` | on | Whether programs may copy text to a player's clipboard. |
| `code_tablet_range` | 256 | Blocks a Code Tablet reaches. |
| `computer_space_limit` | 1 GiB | Disk space of each computer. 0 means no limit. |
| `floppy_space_limit` | 64 MiB | Disk space of each floppy. 0 means no limit. |
| `fission_meltdown` | on | Off: an overheating reactor shuts itself down instead of melting down. |

Players can turn off `clipboard_from_computers` in their client settings.

# The computer

## Placing and owning
A computer remembers the player who placed it. A turtle belongs to whoever placed it; a pocket computer to whoever holds it. A computer placed before this mod was installed has no owner: anyone can use it until it is broken and placed again.

A computer is private. Only its owner, the friends the owner adds, and operators can open it. The host of a single-player world counts as an operator. Section 3.2 covers sharing.

## Sharing a computer
@@figure computers/sharing 3 | Three players round one computer: the owner, a friend, and one who knows the password.

The Sharing app on the home screen decides who else can open a computer. Only the owner and operators can change it.

| Who | Can do | How |
|---|---|---|
| Owner | Everything. | Place the computer. |
| Friend | Use the screen, and browse, edit and replace its files, as the owner does. | The owner chooses **Add a friend** and clicks a name. The list shows the players in the world now, nearest first. |
| Watcher | See the screen as it runs and read every file, in the file browser and in Quill. Cannot type, click, paste, change a file, or turn the computer on or off. | The owner sets a password. Anyone else who opens the computer is asked for it. |
| Everyone | Use the screen. The files stay with the owner and friends. | The owner switches on **Anyone can use this computer**. For shops and public terminals. |
| Operator | Everything, on every computer. | Server permission level 2. |

- A watcher sees **Watching: you can read, not type** above the screen.
- A new password, or removing it, locks out everyone who had the old one. Five wrong tries in a minute and a player must wait.
- Removing a friend or changing the password closes that player's screen at once.
- A computer keeps its sharing when it is broken and placed again: it goes with the computer's ID.
- A watcher of a turtle sees its screen, not its inventory.
- Passwords are stored as salted hashes, never as text.

@@note tip Servers: `private_computers = false` in the server config gives the old behaviour, where anyone can use any computer its owner has not made private.

## Keeping running
A computer or turtle that is on keeps its own chunk loaded, at the lowest level that still runs blocks: no mobs spawn there and no random ticks happen. A turtle's chunk moves with it. A machine attached to a running computer keeps its chunk too. Everything comes back after a server restart. `/computercraft kept` lists every kept chunk.

## The home screen
Computers, pocket computers and the Code Tablet open on a home screen: app icons on frosted glass over a small landscape. The landscape uses the game's block textures, follows the time of day and the weather, and differs in the Nether and the End.

| App | Does |
|---|---|
| Terminal | The CraftOS shell. |
| Files | Browse, import and export the computer's files. |
| Quill | The code editor (section 3.6). |
| Lua | The Lua prompt. |
| Edit | The terminal editor, `edit`. |
| Paint | `paint` (colour computers only). |
| Worm, Adventure | Games. |
| Help | The help pages. |
| Guide | Every block's guide, by group (section 3.9). |
| Handbook | This book, on the computer: the same chapters, tables and recipes, with a search box. |
| Vault | Find and take anything in your storage (chapter 12). |
| Sharing | Who can use or watch this computer (section 3.2). |
| Paste | Paste the clipboard into a file. |
| Settings | Rename the computer; start on the home screen or not. |
| Power | Turn off, restart or turn on. |
| Your programs | Every `.lua` file and file without an extension in the top folder, with an icon from its name. |

Right-click a program to open it in Quill. An app that runs a program sends its command to the shell prompt, as if typed. Programs see this as a `home_launch` event.

| Key or action | Does |
|---|---|
| Top sidebar button | Switch between home screen and terminal. |
| Typing on the home screen | Switches to the terminal and types there. |
| Arrow keys, Tab | Move between apps. |
| Enter | Open the selected app. |
| Mouse wheel, sideways drag | Change page. |
| Escape | Close a dialog. |

The owner sees the home screen first. Other players see the terminal.

## Files, paste and the clipboard

| Action | How |
|---|---|
| Paste text | Ctrl+V. The whole clipboard, every line. No size limit up to `upload_max_size`. |
| Paste into a file | Ctrl+Shift+V or the sidebar button. Works while a program runs and while the computer is off. |
| Import files | Files app or sidebar button: pick files, or drop them on the window. |
| Export a file | Files app. Goes to `.minecraft/computercraft/exports/computer_<id>/`. |
| Copy from a program | `clipboard.set(text)`. Programs can never read the clipboard. |

A paste reaches programs as a `paste` event: `local _, firstLine, fullText = os.pullEvent("paste")`.

## Quill
Quill is the code editor. Open it from the home screen dock, by right-clicking a program, or by double-clicking a file in Files.

| Part | Does |
|---|---|
| Explorer | The computer's folders as a tree. New file, new folder, rename, delete. |
| Tabs | One per open file. A gold dot marks unsaved changes. |
| Code view | Colours for all nine languages, line numbers, indent guides, bracket matching. |
| Suggestions | API functions, keywords and words in the file. |
| Errors | Checked as you type: red underline, a dot by the line number, the message on hover. |
| Run panel | The computer's terminal under the code. |

| Key | Does |
|---|---|
| F5 | Save and run. |
| Shift+F5 | Stop the program. |
| Ctrl+S | Save. |
| Ctrl+F, Ctrl+H | Find; find and replace. |
| Ctrl+G | Go to line. |
| Ctrl+Space | Ask for suggestions. |
| Ctrl+/ | Comment or uncomment lines. |
| Tab, Shift+Tab | Indent, unindent. |
| Alt+Up, Alt+Down | Move lines. |
| Shift+Alt+Up, Shift+Alt+Down | Copy lines. |
| Ctrl+D | Select the next match. |
| Ctrl+X, Ctrl+C with nothing selected | Cut or copy the whole line. |
| Ctrl+Z, Ctrl+Y | Undo, redo. |
| Ctrl+` | Show or hide the terminal panel. |
| Ctrl+=, Ctrl+-, Ctrl+0 | Zoom in, out, reset. |
| F1 | List every shortcut. |

Files keep their encoding and line endings. Open files stay open for the whole game session.

## The edit program
`edit` in the terminal has selection (Shift with arrows, mouse drag, double-click a word), Ctrl+C, Ctrl+X, Ctrl+V, undo (Ctrl+Z) and redo (Ctrl+Y), line numbers (setting `edit.line_numbers`), auto-indent, bracket matching, find (Ctrl+F), replace (Ctrl+H) and go to line (Ctrl+G). Tap Ctrl to open its menu.

## Equipment for computers
@@figure computers/monitors 4 | Advanced monitors show colour and are touch screens.


| Item | Does |
|---|---|
| Code Tablet | Sneak and use on a computer or turtle you own to link it. Use anywhere within `code_tablet_range` in the same dimension to open its screen. |
| Logic Analyzer | Use on a block: lists its peripheral type and every method. Sneak and use on a cable or modem: shows the packets on that network. |
| Fiber Optic Cable | A wired-network cable that lights up while packets cross it. |
| Quantum Relay | Joins the wired network it touches to wireless and ender modems in every dimension. |
| Turtle Dock | Refuels turtles beside it; installs a floppy's files on turtles you own and reboots them; swaps tools. |
| Holoprojector | A see-through terminal floating above the block. Works with `term.redirect`. |

## Help in the game
There are three kinds of help in the game.

| Help | Opens with | Holds |
|---|---|---|
| The guide | Hold G over any block or item of the mod, in an inventory or in JEI. Or the Guide app. | 49 short scenes. Each one builds a machine step by step, with notes on what to connect and which functions a program calls. |
| The handbook | The Handbook app on the home screen. | This book. |
| Help pages | `help` at the shell. | One page a topic. `help unleashed` lists what this fork adds, `help progress` the tier ladder, `help languages` the languages. |

@@figure computers/basics 4 | A guide scene. Left and Right change step, Space pauses, R replays, drag turns the view, the wheel zooms.

%part II | Playing

# Ores and materials

## The five ores
@@figure materials/ores 7 | The five ores, in stone and in deepslate. A crusher doubles what each raw ore gives.

All five are found in the overworld, in stone and in deepslate. Each drops its raw metal; silk touch drops the ore.

@@ores

## Processing
Raw metal smelts into an ingot in a furnace or blast furnace. A crusher turns one ore into two dusts, and dust smelts into an ingot, so crushing doubles the yield. Nine ingots make a block; nine nuggets make an ingot.

@@help materials

## Smelting recipes
@@smelting

# Tiers

## The ladder
@@figure materials/tiers 5 | One machine from each tier. With JEI, press R over any item to see how it is made.

Machines come in four tiers. Each tier needs the metals of the one before it, and each machine is built around the casing of its tier.

@@tiers

## Casings
@@recipes basic_casing advanced_casing reinforced_casing bronze_ingot

@@help progress

# The power grid

## Cables and the Grid Interface
@@figure grid/cables 4 | A grid moves as much power each tick as its weakest cable carries.

@@help power

## Machines on a grid
@@figure grid/interface 4 | A Grid Interface shows every machine on its grid to one computer.

@@machines copper_cable superconductor_cable grid_interface battery_bank capacitor_bank

@@recipes copper_cable superconductor_cable grid_interface battery_bank capacitor_bank

# Generators

## Overview
@@energy

@@machines boiler steam_turbine hydro_turbine wind_turbine photovoltaic_panel rtg fission_reactor fusion_core

## Details
@@figure generators/boiler 5 | Boilers with steam turbines on top: about 100 FE a tick from each boiler at full burn.

@@help generators

@@help energy

## Wind turbine sizes
@@figure wind_turbine/sizes 4 | A turbine on a tower of 48 sections: blades 27 blocks long, 1,453 FE a tick.

@@wind

## Recipes
@@recipes boiler steam_turbine hydro_turbine wind_turbine wind_turbine_tower photovoltaic_panel rtg turbine_blade

# Factories

## The four factories
@@figure factories/line 5 | A processing line: a crusher and furnaces between chests.

@@machines electric_furnace crusher arc_furnace centrifuge

@@help factories

## Machine recipes
Each recipe lists its inputs, its output, any extra output with its chance, the time, and the power drawn. The same pages show in JEI.

@@machine-recipes crusher

@@machine-recipes arc_furnace

@@machine-recipes centrifuge

## Recipes for the factories
@@recipes electric_furnace crusher arc_furnace centrifuge

# Nuclear power

## The fission reactor
@@figure fission/build 7 | A fission reactor with three steam turbines stacked on it: about 2,700 FE a tick.

@@machines fission_reactor rtg

@@help fission

## Fuel
@@recipes fuel_rod

# Fusion power

## The fusion reactor
@@figure fusion/build 5 | A fusion reactor: the core in its ring of field coils, fuelled with deuterium cells.

@@machines fusion_core field_coil

@@help fusion

## Recipes
@@recipes fusion_core field_coil deuterium_cell superconductor_cable

# Lights

## Lamps
@@figure lamps/power 6 | A wall of light panels, each its own colour, set by one program.

@@machines light_bulb table_lamp floor_lamp ceiling_lamp chandelier wall_lamp light_panel

@@help lighting

## Recipes
@@recipes light_bulb table_lamp floor_lamp ceiling_lamp chandelier wall_lamp light_panel led

# Storage
@@lead Find any item you own from anywhere, and never sort a chest by hand again.

## The Vault Core
@@machines vault_core

@@figure vault/core 4 | The Vault app finds iron in the barrels behind the core. What you take arrives in the chest on top.

The Vault Core keeps a list of everything in the chests, barrels and shulker boxes within 16 blocks of it, in every direction. Fill them any way you like.

1. Place the core near your storage.
2. Give it power: a solar panel or a hydro turbine beside it, or a cable. Moving an item costs 1 FE. A light on its side shows it has power.
3. Put a chest or a barrel on top of it. What you take arrives there.
4. Put a computer next to the core and open the Vault app (or type `vault`).

| Key in the Vault app | Does |
|---|---|
| Letters | Narrow the list to items whose name contains them. |
| Up, Down | Choose an item. |
| Enter | Take a stack (64). |
| Tab | Take one. |
| Ctrl | Menu: **Put away** empties the chest on top into storage, next to items of the same kind. **Link** tunes a pocket computer. **Exit**. |

- Storage is any block in the `computercraft:vault_storage` tag: chests, trapped chests, barrels and shulker boxes, and Sophisticated Storage's chests, barrels, limited barrels and shulker boxes. Modpacks can add more.
- A double chest counts once.
- The core holds 200,000 FE and keeps its chunk loaded.
- Only the core's owner can take from it or link to it.
- The app is `rom/programs/vault.lua`. Its settings are at the top. Copy it and change it.

@@note warn A battery bank left on automatic does not push power into the core. Put a generator beside the core, or join both to a cable.

## The Vault Link
@@figure vault/link 2 | A pocket computer with a Vault Link takes from the core at any distance.

A Vault Link puts your storage on a pocket computer.

1. Use the Vault Link on your Vault Core. It is now tuned to that core.
2. Craft it onto a pocket computer, as any pocket upgrade.
3. Open the Vault app on the pocket computer. What you take lands in your inventory.

| Where you are | Cost of one item |
|---|---|
| Same dimension | 1 FE, plus 1 FE for every 64 blocks between you and the core. |
| Another dimension | 64 FE. The core needs an entangled crystal in it. |

The pocket computer's light glows teal while the link is tuned. Standing within 8 blocks of another core of yours, choose **Link** in the app's menu to tune to that one.

## Vault functions
The peripheral type is `vault`, for the core and for a pocket computer with a link.

| Function | Does |
|---|---|
| `list()` | Every kind of item: `name`, `displayName`, `count`. |
| `find(text)` | The items whose name or id contains the text. |
| `count(item)` | How many of an item. |
| `pull(item, [count], [side])` | Core only. Move items into the chest on top, or the block on a side. |
| `store([side])` | Core only. Empty the chest on top, or a side, into storage. |
| `take(item, [count])` | Pocket: into your inventory. Core: into the chest on top. |
| `deliver(item, [count])` | Core only. To the owner, wherever they are. |
| `getCost()` | Pocket only. FE for one item here. |
| `link()` | Pocket only. Tune to your nearest core within 8 blocks. |

## The Auto Sorter
@@machines auto_sorter

@@figure storage/sorter 3 | Cobblestone dropped in the chest on top goes to the barrels that already hold it.

The Auto Sorter looks after the storage joined to it: every container touching it, every container touching those, and so on. It reaches 16 blocks and up to 256 containers. Containers that do not touch the group are left alone.

1. Place it against your chests, barrels or shulker boxes.
2. Give it power, as for the Vault Core. Moving an item costs 1 FE.
3. Put a chest or a barrel on top. Drop anything in it.

It does three jobs.

| Job | What happens |
|---|---|
| Put away | Each item in the container on top goes to the container that already holds that item (the one with the most). If none does, to a container holding things of its kind. If none does, to an empty container. If there is no room, it stays, and the sorter's status says so. |
| Tidy | One container every few ticks: stacks of the same item merge, and everything is put in order, by kind and then by name, empty slots last. |
| Gather | An item scattered over several containers moves to the one holding the most of it. |

Sneak and use the sorter with an empty hand to change what it does. Use it without sneaking to read its status.

| Mode | Puts away | Tidies | Gathers |
|---|---|---|---|
| Sort everything (`all`) | yes | yes | yes |
| Only put away (`input`) | yes | no | no |
| Only tidy (`tidy`) | no | yes | no |
| Off (`off`) | no | no | no |

Items are of 13 kinds. A container's kind is the kind most of its items are.

| Kind | Holds |
|---|---|
| `tools` | Tools, weapons, bows, shields, arrows. |
| `armor` | Armor, elytra, horse armor. |
| `magic` | Potions, enchanted books, brewing and enchanting supplies. |
| `food` | Anything edible. |
| `farming` | Seeds, crops, saplings, flowers, bone meal. |
| `redstone` | Redstone dust and parts, rails, buttons, TNT. |
| `ores` | Ores and raw metal. |
| `metals` | Ingots, gems, nuggets, dusts, metal blocks, coal. |
| `wood` | Logs, planks, wooden parts, leaves. |
| `stone` | Stone, cobblestone, sand, dirt, gravel. |
| `mob_drops` | String, bones, gunpowder, pearls, leather and the like. |
| `blocks` | Every other block. |
| `other` | Every other item. |

- **Sophisticated Storage:** its chests, barrels, limited barrels and shulker boxes are sorted like vanilla ones.
- **Backpacks:** place a Sophisticated backpack on top of the sorter in place of the chest. The sorter empties it into storage. A placed backpack is never filled.
- The chest on top of a sorter or a Vault Core is never sorted.

| Function (`auto_sorter`) | Does |
|---|---|
| `getMode()`, `setMode(mode)` | Read or set the mode: `"all"`, `"input"`, `"tidy"`, `"off"`. |
| `sortNow()` | Tidy every container now, one each tick. Returns how many. |
| `getStorage()` | `containers` and `slots`. |
| `getCategory(item)` | The kind of an item, such as `"metals"`. |
| `getMoved()` | Items moved so far. |

## Recipes
@@recipes vault_core vault_link auto_sorter

# Other machines

## Quantum machines
@@figure quantum_link/pair 4 | Two Quantum Links, one crystal of a pair in each, send items and power to each other.

@@help quantum

## The particle collider
@@figure collider/ring 4 | The collider and its ring of beam pipe.

@@help collider

## The field generator
@@figure field_generator/modes 4 | A field generator picks what its field acts on: items, mobs or players.

@@help fieldgenerator

## AR
@@figure ar/controller 3 | An AR Controller draws over the view of players wearing a linked lens.

@@help ar

## Recipes
@@recipes quantum_processor quantum_link particle_collider beam_pipe field_generator ar_controller ar_lens

# Quantum teleporters
@@lead Two blocks that carry players, mobs and items between any two places, in any dimension.

## Pairing
Teleporters work in pairs. A pair is made with the two crystals of an entangled pair (section 13.1): one crystal in each teleporter. Use the crystal on the teleporter to put it in. Break the teleporter to get it back.

- A Quantum Teleporter pairs only with a Quantum Teleporter, and an item teleporter with an item teleporter.
- Teleporters keep their chunks loaded, so the other end is always there.
- Distance and dimension change the cost, never whether it works.

## The Quantum Teleporter
@@machines quantum_teleporter

@@figure quantum/teleporter 3 | Stand on a linked teleporter and it charges for two seconds.

1. Build two teleporters and give each power.
2. Put one crystal of a pair in each. The emitters light up.
3. Stand on one. Rings of light climb around you for two seconds.
4. You arrive on the other.

| Trip | Cost for each passenger |
|---|---|
| Same dimension | 1,000 FE plus 1 FE a block. |
| Another dimension | 20,000 FE. |
| Dropped items | 100 FE a stack, after half a second. |

- Animals, mobs and dropped items travel too. Riders and their mounts do not.
- Sneak to stand on a teleporter without leaving.
- After arriving, step off and on again to go back.
- The two blocks above the far teleporter must be clear.
- The teleporter holds 250,000 FE. It tells you if a trip needs more than it has.

@@figure quantum/teleporter 4 | You arrive on the other teleporter in a pillar of light.

## The Quantum Item Teleporter
@@machines quantum_item_teleporter

@@figure quantum/item_teleporter 3 | Items fed in on the left arrive in the chest behind the teleporter on the right.

Items put in one item teleporter arrive in the other.

- **In:** a hopper, a pipe, or use a stack on it.
- **Out:** the container behind the far teleporter (the side away from whoever placed it), or else the one below it. A hopper under it can take them too.
- Both directions work at once. Each teleporter holds 9 stacks going out and 9 arrived.
- It sends up to 64 items every half second, for 10 FE an item, or 100 FE an item to another dimension. It holds 100,000 FE.

## Teleporter functions

| Function | On | Does |
|---|---|---|
| `isLinked()` | both | Whether it holds a crystal of a pair. |
| `getPartner()` | both | `x`, `y`, `z` and `dimension` of the other end, or nothing if it is not loaded. |
| `getCost()` | `quantum_teleporter` | FE for one passenger now. |
| `getTrips()` | `quantum_teleporter` | Trips started or ended here. |
| `getSent()`, `getReceived()` | `quantum_item_teleporter` | Items counted out and in. |
| `getEnergy()`, `getEnergyCapacity()` | both | Stored FE. |

| Event | Values |
|---|---|
| `quantum_teleport` | side, `"depart"` or `"arrive"`, the name of who went. |
| `quantum_items` | side, `"sent"` or `"received"`, how many items. |

## Recipes
@@recipes quantum_teleporter quantum_item_teleporter

# Advancements
@@advancements

%part III | Programming

# Running programs

## Languages

| Language | Version | File | Command | Library |
|---|---|---|---|---|
| Lua | 5.2 (Cobalt) | `.lua` or none | `name` | built in |
| Python | 3.10 | `.py` | `python` | `import cc` |
| Ruby |  | `.rb` | `ruby` | `CC` module |
| Rust |  | `.rs` | `rust` | `use cc::...` |
| Go | 1.22 | `.go` | `golang` | `import "cc/..."` |
| Java | 21 | `.java` | `java` | `cc` classes |
| C# | 12 | `.cs` | `csharp` | `cc` classes |
| C | C99 to C17 | `.c` | `c` | `#include <cc.h>` |
| C++ | C++17 and C++20 | `.cpp` | `cpp` | `#include <cc>` |

Type the file name to run it (`hello.py`, `main.rs one two`), or the language's command and the file. Go's command is `golang` because turtles already have a `go` program.

## How programs run
- Every compiler is part of the mod and runs on the computer. The program becomes Lua and runs like a Lua program. Nothing is downloaded.
- A program can do exactly what a Lua program can, and no more.
- The program is checked before it runs. Mistakes show with the line and a marker, in the style of each language's usual compiler.
- A compile runs on its own thread, so it never freezes the computer. Ctrl+T stops it.
- Long computations pause briefly about once a second, so the computer does not stop them for running too long. Events that arrive meanwhile are kept.
- Ctrl+T stops a running program. Catch-all handlers cannot catch it; `finally` blocks still run.

## Limits

| Limit | Value |
|---|---|
| Source size | 1 MiB |
| Compile time | 30 seconds |
| Compiles at once on one computer | 8 |
| Compiler threads on a server | 2, with up to 64 waiting |
| Lua nesting and locals in one function | 200 each |

## Names in each language
Method names change case to fit each language. The method `getRotorSpeed` of a wind turbine is written:

@@naming

Every device class has `find()`, `find_all()`, `wrap(name)`, `name()` and `call(method, args...)`, with the same change of case. `call` runs any method by its Lua name, for anything a class does not list.

# Rules for programs that work
These rules hold in every language. A program that breaks one of them may compile and still do nothing.

## The library is built in
The computer already has the `cc` library in every language. Do not write a module, crate, package, header or class named `cc`, and do not write empty versions of its functions. A program with its own stand-in `cc` compiles, runs, and does nothing.

| Language | Use the library with |
|---|---|
| Python | `import cc`, `from cc import Monitor` |
| Ruby | the `CC` module |
| Rust | `use cc::{term, Monitor, Event};` |
| Go | `import "cc/term"` and the other `cc/...` packages |
| Java, C# | the `cc` classes |
| C | `#include <cc.h>` |
| C++ | `#include <cc>` |

## Use only listed functions
Part IV lists every method. A name that is not there does not exist. Do not copy names from other mods. When a typed method is missing, call the peripheral by name: `peripheral.call(name, "method", args...)` in Lua, `call` on any device class, or the raw call in each language (chapter 16 onward).

## Find devices
Find a device by its type, not by a fixed side: `peripheral.find("wind_turbine")` in Lua, `WindTurbine.find()` in the other languages. On a power grid, machines are named by type and number: `boiler_0`, `lamp_3`. `peripheral.getNames()` lists every name the computer can reach.

## Start the machines
Every machine starts idle and remembers what it was told:

| Machine | Starts | A program must |
|---|---|---|
| Boiler | burn rate 0 | `setBurnRate(rate)` |
| Steam turbine | valve shut | `setValve(v)` and `setLoad(v)` |
| Wind turbine | brake on | `setBrake(false)` and `setPitch(deg)` |
| Hydro turbine | gate shut | `setGate(v)` |
| Fission reactor | every control rod in | `setControlRods(v)` |
| Fusion reactor | cold | `setFieldStrength(v)`, then `ignite()` |
| Factories | idle | `start([count])` |
| Lamps | off | `setOn(true)` |

## Text on screens
Terminals and monitors use the computer's own character set. Use plain ASCII. Accented letters and emoji do not draw. Sizes are in characters. A monitor's text scale goes from 0.5 to 5 (`setTextScale`).

## Waiting
Wait for events with the language's `pull_event`. Use `sleep` in loops that poll a machine. A loop that never waits still works, but wastes the server's time.

## Test first
Before writing a large program, write a short one that prints `peripheral.getNames()`, the type of the device it wants, and one value read from it.

# Lua

## The Lua environment
Lua is the computer's own language. All APIs are global tables: `term`, `os`, `fs`, `peripheral`, `redstone`, `rednet`, `turtle` and the rest (chapter 29 and chapter 30). A peripheral is used through `peripheral.wrap(name)` or `peripheral.find(type)`, which give a table of its methods. Events come from `os.pullEvent([filter])`, which returns the event name and its values.

```
local turbine = peripheral.find("wind_turbine")
turbine.setBrake(false)
while true do
  print(turbine.getRotorSpeed(), turbine.getOutput())
  sleep(1)
end
```

@@help languages

# Python
@@help python

# Ruby
@@help ruby

# Rust
@@help rust

# Go
@@help golang

# Java
@@help java

# C#
@@help csharp

# C
@@help c

# C++
@@help cpp

# Worked examples
All examples are Lua. Every method used is listed in Part IV.

## Light every lamp on a grid
A Grid Interface beside the computer reaches every lamp on its grid.

```
local grid = peripheral.find("grid_interface")
for _, name in ipairs(grid.getNamesRemote()) do
  if name:find("^lamp_") then
    peripheral.call(name, "setColour", 0xFFD080)
    peripheral.call(name, "setBrightness", 15)
    peripheral.call(name, "setOn", true)
  end
end
```

## Run a boiler and steam turbine
The turbine sits on the boiler. The program holds the rotor at 1800 RPM by changing the load.

```
local boiler = peripheral.find("boiler")
local turbine = peripheral.find("steam_turbine")
boiler.setBurnRate(1)
turbine.setValve(1)
local load = 0.1
while true do
  if turbine.isTripped() then turbine.reset() end
  load = math.max(0, math.min(1, load + (turbine.getRotorSpeed() - 1800) * 0.00002))
  turbine.setLoad(load)
  sleep(0.5)
end
```

## Hold a wind turbine at its rated speed
The pitch turns the blades out of the wind when the rotor runs fast, so storms never break it.

```
local wind = peripheral.find("wind_turbine")
wind.setBrake(false)
local pitch = 0
while true do
  local over = wind.getRotorSpeed() / wind.getRatedSpeed() - 1
  pitch = math.max(0, math.min(90, pitch + over * 20))
  wind.setPitch(pitch)
  sleep(0.5)
end
```

## Crush a stack of ore
Put ore in the crusher's input. The `machine_done` event says when the batch has finished.

```
local crusher = peripheral.find("crusher")
crusher.start(64)
local _, side, made, reason = os.pullEvent("machine_done")
print("Made " .. made .. " (" .. reason .. ")")
```

## Keep a fission reactor safe
The program pulls the rods out slowly and pushes them back in when the core gets hot. Above 1200 K it raises an alarm; above 1500 K it scrams.

```
local reactor = peripheral.find("fission_reactor")
local rods = 1
reactor.setControlRods(rods)
while true do
  local t = reactor.getTemperature()
  if t > 1500 then
    reactor.scram()
    print("SCRAM at " .. t .. " K")
    break
  elseif t > 1100 then
    rods = math.min(1, rods + 0.02)
  elseif reactor.getPower() < 0.8 then
    rods = math.max(0, rods - 0.005)
  end
  reactor.setControlRods(rods)
  sleep(0.5)
end
```

## Charge from spare power
A battery bank on `auto` charges from spare grid power and gives it back when generators fall short.

```
local battery = peripheral.find("battery_bank")
battery.setMode("auto")
while true do
  print(("Battery %d%%"):format(battery.getFill() * 100))
  sleep(5)
end
```

%part IV | Reference

# Machines of this fork
Every peripheral this fork adds, in alphabetical order. Methods are in Lua form.

@@reference fork

# Peripherals and APIs from CC: Tweaked
Every peripheral and Java API from CC: Tweaked, in alphabetical order.

@@reference cct

# Lua libraries
The libraries in `rom/apis`, written in Lua.

@@lua-apis

# Events
Every event a computer can receive. Values come after the event name: `local name, a, b = os.pullEvent()`.

@@events

# All recipes

## Crafting
@@all-recipes

## Factory recipes
@@machine-recipes crusher

@@machine-recipes arc_furnace

@@machine-recipes centrifuge
