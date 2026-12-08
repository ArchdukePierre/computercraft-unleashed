# blender_assets

Scripts that build the block and item models, textures and blockstates for the
new Next-Gen content and the ComputerCraft: Unleashed machines, the mod logo,
and the built-in `nextgen` resource pack that re-skins the existing computers,
turtles and wireless modems. Everything is made from cuboids and painted pixel
by pixel in code, so one command rebuilds it all.

## Run

From the repository root:

```
blender.exe -b --factory-startup -P blender_assets/build_all.py
python blender_assets/check_outputs.py
```

Blender 5.2 LTS. A full run takes about 20 seconds plus Blender's start-up.

Options go after a `--`:

- `--no-render` writes the assets and texture sheets, skips the preview renders
  (and the logo)
- `--only new`, `--only unleashed` or `--only pack` builds one part: the
  Next-Gen content, the ComputerCraft: Unleashed machines with the logo, or the
  resource pack
- `--preview TEXT` renders only previews whose name contains TEXT (repeatable;
  `--preview logo` renders just the logo)

`check_outputs.py` needs only plain Python 3. It checks that every JSON parses,
every model and texture a file names exists, animated strips are whole frames,
glowing faces use the model's one emissive texture, the armor layer is 64x32,
the logo is 512 and the icon 128, and that each re-skinned model keeps the
parent, texture variables and render settings of the model it replaces.

## What each script does

- `build_all.py`: entry point. Builds everything, writes it, renders previews.
- `mcmodel.py`: cuboid elements and faces, the game's face corner order and UV
  rules, a UV solver, 90 degree element rotation, display transforms, JSON
  writer, blockstate helper.
- `pixelart.py`: canvas and painting helpers (fills, bevels, seeded noise,
  2x upscale) and a 3x5 font for the texture sheets.
- `output.py`: output paths and the only code that writes files. Writes into
  the mod's own assets are refused unless the file name starts with one of the
  new ids (the six Next-Gen ones and the fourteen Unleashed ones); the only
  other files it allows are `unleashed_logo.png` and `unleashed_icon.png`.
- `assets.py`: in-memory registry of textures, models, blockstates and preview
  jobs. Resolves model parents (including the mod's existing JSON) for previews.
  Also holds flat item previews and preview-only ("scratch") models.
- `new_content.py`: code_tablet, logic_analyzer, fiber_cable, quantum_relay,
  turtle_dock, holoprojector.
- `unleashed_content.py`: the ComputerCraft: Unleashed machines
  (photovoltaic_panel, capacitor_bank, fusion_core, field_coil,
  quantum_processor, quantum_link, particle_collider, beam_pipe,
  field_generator, ar_controller), the items (deuterium_cell,
  entangled_crystal, exotic_matter, ar_lens) and the AR Lens armor layer.
- `logo.py`: renders the mod logo (Blender only): the advanced computer from
  the nextgen pack, rebuilt in memory, with lit materials, light arcs, bloom
  and the name in Segoe UI (Inter from Blender's own fonts if Segoe is
  missing). Rendered at 1024 and box-filtered to 512 and 128.
- `reskin.py`: the resource pack: computers (normal, advanced, command),
  turtles (normal, advanced, dyed) and wireless modems (normal, advanced).
- `scene.py`: turns elements into Blender meshes with the exact game UVs,
  nearest-neighbour materials with the game's face shade, and renders previews
  in Eevee with an orthographic camera.
- `check_outputs.py`: checks the written files, see above.

## Where the outputs go

- New content: `projects/common/src/main/resources/assets/computercraft/`
  under `blockstates/`, `models/block/`, `models/item/`, `textures/block/`,
  `textures/item/` and `textures/models/armor/` (the AR Lens layer). Only files
  named after the new ids.
- Logo: `projects/common/src/main/resources/unleashed_logo.png` (512x512) and
  `unleashed_icon.png` (128x128).
- Resource pack: `projects/common/src/main/resources/resourcepacks/nextgen/`
  with `pack.mcmeta` (pack_format 15), `pack.png` (rendered) and
  `assets/computercraft/models/block/` and `textures/block/` overrides.
- Previews: `blender_assets/previews/`. One PNG per model in the game's GUI
  pose (`new_*`, `reskin_*`; items on `item/generated` are drawn flat, as the
  inventory shows them), scene shots (`new_fiber_cable_network`, `new_lineup`,
  `new_beam_pipe_line`, `new_unleashed_lineup`, `new_ar_lens_worn`), texture
  sheets (`sheet_*`), the logo at 1024 (`logo.png`) and at 512, 128, 64 and 32
  side by side (`logo_sizes.png`), and `written_files.txt`, the list of every
  file the last build wrote.

## Conventions

- Model units are 0..16 per block. Blocks face north, as in vanilla.
  Handheld item models put their screen on the south face, the side the GUI
  shows.
- Every face has an explicit UV. Small faces use a one-texel swatch for a flat
  colour. Recessed faces (screen insets, the dock bay) carry `cullface: north`
  so they take the light of the block in front.
- Textures are 16x16 per frame. Turtle textures stay 32x32 with 2x pixels like
  the originals. Animated textures are frames stacked top to bottom with an
  `.mcmeta`.
- Glowing parts use a texture of their own, named in
  `computercraft:emissive_texture` (Fabric) and lit with
  `forge_data` light 15 on the same faces (Forge), the way `computer_on` does.
  Fabric lights one texture per model, so every glowing face of a model uses
  that one texture (extra glowing bits live in its spare texels).
- Light comes from the top left: highlights on top and left edges, shadow on
  bottom and right edges.
- Flat items use `item/generated` like the mod's other items: `layer0` is the
  whole sprite, `layer1` repeats its glowing part and is the model's
  `computercraft:emissive_texture`, so it glows on Fabric. Forge has no JSON
  switch for an item layer, so there it shows the same colours, lit normally.

## Notes for the Java side

- `fiber_cable`: multipart. Core always (`fiber_cable_core` or
  `fiber_cable_core_active`), one arm per true direction (`fiber_cable_arm` or
  `fiber_cable_arm_active`). The arm points north and is rotated like the
  vanilla piston: east y=90, south y=180, west y=270, up x=270, down x=90.
  `waterlogged` is not used by the models.
- `quantum_relay` (`on`), `turtle_dock` (`facing`, `docked`),
  `holoprojector` (`facing`, `on`) use variant blockstates.
- `code_tablet.json` carries the override for `computercraft:linked` = 1.
- Shapes that are not full cubes: `fiber_cable`, `quantum_relay` (open frame,
  see-through) and `holoprojector` (top at y=7) need `noOcclusion()` and their
  own collision shapes. `turtle_dock` is a full block with a 1 px bay.
- No new model uses transparent texels, so none needs a cutout render layer.
- The re-skinned computers keep the screen where it was, set 1 px in, with the
  cursor overlay on the screen plane. `computer_on.png` and `computer_blink.png`
  also carry a green power LED on the lower panel. The blink is unchanged:
  two frames, 8 ticks each.
- The re-skinned wireless modem is a 2 px plate with a 1 px emitter inside the
  original 12x12x3 box. Turtle modem upgrades use the same face textures and
  pick up the new look.

### ComputerCraft: Unleashed blocks

Every block's item model is its block model in the default state.

| Block | Blockstate properties | Shape |
|---|---|---|
| `photovoltaic_panel` | none | not full: panel top at y=6 on four legs |
| `capacitor_bank` | `facing` (horizontal), `charge` 0..4 | full |
| `fusion_core` | `plasma` 0..3 | full, a 2 px deep round window per side |
| `field_coil` | `powered` | full, windings recessed 2 px |
| `quantum_processor` | `on` | full outline, glass case open on all four sides |
| `quantum_link` | `linked` | full outline, open above the pedestal (y=8) |
| `particle_collider` | `facing` (horizontal), `active` | full, 1 px recesses |
| `beam_pipe` | `north` `south` `east` `west` `up` `down`, `active` | 6x6 tube, 8x8 flanges |
| `field_generator` | `active` | not full: top of the orb at y=15 |
| `ar_controller` | `on` | full, a screen inset on every side |

- `capacitor_bank` and `particle_collider` face north and turn like the
  furnace (east y=90, south y=180, west y=270). The collider's beam ports are
  on its east and west sides (relative to the front), sized to the beam pipe.
- `beam_pipe` is a multipart like `fiber_cable`: core always
  (`beam_pipe_core` or `beam_pipe_core_active`), one arm per true direction
  (`beam_pipe_arm` or `beam_pipe_arm_active`), rotated the same way.
- `quantum_processor`, `quantum_link`, `photovoltaic_panel`, `field_generator`
  and `beam_pipe` show what is behind them: they need `noOcclusion()` and their
  own collision shapes, like `quantum_relay`. No block uses transparent
  texels (the processor's glass is suggested by two opaque glints per side),
  so none needs a cutout render layer.
- Model names per state: `capacitor_bank` (charge 0) and
  `capacitor_bank_charge_1`..`_4`; `fusion_core` (plasma 0) and
  `fusion_core_plasma_1`..`_3`; `field_coil` / `field_coil_powered`;
  `quantum_processor` / `quantum_processor_on`; `quantum_link` /
  `quantum_link_linked`; `particle_collider` / `particle_collider_active`;
  `field_generator` / `field_generator_active`; `ar_controller` /
  `ar_controller_on`.
- The AR Lens armor layer is `textures/models/armor/ar_lens_layer_1.png`
  (armor material `computercraft:ar_lens`): a visor across the eyes on the
  helmet's front with short temple arms, everything else clear.
- The logo: `logoFile="unleashed_logo.png"` in mods.toml and
  `"icon": "unleashed_icon.png"` in fabric.mod.json.
