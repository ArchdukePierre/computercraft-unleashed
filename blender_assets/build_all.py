import argparse
import os
import sys
import time

sys.dont_write_bytecode = True

HERE = os.path.dirname(os.path.abspath(__file__))
if HERE not in sys.path:
    sys.path.insert(0, HERE)

import assets  # noqa: E402
import materials_content  # noqa: E402
import new_content  # noqa: E402
import output  # noqa: E402
import pixelart  # noqa: E402
import power_content  # noqa: E402
import reskin  # noqa: E402
import unleashed_content  # noqa: E402

PREVIEW_BG = pixelart.C("#4d545e")


def parse_args():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
    ap = argparse.ArgumentParser(prog="build_all.py")
    ap.add_argument("--no-render", action="store_true")
    ap.add_argument("--only", choices=("new", "unleashed", "materials", "power", "pack", "all"), default="all")
    ap.add_argument("--preview", action="append", default=[])
    return ap.parse_args(argv)


def write_sheets(A):
    for name, target, keys, zoom, cols in A.sheets:
        items = []
        for key in keys:
            t = A.textures[key]
            label = key[1].split("/")[-1]
            for i, fr in enumerate(t.frames[:4]):
                items.append((label if i == 0 else "  frame %d" % i, fr))
        sheet = pixelart.contact_sheet(items, zoom=zoom, cols=cols)
        output.write_png(os.path.join(output.PREVIEWS, name + ".png"), sheet)


def write_flat_previews(A, only):
    for spec in A.flat_previews:
        if only and not any(p in spec["name"] for p in only):
            continue
        sprite = None
        for key in spec["keys"]:
            t = A.textures[key]
            fr = t.frames[min(t.preview_frame, len(t.frames) - 1)]
            sprite = fr.copy() if sprite is None else pixelart.over(sprite, fr)
        big = sprite.upscale(spec["zoom"])
        size = spec["size"]
        img = pixelart.over(pixelart.Canvas(size, size, PREVIEW_BG), big, (size - big.w) // 2, (size - big.h) // 2)
        output.write_png(os.path.join(output.PREVIEWS, spec["name"] + ".png"), img)


def main():
    args = parse_args()
    t0 = time.time()
    A = assets.Assets()
    if args.only in ("new", "all"):
        new_content.build(A)
    if args.only in ("unleashed", "all"):
        unleashed_content.build(A)
    if args.only in ("materials", "all"):
        materials_content.build(A)
    if args.only in ("power", "all"):
        power_content.build(A)
    if args.only in ("pack", "all"):
        reskin.build(A)
        A.preview("pack_icon", [{"model": "computercraft:block/computer_advanced_blinking"}], size=128)
    A.write_all()
    write_sheets(A)
    write_flat_previews(A, args.preview)
    print("[build] assets written in %.1fs" % (time.time() - t0))

    if not args.no_render:
        import scene
        r = scene.Renderer(A)
        for spec in A.previews:
            if args.preview and not any(p in spec["name"] for p in args.preview):
                continue
            if spec["name"] == "pack_icon":
                path = os.path.join(output.PACK, "pack.png")
            else:
                path = os.path.join(output.PREVIEWS, spec["name"] + ".png")
            output._record(path)
            r.render(spec, path)
            print("[build] rendered %s" % os.path.relpath(path, output.REPO))
        if args.only in ("unleashed", "all") and (not args.preview or any(p in "logo" for p in args.preview)):
            import logo
            for path in logo.render():
                print("[build] rendered %s" % os.path.relpath(path, output.REPO))
    print("[build] %d files, %.1fs" % (len(output.WRITTEN), time.time() - t0))
    with open(os.path.join(HERE, "previews", "written_files.txt"), "w", newline="\n") as fh:
        fh.write("\n".join(sorted(output.WRITTEN)) + "\n")


if __name__ == "__main__":
    main()
