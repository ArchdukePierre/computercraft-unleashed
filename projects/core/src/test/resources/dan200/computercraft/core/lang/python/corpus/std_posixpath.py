import posixpath
from posixpath import join, split, splitext, basename, dirname, normpath, isabs, relpath, commonprefix, commonpath

print(join("a", "b", "c.txt"), join("/x", "/y", "z"), join("a/", "b"), join("", "q"), split("/a/b/c.txt"), split("file"), split("/"))
print(splitext("archive.tar.gz"), splitext(".bashrc"), splitext("a.b/c"), splitext("noext"), splitext("..."), splitext("a."))
print(basename("/x/y/z.py"), basename("/x/y/"), dirname("/x/y/z.py"), dirname("z.py"), dirname("///a"), split("//a//b//"))
print(normpath("/a//b/./c/../d"), normpath("a/../../b"), normpath(""), normpath("//x"), normpath("///x/"), normpath("./."))
print(isabs("/a"), isabs("a"), relpath("/a/b/c", "/a"), relpath("/a", "/a/b/c"), relpath("/x/y", "/x/y"), relpath("/p/q", "/r/s"))
print(commonprefix(["abc", "abd", "ab"]), commonprefix([]), commonprefix([[1, 2, 3], [1, 2, 4]]), commonpath(["/a/b/c", "/a/b/d"]), commonpath(["a/b", "a/c"]))
print(posixpath.sep, posixpath.extsep, posixpath.curdir, posixpath.pardir, posixpath.normcase("ABC"))
try:
    commonpath(["/a", "b"])
except ValueError as e:
    print("ValueError:", e)
try:
    relpath("")
except ValueError as e:
    print("ValueError:", e)
