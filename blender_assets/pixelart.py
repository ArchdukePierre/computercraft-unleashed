import random

CLEAR = (0, 0, 0, 0)


def C(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3)) + (a[3],)


def scale(c, k):
    return tuple(max(0, min(255, int(round(c[i] * k)))) for i in range(3)) + (c[3],)


def add(c, d):
    return tuple(max(0, min(255, c[i] + d)) for i in range(3)) + (c[3],)


def grey(c):
    v = int(round(0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]))
    return (v, v, v, c[3])


class Canvas:
    def __init__(self, w, h, fill=CLEAR):
        self.w, self.h = w, h
        self.px = [[fill] * w for _ in range(h)]

    def copy(self):
        c = Canvas(self.w, self.h)
        c.px = [row[:] for row in self.px]
        return c

    def inside(self, x, y):
        return 0 <= x < self.w and 0 <= y < self.h

    def set(self, x, y, c):
        if self.inside(x, y):
            self.px[y][x] = c

    def get(self, x, y):
        return self.px[y][x]

    def fill(self, x1, y1, x2, y2, c):
        for y in range(max(0, y1), min(self.h - 1, y2) + 1):
            for x in range(max(0, x1), min(self.w - 1, x2) + 1):
                self.px[y][x] = c

    def hline(self, x1, x2, y, c):
        self.fill(x1, y, x2, y, c)

    def vline(self, x, y1, y2, c):
        self.fill(x, y1, x, y2, c)

    def frame(self, x1, y1, x2, y2, c):
        self.hline(x1, x2, y1, c)
        self.hline(x1, x2, y2, c)
        self.vline(x1, y1, y2, c)
        self.vline(x2, y1, y2, c)

    def bevel(self, x1, y1, x2, y2, hi, lo, corner=None):
        self.hline(x1, x2, y1, hi)
        self.vline(x1, y1, y2, hi)
        self.hline(x1, x2, y2, lo)
        self.vline(x2, y1, y2, lo)
        if corner is not None:
            self.set(x2, y1, corner)
            self.set(x1, y2, corner)

    def noise(self, x1, y1, x2, y2, amp, seed, only=None):
        rng = random.Random(seed)
        for y in range(max(0, y1), min(self.h - 1, y2) + 1):
            for x in range(max(0, x1), min(self.w - 1, x2) + 1):
                d = rng.randint(-amp, amp)
                c = self.px[y][x]
                if c[3] == 0 or (only is not None and c != only):
                    continue
                self.px[y][x] = add(c, d)

    def points(self, pts, c):
        for x, y in pts:
            self.set(x, y, c)

    def blit(self, src, ox, oy):
        for y in range(src.h):
            for x in range(src.w):
                c = src.px[y][x]
                if c[3]:
                    self.set(ox + x, oy + y, c)

    def map(self, fn):
        out = self.copy()
        for y in range(self.h):
            for x in range(self.w):
                out.px[y][x] = fn(x, y, self.px[y][x])
        return out

    def upscale(self, k):
        out = Canvas(self.w * k, self.h * k)
        for y in range(out.h):
            for x in range(out.w):
                out.px[y][x] = self.px[y // k][x // k]
        return out

    def flip_x(self):
        out = Canvas(self.w, self.h)
        for y in range(self.h):
            out.px[y] = self.px[y][::-1]
        return out

    def crop(self, x1, y1, w, h):
        out = Canvas(w, h)
        for y in range(h):
            for x in range(w):
                if self.inside(x1 + x, y1 + y):
                    out.px[y][x] = self.px[y1 + y][x1 + x]
        return out


def over(dst, src, ox=0, oy=0):
    out = dst.copy()
    for y in range(src.h):
        for x in range(src.w):
            p = src.px[y][x]
            if not p[3] or not out.inside(ox + x, oy + y):
                continue
            q = out.px[oy + y][ox + x]
            a, b = p[3] / 255.0, q[3] / 255.0 * (1 - p[3] / 255.0)
            k = a + b
            out.px[oy + y][ox + x] = tuple(int(round((p[i] * a + q[i] * b) / k)) for i in range(3)) + (
                int(round(k * 255)),)
    return out


def stack(frames):
    w = frames[0].w
    out = Canvas(w, sum(f.h for f in frames))
    y = 0
    for f in frames:
        _copy_into(out, f, 0, y)
        y += f.h
    return out


def _copy_into(dst, src, ox, oy):
    for y in range(src.h):
        for x in range(src.w):
            dst.px[oy + y][ox + x] = src.px[y][x]

_FONT = {
    "a": "010101111101101", "b": "110101110101110", "c": "011100100100011", "d": "110101101101110",
    "e": "111100110100111", "f": "111100110100100", "g": "011100101101011", "h": "101101111101101",
    "i": "111010010010111", "j": "001001001101010", "k": "101101110101101", "l": "100100100100111",
    "m": "101111111101101", "n": "110101101101101", "o": "010101101101010", "p": "110101110100100",
    "q": "010101101110011", "r": "110101110101101", "s": "011100010001110", "t": "111010010010010",
    "u": "101101101101111", "v": "101101101101010", "w": "101101111111101", "x": "101101010101101",
    "y": "101101010010010", "z": "111001010100111", "0": "111101101101111", "1": "010110010010111",
    "2": "110001010100111", "3": "110001010001110", "4": "101101111001001", "5": "111100110001110",
    "6": "011100111101111", "7": "111001010010010", "8": "111101111101111", "9": "111101111001110",
    "_": "000000000000111", "-": "000000111000000", ".": "000000000000010", " ": "000000000000000",
    "/": "001001010100100", ":": "000010000010000",
}


def text(canvas, x, y, s, c):
    for ch in s.lower():
        g = _FONT.get(ch, _FONT[" "])
        for i, bit in enumerate(g):
            if bit == "1":
                canvas.set(x + i % 3, y + i // 3, c)
        x += 4
    return x


def contact_sheet(items, zoom=6, cols=6, bg=C("#20242a"), label=C("#d8dde3")):
    cell_w = max(it[1].w for it in items) * zoom + 8
    cell_h = max(it[1].h for it in items) * zoom + 16
    rows = (len(items) + cols - 1) // cols
    sheet = Canvas(cols * cell_w, rows * cell_h, bg)
    for i, (name, cv) in enumerate(items):
        ox = (i % cols) * cell_w + 4
        oy = (i // cols) * cell_h + 12
        text(sheet, ox, oy - 8, name[: (cell_w - 8) // 4], label)
        for y in range(cv.h * zoom):
            for x in range(cv.w * zoom):
                p = cv.px[y // zoom][x // zoom]
                if p[3] == 0:
                    chk = ((x // 4) + (y // 4)) % 2
                    p = C("#3a3f46") if chk else C("#30343a")
                elif p[3] < 255:
                    q = C("#3a3f46")
                    a = p[3] / 255.0
                    p = tuple(int(p[k] * a + q[k] * (1 - a)) for k in range(3)) + (255,)
                sheet.px[oy + y][ox + x] = p
    return sheet
