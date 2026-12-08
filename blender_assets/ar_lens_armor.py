import os
import shutil

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "projects", "common", "src", "main", "resources", "assets")
SOURCE = os.path.join(ASSETS, "computercraft", "textures", "models", "armor", "ar_lens_layer_1.png")
TARGET = os.path.join(ASSETS, "minecraft", "textures", "models", "armor", "computercraft_ar_lens_layer_1.png")

with Image.open(SOURCE) as image:
    assert image.size == (64, 32), f"the visor must be a 64x32 armour layer, not {image.size}"

os.makedirs(os.path.dirname(TARGET), exist_ok=True)
shutil.copyfile(SOURCE, TARGET)
print("copied the visor to", TARGET)
