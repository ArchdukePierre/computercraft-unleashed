import json
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
P = os.path.join(ROOT, "projects")

NAME = "ComputerCraft: Unleashed"
SHORT = ("An unofficial fork of CC: Tweaked. Computers and turtles that keep running when you walk away, code in Lua, "
         "Python, Ruby, Rust, Go, Java, C#, C or C++, and machines for them to run: solar and fusion power, a quantum "
         "processor, quantum links, a particle collider, force fields and an AR lens.")
LONG = """An unofficial fork of CC: Tweaked.

Computers and turtles that keep running when you walk away. Write their programs in Lua, Python, Ruby, Rust, Go, Java,
C#, C or C++. Then build machines for them to run: solar panels and capacitor banks, a fusion reactor that a program
has to keep stable, a quantum processor, quantum links that send items between worlds, a particle collider that makes
exotic matter, force field generators, and an AR lens that draws your programs over your view.

ComputerCraft was created by Daniel Ratcliffe. CC: Tweaked is by SquidDev and its contributors."""
CREDITS = "ComputerCraft by Daniel Ratcliffe (dan200). CC: Tweaked by SquidDev, Aaron Mills and contributors."
LOGO = "unleashed_logo.png"
ICON = "unleashed_icon.png"


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read()


def write(path, text):
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(text)


def replace_once(text, old, new, what):
    if new in text and old not in text:
        return text
    assert text.count(old) == 1, f"{what}: expected one '{old[:60]}'"
    return text.replace(old, new)


has_logo = os.path.exists(os.path.join(P, "common", "src", "main", "resources", LOGO))
has_icon = os.path.exists(os.path.join(P, "common", "src", "main", "resources", ICON))

path = os.path.join(P, "forge", "src", "main", "resources", "META-INF", "mods.toml")
toml = read(path)
toml = re.sub(r'issueTrackerURL="[^"]*"\n', "", toml)
toml = re.sub(r'displayURL="[^"]*"\n', "", toml)
toml = re.sub(r'updateJSONURL = "[^"]*"\n', "", toml)
if has_logo:
    toml = re.sub(r'logoFile="[^"]*"', f'logoFile="{LOGO}"', toml)
toml = re.sub(r'displayName="[^"]*"', f'displayName="{NAME}"', toml)
toml = re.sub(r'credits="[^"]*"', f'credits="{CREDITS}"', toml)
toml = re.sub(r'authors="[^"]*"', 'authors="Archduke"', toml)
toml = re.sub(r"description='''\n.*?\n'''", "description='''\n" + LONG + "\n'''", toml, flags=re.S)
write(path, toml)

path = os.path.join(P, "fabric", "src", "main", "resources", "fabric.mod.json")
data = json.loads(read(path))
out = {}
for key, value in data.items():
    if key == "name":
        value = NAME
    elif key == "description":
        value = SHORT
    elif key == "icon":
        value = ICON if has_icon else value
    elif key == "contact":
        continue
    elif key == "authors":
        out["authors"] = ["Archduke"]
        out["contributors"] = ["Daniel Ratcliffe (ComputerCraft)", "SquidDev (CC: Tweaked)", "Aaron Mills"]
        continue
    out[key] = value
write(path, json.dumps(out, indent=4, ensure_ascii=False) + "\n")

path = os.path.join(P, "common", "src", "datagen", "java", "dan200", "computercraft", "data", "LanguageProvider.java")
java = read(path)
java = replace_once(java, 'add("itemGroup.computercraft", "ComputerCraft");', f'add("itemGroup.computercraft", "{NAME}");', "tab")
java = replace_once(java, 'add("resourcepack.computercraft.nextgen", "CC: Tweaked Next-Gen look");',
                    f'add("resourcepack.computercraft.nextgen", "{NAME} look");', "pack")
write(path, java)

path = os.path.join(P, "common", "src", "generated", "resources", "assets", "computercraft", "lang", "en_us.json")
text = read(path)
text = text.replace('"itemGroup.computercraft": "ComputerCraft",', f'"itemGroup.computercraft": "{NAME}",')
text = text.replace('"resourcepack.computercraft.nextgen": "CC: Tweaked Next-Gen look",', f'"resourcepack.computercraft.nextgen": "{NAME} look",')
write(path, text)

lang = os.path.join(P, "common", "src", "main", "resources", "assets", "computercraft", "lang")
for file in sorted(os.listdir(lang)):
    path = os.path.join(lang, file)
    text = read(path)
    new = re.sub(r'("itemGroup\.computercraft": )"[^"]*"', lambda m: m.group(1) + json.dumps(NAME), text)
    if new != text:
        write(path, new)

path = os.path.join(P, "common", "src", "datagen", "java", "dan200", "computercraft", "data", "DataProviders.java")
java = read(path)
java = replace_once(java, 'Component.literal("CC: Tweaked"),', f'Component.literal("{NAME}"),', "pack.mcmeta")
write(path, java)

path = os.path.join(P, "common", "src", "generated", "resources", "pack.mcmeta")
write(path, read(path).replace('{"text": "CC: Tweaked"}', '{"text": "' + NAME + '"}'))

path = os.path.join(P, "common", "src", "main", "resources", "resourcepacks", "nextgen", "pack.mcmeta")
write(path, read(path).replace('"CC: Tweaked Next-Gen look"', '"' + NAME + ' look"'))

path = os.path.join(P, "common", "src", "client", "java", "dan200", "computercraft", "client", "gui", "home", "HomePreferences.java")
write(path, read(path).replace('"CC: Tweaked home screen"', '"' + NAME + ' home screen"'))

print("renamed; logo", "wired" if has_logo else "not found yet", "| icon", "wired" if has_icon else "not found yet")
