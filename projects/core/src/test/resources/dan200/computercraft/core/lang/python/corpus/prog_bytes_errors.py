ba = bytearray(b"abc")
tests = [
    lambda: ba.__setitem__(slice(0, 1), "x"), lambda: ba.__setitem__(slice(0, 1), 5), lambda: ba.__setitem__(slice(0, 1), None),
    lambda: ba.extend("ab"), lambda: ba.extend(5), lambda: ba.extend([1, 300]), lambda: ba.append("a"), lambda: ba.append(300),
    lambda: ba[10], lambda: ba.__setitem__(10, 1), lambda: ba.__delitem__(10), lambda: ba.pop(10), lambda: ba.insert(0, 256),
    lambda: ba.__setitem__(slice(0, 3, 2), b"xyz"), lambda: b"a" + "s", lambda: b"a" + 1, lambda: ba + "s", lambda: ba.__iadd__("s"),
    lambda: bytearray("abc"), lambda: bytearray(-1), lambda: b"a,b".split(sep=b","), lambda: b"a b c".split(maxsplit=1),
    lambda: bytearray(b"a b").split(maxsplit=1), lambda: b"abc".find(b"c", 1), lambda: b"".join(["a"]), lambda: ba.index(b"z"),
    lambda: bytearray.fromhex("41 42"), lambda: ba.remove(300), lambda: bytes(ba), lambda: ba == "abc", lambda: b"a" < "b",
]
for t in tests:
    try:
        print(repr(t()))
    except Exception as e:
        print(type(e).__name__ + ":", e)
