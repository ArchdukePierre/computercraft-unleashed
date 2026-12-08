import string
import textwrap
from collections import ChainMap, Counter, OrderedDict, deque, defaultdict
import itertools as it

s = "  The Quick brown FOX, jumps over the lazy dog.  "
print(s.split(maxsplit=2), s.rsplit(None, 2), s.strip().split(", "), s.count("o"), s.find("o", 20), s.rfind("o", 0, 20))
print(s.lower().strip().title(), s.swapcase(), s.strip().capitalize(), s.isupper(), "ABC".isupper(), "a1".isalnum())
print("a\tb\tc".expandtabs(), "x".center(6, "-"), "x".ljust(4, "."), "7".zfill(3), "-7".zfill(4), "+7".zfill(4))
print("one\ntwo\r\nthree\rfour".splitlines(), "a,b;c d".replace(",", " ").replace(";", " ").split())
table = str.maketrans("abc", "xyz", "d")
print("abcdabcd".translate(table), "hello".translate({ord("l"): None, ord("h"): "J"}))
print("{0:>8}|{0:<8}|{0:^8}|{1:08.3f}|{2:,}|{3!r}|{4:%Y}".format("ab", 3.14159, 1234567, "q", type("D", (), {"__format__": lambda self, spec: "fmt:" + spec})()))
print("{a[0]}-{b.real}-{c[k]}".format(a=[9], b=3 + 4j, c={"k": "v"}), "{:{}}|".format("x", 5), "{!s:>4}".format(1))
print("%(name)s is %(age)03d" % {"name": "Al", "age": 7}, "%c%c" % (72, "i"), "%.3s" % "abcdef", "%+.1e" % 12345.678)
print(f"{'left':<10}|{'right':>10}|{3.14159:{'.2f'}}|{10:{'>'}{5}}|{'x'!a}|{12:,d}|{1234.5:_.2f}")
width, prec = 10, 3
print(f"{3.14159265:{width}.{prec}f}|", f"{'nested {braces}'}", f"{{}}", f"{(lambda: 'call')()}", f"{[1, 2][1]}")
print(textwrap.fill("The quick brown fox jumps over the lazy dog " * 3, width=30))
print(textwrap.dedent("""
    indented
      more
    back"""), textwrap.shorten("Hello world, this is long", width=15), textwrap.indent("a\nb", "> "))
print(string.Template("$who likes ${what}").substitute(who="tim", what="kung pao"), string.digits, string.punctuation[:5])
print(" ".join(reversed("abc def".split())), "".join(sorted("banana")), "-".join(map(str, range(5))), ",".join([]))
print("abc" < "abd", "Z" < "a", "apple" > "app", max(["pear", "Apple", "fig"]), sorted(["b", "C", "a"], key=str.casefold))
print(ord("é"), chr(233), "é".upper(), "ß".upper(), "straße".casefold(), len("naïve"), "café"[3], "naïve".encode("latin-1"))
print("x=1;y=2".partition(";"), "no-sep".partition(";"), "a.b.c".rsplit(".", 1), "  x  ".lstrip() + "|", "xxyxx".strip("x"))
print("Hello".startswith(("He", "x")), "Hello".endswith("lo", 0, 5), "abc".removeprefix("a"), "abc".removesuffix("bc"))
print(str(123).isdigit(), "²".isdigit(), "3.5".isdecimal(), "  ".isspace(), "".isspace(), "Title Case".istitle(), "_x1".isidentifier())
cnt = Counter("mississippi")
print(cnt.most_common(2), cnt["s"], cnt["z"], sorted(cnt.elements())[:5], cnt + Counter("ss"), cnt - Counter("iiii"))
dd = defaultdict(lambda: "?")
dd["a"] = 1
print(dd["b"], dict(dd), dd.default_factory())
od = OrderedDict.fromkeys("abc", 0)
od.move_to_end("a")
print(od, list(od.keys()), od.popitem(last=False))
dq = deque([1, 2, 3, 4, 5], maxlen=5)
dq.rotate(2)
dq.append(6)
dq.appendleft(0)
print(dq, dq[1], list(dq)[-1], dq.count(3), len(dq))
cm = ChainMap({"a": 1}, {"a": 2, "b": 3})
print(cm["a"], cm["b"], dict(cm), len(cm), cm.maps[1])
print(list(it.chain("ab", [1, 2])), list(it.islice(it.count(10, 5), 3)), list(it.zip_longest("ab", "xyz", fillvalue="-")))
print(list(it.product("ab", repeat=2)), list(it.combinations(range(4), 2))[:3], list(it.compress("abcd", [1, 0, 1, 0])))
print(list(it.takewhile(lambda x: x < 3, [1, 2, 5, 1])), list(it.dropwhile(lambda x: x < 3, [1, 2, 5, 1])), list(it.starmap(pow, [(2, 3), (3, 2)])))
print(list(it.pairwise("abcd")), list(it.repeat("x", 3)), list(it.filterfalse(str.isdigit, "a1b2")), next(it.cycle("xy")))
print(dict(zip("abc", range(3))), {**{"a": 1}, "b": 2}, [*range(3), *"ab"], {*"aab"} == {"a", "b"}, list(map(lambda x, y: x * y, [1, 2], [3, 4])))
print(sorted({"b": 2, "a": 1}.items(), key=lambda kv: kv[1], reverse=True), {k: v for k, v in sorted({"z": 0, "y": 1}.items())})
d = {"x": 1, "y": 2}
print(d.keys() & {"x", "z"}, d.keys() - {"x"}, list(d.values()), d.items() | {("q", 9)} == {("x", 1), ("y", 2), ("q", 9)}, "x" in d.keys())
