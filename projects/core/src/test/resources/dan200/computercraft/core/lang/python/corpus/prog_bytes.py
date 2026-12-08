b = b"hello world"
ba = bytearray(b"hello")
print(b == bytearray(b"hello world"), bytearray(b"a") == bytearray(b"a"), bytearray(b"a") != b"b", b"a" < bytearray(b"b"))
print(b"ab" + bytearray(b"cd"), bytearray(b"ab") + b"cd", bytearray(b"ab") + bytearray(b"cd"), 3 * b"ab", b"ab" * 2, 2 * bytearray(b"x"))
print(b"lo" in b, bytearray(b"lo") in b, 104 in ba, b"lo" in ba, b"a" <= b"a", b"b" >= b"a", b"b" > b"a")
print(ba[0], ba[-1], ba[1:3], ba[::-1], ba.upper(), ba.split(b"l"), ba.replace(b"l", b"L"), ba.strip(b"ho"), len(ba))
print(ba.find(b"l"), ba.count(b"l"), ba.startswith(b"he"), ba.decode(), ba.hex(), list(ba), bytes(ba), bytearray(3))
ba[0] = 72
ba.append(33)
ba.extend(b"??")
ba.extend([65, 66])
print(ba)
ba[1:3] = b"EY"
print(ba)
ba[0:2] = b""
print(ba)
del ba[0]
del ba[-2:]
print(ba, ba.pop(), ba.pop(0), ba)
ba.insert(0, 120)
ba.insert(100, 121)
ba.remove(33)
print(ba)
ba.reverse()
c = ba.copy()
ba.clear()
print(ba, c, c is not ba, bytearray(b"abc") * 2)
ba += b"xyz"
ba *= 2
print(ba, len(ba), ba.index(b"z"), bytearray(range(65, 70)), bytearray("caf\xe9", "latin-1"))
try:
    hash(bytearray(b"x"))
except TypeError as e:
    print("TypeError:", e)
try:
    ba[0] = 300
except ValueError as e:
    print("ValueError:", e)
try:
    ba.remove(0)
except ValueError as e:
    print("ValueError:", e)
try:
    bytearray().pop()
except IndexError as e:
    print("IndexError:", e)
print({b"k": 1}[b"k"], hash(b"abc") == hash(b"abc"), b"".join([b"a", bytearray(b"b")]), bytearray(b",").join([b"a", b"b"]))
print(b"%s=%d" % (b"x", 5), bytes(5), bytes([1, 2]), b"\x00\xff".hex(":"), bytearray(b"ab").title(), type(bytearray(b"a")[0:1]).__name__)
print(isinstance(bytearray(), bytes), isinstance(b"", bytearray), memoryview(b"abc")[1] if False else "skip", bytearray(b"hi").isalpha())
