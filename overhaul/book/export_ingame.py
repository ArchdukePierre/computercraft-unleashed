import json
import os

import book_content
from build_book import PARTS

OUT = os.path.join(book_content.ROOT, "projects", "common", "src", "main", "resources", "assets", "computercraft", "handbook", "book.json")


def main():
    parts, chapters, current = [], [], None
    for b in book_content.build():
        if b["t"] == "part":
            parts.append({"num": b["num"], "title": b["title"], "colour": PARTS[b["num"]].lstrip("#")})
        elif b["t"] == "chapter":
            current = {"part": len(parts) - 1, "n": b["n"], "title": b["title"], "lead": b["lead"], "blocks": []}
            chapters.append(current)
        else:
            current["blocks"].append({k: v for k, v in b.items() if v not in (None, "", [], False) or k in ("t", "n")})
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        json.dump({"parts": parts, "chapters": chapters}, f, ensure_ascii=False, separators=(",", ":"))
    print("wrote", OUT, os.path.getsize(OUT) // 1024, "KB,", len(chapters), "chapters")


if __name__ == "__main__":
    main()
