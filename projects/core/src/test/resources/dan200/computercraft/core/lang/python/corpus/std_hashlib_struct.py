import hashlib
import struct

for name in ["md5", "sha1", "sha224", "sha256", "sha512"]:
    h = hashlib.new(name, b"hello world")
    print(name, h.hexdigest(), h.digest_size, h.block_size, h.name)
print(hashlib.md5(b"").hexdigest(), hashlib.sha256(b"a" * 1000).hexdigest())
h = hashlib.sha1()
h.update(b"hello ")
h.update(b"world")
print(h.hexdigest() == hashlib.sha1(b"hello world").hexdigest(), h.copy().digest()[:4])
try:
    hashlib.md5("text")
except TypeError as e:
    print("TypeError:", e)

print(struct.pack("<I", 1), struct.pack(">I", 1), struct.pack("<hHb", -2, 65535, -1), struct.pack("!q", -5))
print(struct.unpack("<I", b"\x01\x00\x00\x00"), struct.unpack(">hh", b"\xff\xfe\x00\x02"), struct.unpack("<d", struct.pack("<d", 3.25)))
print(struct.pack("<f", 1.5), struct.unpack("<f", b"\x00\x00\xc0?"), struct.calcsize("<iIh"), struct.calcsize("@bi"), struct.pack("@bi", 1, 2))
print(struct.pack("3s", b"abcdef"), struct.pack("5s", b"ab"), struct.unpack("2s?", b"hi\x01"), struct.pack("c?x", b"z", False))
print(list(struct.iter_unpack("<H", b"\x01\x00\x02\x00")), struct.unpack_from("<H", b"\x00\x05\x00", 1), struct.Struct("<HH").size)
s = struct.Struct(">I")
print(s.pack(258), s.unpack(b"\x00\x00\x01\x02"), s.format)
for bad in [lambda: struct.pack("<B", 256), lambda: struct.pack("<I", 1, 2), lambda: struct.unpack("<I", b"\x00"), lambda: struct.pack("<i", "x"), lambda: struct.pack("<y", 1)]:
    try:
        bad()
    except struct.error as e:
        print("struct.error:", e)
