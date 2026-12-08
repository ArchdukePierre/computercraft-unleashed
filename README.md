<!--
SPDX-FileCopyrightText: 2026 Archduke

SPDX-License-Identifier: MPL-2.0
-->

<img alt="ComputerCraft: Unleashed" src="./doc/unleashed/logo.png" width="160">

# ComputerCraft: Unleashed

**An unofficial fork of [CC: Tweaked](https://github.com/cc-tweaked/CC-Tweaked) for Minecraft 1.20.1, on Forge and
Fabric.**

Computers and turtles that keep running when you walk away. Write their programs in Lua, Python, Ruby, Rust, Go,
Java, C#, C or C++. Then build the power plants, factories, lights and machines for them to run. Every new machine
does nothing until a program tells it to.

It replaces CC: Tweaked (the mod id is still `computercraft`), so do not install both. Worlds, programs and CC: Tweaked
addons keep working.

The mod is free and always will be. This is its full source.

<img alt="The home screen" src="./doc/unleashed/home_screen.png" width="49%"> <img alt="Quill, the code editor" src="./doc/unleashed/quill.png" width="49%">

## What it adds

**Computers**
- They keep running. A computer or turtle that is on keeps its own chunk loaded, so programs and machines carry on
  with no one near. Server owners set the limit per player.
- A home screen of apps. Terminal, Files, Quill, Edit, Paint, Help, Guide, Handbook, Sharing and your own programs.
- Quill, a code editor: tabs, colours, find and replace, suggestions for every API, errors underlined as you type,
  F5 to run.
- Sharing. A computer is private to whoever placed it. Add a friend, or set a password so others can watch it live
  without changing anything.
- The Handbook app: the whole manual on the computer, with a search box.

**Nine languages.** Lua, Python 3.10, Ruby, Rust, Go, Java 21, C# 12, C and C++. Type `hello.py` or `main.rs` and it
runs. Each language reaches the terminal, turtles, redstone, peripherals, rednet and files, and every machine in the
mod is a typed device in each one.

**Power and machines**
- Cables that carry power and data. A Grid Interface makes every machine on a grid a peripheral of one computer.
- Boilers and steam turbines, hydro, wind, solar, RTGs, a fission reactor and a fusion reactor.
- Wind turbines sized from their tower: a 48 block tower carries a rotor 54 blocks across.
- Electric furnace, crusher, arc furnace and centrifuge, with JEI pages.
- Bulbs, lamps, chandeliers and light panels in any colour, run by programs.
- Five new ores and four tiers of machines, from bronze and steam to fusion.

**Storage and transport**
- The Vault: every chest, barrel and shulker box near it in one list, searchable from a computer or a pocket computer.
- The Auto Sorter: drop anything in the chest on top and it goes where it belongs. Works with Sophisticated Storage.
- Quantum teleporters for players, mobs and items, at any distance and in any dimension.

**Learning it in game.** Hold G over any item for an animated guide of how to build and use it. The Handbook app and
[the printed handbook](./overhaul/book/UNLEASHED_HANDBOOK.pdf) carry the same chapters.

<img alt="A giant wind turbine" src="./doc/unleashed/wind_turbine.png" width="49%"> <img alt="The Handbook app" src="./doc/unleashed/handbook.png" width="49%">

## How the other languages run

Every language is compiled to Lua inside the mod, and that Lua runs in the same sandbox as any other ComputerCraft
program. No compiler, JVM or native code runs on the server, and nothing is downloaded. A Rust or C++ program can do
exactly what a Lua program can, and nothing more.

The compilers run on two background threads, never on the game's own thread. Each compile has a time limit and a
memory limit, and a program can be at most 1 MiB, so a hostile program can not hold up the server. If you find a way
around that, please open an issue.

## Building

You need Java 25 to run the build (the mod itself targets Java 17, like every 1.20.1 mod).

```
./gradlew assemble
```

The jars land in `projects/forge/build/libs/` and `projects/fabric/build/libs/`. `./gradlew check` runs the tests:
the Java tests, the Lua tests, more than 2,000 language tests and the in-game tests on both loaders. More in
[overhaul/BUILDING.md](./overhaul/BUILDING.md). What changed in each release is in
[overhaul/CHANGELOG.md](./overhaul/CHANGELOG.md).

## Licence and credits

ComputerCraft was created by Daniel Ratcliffe (dan200). CC: Tweaked is by SquidDev and its contributors. This fork is
by Archduke.

The code is under the [Mozilla Public License 2.0](./LICENSES/MPL-2.0.txt). The original ComputerCraft art (textures,
models, the terminal font and the help pages) is under the [ComputerCraft Public License](./LICENSES/LicenseRef-CCPL.txt),
which forbids any commercial use. `REUSE.toml` says which licence covers each file.

This project is not made by or affiliated with the CC: Tweaked developers, Mojang or Microsoft.
