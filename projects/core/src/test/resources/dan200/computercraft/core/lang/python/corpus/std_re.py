import re
print(re.match(r"(\d+)-(\d+)", "12-345 rest").groups(), re.search(r"[aeiou]+", "rhythm and blues").group())
print(re.findall(r"\b\w+\b", "Hello, world! It's 2024."), re.findall(r"(\w)(\d)", "a1 b2 c3"))
print(re.sub(r"(\w+)@(\w+)\.com", r"\2 at \1", "joe@site.com, ann@web.com"), re.subn(r"a", "A", "banana"))
print(re.split(r"[,;]\s*", "a, b;c,  d"), re.split(r"(-)", "1-2-3"), re.split(r"x*", "axbc"), re.split(r"\b", "a b"))
print(re.sub("x*", "-", "abxd"), re.findall(r"\d*", "a12b"), [m.span() for m in re.finditer(r"a|", "baac")])
m = re.match(r"(?P<first>\w+) (?P<last>\w+)", "Jane Doe extra")
print(m.group("first"), m["last"], m.groupdict(), m.span(2), m.start(), m.end(), m.lastindex, m.lastgroup, m)
print(re.compile("a", re.I | re.M), re.compile("a").flags, re.I, re.I | re.S, re.compile(r"\d+").pattern)
for p, s in [(r'(a|)*', 'aa'), (r'(a*)*', 'aab'), (r'(a*)+', 'b'), (r'(a|b)*?c', 'abc'), (r'(?:(a)|b)*', 'ab'),
             (r'(a){2,3}', 'aaaa'), (r'(a?){3}', 'a'), (r'(|a){2}', 'a'), (r'x*', 'xxy')]:
    mm = re.match(p, s)
    print(p, mm.span(), mm.groups())
print(re.match(r"(?i)hello", "HeLLo").group(), re.findall(r"^\w+", "one\ntwo\nthree", re.M), re.match(r".+", "a\nb").group())
print(re.match(r"(?s).+", "a\nb").group(), re.search(r"colou?r", "my color").group(), re.fullmatch(r"\d{3}", "123"), re.fullmatch(r"\d{3}", "1234"))
print(re.search(r"(?<=@)\w+", "user@example").group(), re.findall(r"\w+(?=!)", "hi! yo! no"), re.findall(r"(?<!\d)\d{2}(?!\d)", "12 345 67"))
print(re.match(r"(\w)\1", "aa").group(), re.match(r"(?P<x>\w)(?P=x)", "bb").group(), re.sub(r"(\w+)", r"<\g<1>>", "a bc"))
print(re.escape("a.b*c?d(e)"), re.match(r"[^a-z]+", "ABC123def").group(), re.findall(r"[\w.-]+@[\w.-]+", "x a.b@c.d y"))
print(re.sub(r"\d", lambda mo: str(int(mo.group()) * 2), "a1b2c3"), re.match(r"a{2,}", "aaaa").group(), re.match(r"a{,2}", "aaaa").group())
print(re.match(r"a+?", "aaa").group(), re.match(r"<.*?>", "<a><b>").group(), re.match(r"<.*>", "<a><b>").group())
print(re.findall(r"(?x) \d+  # digits\n | [a-z]+", "ab 12 cd"), re.match(r"\s+(\S+)", "   word").group(1))
for bad in ["(", ")", "*a", "a**", "[abc", r"\q", "(?P<1x>a)", r"(a)\2", "a{3,2}", "(?<=a+)b"]:
    try:
        re.compile(bad)
    except re.error as e:
        print(repr(bad), "->", e)
print(re.match("x", "y"), bool(re.search("y", "xyz")), re.compile(r"(a)(b)?").match("a").groups(), re.compile(r"(a)(b)?").match("a").groups("-"))
p = re.compile(r"\d+")
print(p.findall("a1b22c333", 2), p.search("abc123", 0, 5), p.sub("#", "1 2 3", count=2), p.split("a1b2c", maxsplit=1))
print(re.sub(r"(a)|b", r"[\1]", "ab"), re.sub("a", r"\n", "xax") == "x\nx", re.match(r"\bfoo\b", "foo bar").group())
print(re.findall(r"[A-Z][a-z]*", "HelloWorldFooBar"), re.sub(r"\s+", " ", "a  b \t\n c"), re.match(r"^$", "").span())
print(re.match(r"(?:ab)+", "ababx").group(), re.match(r"\d+\.\d*", "3.14x").group(), re.search(r"\$\d+", "cost $42").group())
