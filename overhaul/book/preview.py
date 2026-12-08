import os
import sys

import pymupdf
from PIL import Image

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
doc = pymupdf.open(os.path.join(HERE, "UNLEASHED_HANDBOOK.pdf"))
out, pages = sys.argv[1], [int(a) for a in sys.argv[2:]]
dpi = 80 if len(pages) > 3 else 110
ims = []
for p in pages:
    pix = doc[p].get_pixmap(dpi=dpi)
    ims.append(Image.frombytes("RGB", (pix.width, pix.height), pix.samples))
cols = min(len(ims), 3)
rows = -(-len(ims) // cols)
w, h = ims[0].size
sheet = Image.new("RGB", (cols * (w + 8), rows * (h + 8)), (90, 90, 90))
for i, im in enumerate(ims):
    sheet.paste(im, ((i % cols) * (w + 8) + 4, (i // cols) * (h + 8) + 4))
sheet.save(out)
print(len(doc), "pages;", sheet.size)
