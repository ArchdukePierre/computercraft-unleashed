from __future__ import annotations
import __future__
import atexit
import base64
import binascii
import errno
import fnmatch
import gc
import queue
import reprlib
import shlex
import weakref

print(__future__.annotations, __future__.division.getMandatoryRelease(), "annotations" in __future__.all_feature_names)
atexit.register(print, "bye from atexit")


@atexit.register
def goodbye():
    print("goodbye first")


print(base64.b64encode(b"hello world"), base64.b64decode(b"aGVsbG8gd29ybGQ="), base64.b64decode("aGk="))
print(base64.urlsafe_b64encode(b"\xfb\xff"), base64.b16encode(b"\x01\xab"), base64.b16decode(b"01AB"), base64.b32encode(b"abc"))
print(base64.b32decode(b"MFRGG==="), base64.b64encode(b""), base64.b64encode(b"a"), base64.b64encode(b"ab"), base64.encodebytes(b"x" * 60))
try:
    base64.b64decode(b"abc")
except binascii.Error as e:
    print(type(e).__name__, e)
print(binascii.hexlify(b"\x00\xff"), binascii.unhexlify("00ff"), binascii.crc32(b"hello"))
print(errno.ENOENT, errno.EEXIST, errno.errorcode[2], errno.errorcode[13])
print(fnmatch.fnmatch("data.txt", "*.txt"), fnmatch.fnmatchcase("data.TXT", "*.txt"), fnmatch.fnmatchcase("a1", "a[0-9]"), fnmatch.filter(["a.py", "b.lua", "c.py"], "*.py"))
print(fnmatch.translate("*.py"), fnmatch.translate("a?[!b-d]*e"), fnmatch.fnmatch("x[y", "x[y"))
print(gc.collect() >= 0, gc.isenabled())
q = queue.Queue()
for i in [3, 1, 2]:
    q.put(i)
print(q.get(), q.qsize(), q.empty())
pq = queue.PriorityQueue()
for i in [5, 1, 4]:
    pq.put((i, f"task{i}"))
print([pq.get()[1] for _ in range(3)], pq.empty())
lq = queue.LifoQueue()
lq.put("a")
lq.put("b")
print(lq.get(), lq.get())
try:
    queue.Queue().get_nowait()
except queue.Empty:
    print("empty queue")
print(reprlib.repr(list(range(100))), reprlib.repr("x" * 100), reprlib.repr({i: i for i in range(10)}), reprlib.repr(set(range(20))))
print(shlex.split('ls -l "my file.txt" \'single q\' esc\ aped'), shlex.quote("it's here"), shlex.quote("safe"), shlex.join(["a b", "c"]))


class Obj:
    pass


o = Obj()
r = weakref.ref(o)
print(r() is o, r == weakref.ref(o))
print("main done")
