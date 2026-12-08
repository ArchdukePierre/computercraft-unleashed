import textwrap

text = ("The quick brown fox jumps over the lazy dog. Pack my box with five dozen liquor jugs! "
        "How vexingly quick daft zebras jump; a well-known pangram, used by typesetters -- and others.")
print(textwrap.wrap(text, 30))
print(textwrap.fill(text, width=40))
print(textwrap.fill(text, 25, initial_indent="* ", subsequent_indent="  "))
print(textwrap.shorten(text, width=50), "|", textwrap.shorten("Hello  world!", width=12), "|", textwrap.shorten("Hello world", 11))
print(textwrap.wrap("supercalifragilisticexpialidocious is long", 10))
print(textwrap.wrap("supercalifragilisticexpialidocious is long", 10, break_long_words=False))
print(textwrap.wrap("well-known self-explanatory hyphen-ated words here", 12))
print(textwrap.wrap("well-known self-explanatory words", 12, break_on_hyphens=False))
print(textwrap.wrap("a\tb\tc  d", 6), textwrap.wrap("", 10), textwrap.wrap("   ", 10))
print(textwrap.fill("Mr. Smith went. Then he left! Done?", 80, fix_sentence_endings=True))
print(textwrap.wrap("one two three four five six seven", 12, max_lines=2))
code = """
    def f():
        return 1

    x = 2
"""
print(repr(textwrap.dedent(code)))
print(repr(textwrap.dedent("  a\n\tb\n")), repr(textwrap.dedent("  same\n  same")))
print(textwrap.indent("line1\nline2\n\nline3", "> "))
print(textwrap.indent("a\nb", "+ ", lambda line: line.startswith("b")))
w = textwrap.TextWrapper(width=20, drop_whitespace=False)
print(w.wrap("keep   the   spaces   here please"))
