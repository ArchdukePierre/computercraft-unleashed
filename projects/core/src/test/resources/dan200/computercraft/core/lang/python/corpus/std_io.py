import io
s = io.StringIO()
s.write("hello\n")
print("world", file=s)
print(repr(s.getvalue()), s.tell())
s.seek(0)
print(s.readline(), end="")
print(s.read())
r = io.StringIO("a\nb\nc")
print(list(r), r.closed)
r.close()
print(r.closed)
try:
    r.read()
except ValueError as e:
    print("ValueError:", e)
b = io.BytesIO(b"abc")
print(b.read(2), b.getvalue())
print(help, copyright.__class__.__name__)
