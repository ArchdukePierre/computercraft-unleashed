"""Generate the snippet programs (*.snip) and their expected output from CPython 3.10 (*.expected).

Usage: python _generate.py            (run from anywhere; needs CPython 3.10 as `python`)

Each .snip file holds small programs, each starting with a line "### name". Each .expected file holds, for every
program, a header line "@@@ name", a line "<stdout length> <stderr length>", then the output and error text.
Tracebacks name the program "/snippet.py", as the JUnit test runs it.
"""
import os
import re
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))


def expr_program(expr):
    return "try:\n    print(repr(%s))\nexcept Exception as e:\n    print(type(e).__name__ + ':', e)\n" % expr


NUMBERS = """
7 // 2 | -7 // 2 | 7 % -3 | -7 % 3 | 7.5 // 2 | -7.5 % 2 | 2 ** 10 | 2 ** -1 | (-2) ** 0.5 | 10 ** 20 | 2 ** 100 | -2 ** 2
7 / 2 | 1 / 3 | 2 / 3 | 10 / 4 | 1e16 | 1e-5 | 123456789.123456789 | 0.1 + 0.2 | 1.1 * 3 | 100.0 | 1e22 | 1.5e300 * 1e10
-0.0 | 0.0 == -0.0 | float('inf') | -float('inf') | float('nan') | float('nan') == float('nan') | 3.0 == 3 | 0.5 + 0.5
int('42') | int('-17') | int('0x1f', 16) | int('ff', 16) | int('0b101', 0) | int('  12  ') | int('1_000') | int(3.99) | int(-3.99)
int('abc') | int('') | int(float('inf')) | int('12', 1) | float('1.5') | float('-inf') | float('abc') | float(' 2.5e3 ')
round(2.5) | round(3.5) | round(-2.5) | round(2.675, 2) | round(1234.5678, -2) | round(0.125, 2) | round(5) | round(7, -1)
abs(-5) | abs(-5.5) | abs(True) | divmod(17, 5) | divmod(-17, 5) | divmod(17.5, 5) | pow(3, 4, 5) | pow(2, -1, 7) | pow(2.0, 3)
max(3, 1, 2) | min([4, 2, 8]) | max('apple', 'pear') | max([], default=0) | min((1, 'a'), (1, 'b')) | sum([1, 2, 3]) | sum([0.1] * 3)
sum([[1], [2]], []) | bin(10) | oct(8) | hex(255) | hex(-255) | bin(-5) | (255).to_bytes(2, 'big') | int.from_bytes(b'\\x01\\x00', 'little')
(10).bit_length() | (-1).bit_length() | (0).bit_length() | (2**64).bit_length() | (7).conjugate() | (3.5).is_integer() | (4.0).is_integer()
(0.5).as_integer_ratio() | (1.25).hex() | float.fromhex('0x1.8p1') | True + True | True * 3 | False - 1 | 1 < 2 < 3 | 3 > 2 > 2
1 == 1.0 == True | 5 & 3 | 5 | 3 | 5 ^ 3 | ~5 | 1 << 70 | -1 >> 1 | 256 >> 4 | 2**64 & 0xFFFF | -(2**65) >> 3 | (2**100) % 7
10 ** 30 // 7 | -(10 ** 30) // 7 | (10 ** 30) % -7 | 2 ** 0.5 | 10 ** -2 | 0 ** 0 | 0.0 ** 0 | 1 / 0 | 1 // 0 | 1 % 0 | 1.0 / 0
complex(1, 2) | (1+2j) * (3-1j) | abs(3+4j) | (1j) ** 2 | complex('1+2j') | (2+0j) == 2 | (1+2j).conjugate() | (1+2j).real
"""

STRINGS = """
'hello'.upper() | 'Hello World'.lower() | 'hello world'.title() | 'hello'.capitalize() | 'HeLLo'.swapcase() | '\\xdf'.casefold()
'  pad  '.strip() | 'xxhixx'.strip('x') | '  pad  '.lstrip() | '  pad  '.rstrip() | 'a,b,,c'.split(',') | 'a b  c'.split()
'a b c'.split(None, 1) | 'a,b,c'.rsplit(',', 1) | 'line1\\nline2\\r\\nline3'.splitlines() | 'x\\ny\\n'.splitlines(True) | ''.split(',')
'-'.join(['a', 'b', 'c']) | ''.join([]) | 'abc'.replace('b', 'B') | 'aaa'.replace('a', 'b', 2) | 'abc'.find('c') | 'abc'.find('z')
'abcabc'.rfind('b') | 'abc'.index('b') | 'abc'.index('z') | 'banana'.count('a') | 'banana'.count('an') | 'abc'.startswith('ab')
'abc'.endswith(('x', 'c')) | 'abc'.isalpha() | 'ab1'.isalnum() | '123'.isdigit() | '12.5'.isdigit() | '   '.isspace() | 'Ab'.istitle()
'abc'.center(9, '*') | 'abc'.ljust(6, '.') | 'abc'.rjust(6) | '42'.zfill(5) | '-42'.zfill(5) | 'a\\tb'.expandtabs(4) | 'abc' * 3
'abc'[1] | 'abc'[-1] | 'abcdef'[1:4] | 'abcdef'[::-1] | 'abcdef'[::2] | 'abc'[10:] | 'abc'[5] | 'b' in 'abc' | 'abc' < 'abd'
'key=value'.partition('=') | 'a.b.c'.rpartition('.') | 'nope'.partition('=') | 'prefix_name'.removeprefix('prefix_') | 'file.txt'.removesuffix('.txt')
'%s is %d years' % ('Al', 30) | '%5.2f|%-5d|%05d' % (3.14159, 42, 7) | '%x %X %o %e' % (255, 255, 8, 12345.678) | '%r %%' % ('q',) | '%c' % 65
'{} {}'.format(1, 2) | '{1} {0}'.format('a', 'b') | '{name}!'.format(name='x') | '{:>5}'.format('ab') | '{0[1]}'.format([7, 8])
str(42) | str(3.0) | str(None) | str([1, 'a']) | repr('quote\\'s') | repr("dq\\"") | repr('tab\\there') | repr('\\x00\\x7f\\xff') | ascii('\\xe9')
ord('A') | chr(97) | chr(200) | ord('') | 'abc'.encode() | b'abc'.decode() | len('hello') | sorted('hello') | list('abc')
'Hello'.translate(str.maketrans('lo', '01')) | str.maketrans({'a': 'b'}) | 'x'.join('abc') | 'a1b2'.isdecimal() | 'ABC'.isupper()
f"{'nested'!r:>10}" | f"{3 + 4 = }" | f"{'a' * 3}" | f"{{literal}}" | f"{10:#x} {10:#o} {10:#b}" | f"{1234567:,}" | f"{0.5:%}"
"""

COLLECTIONS = """
[1, 2, 3] + [4] | [0] * 3 | [3, 1, 2].sort() | sorted([3, 1, 2], reverse=True) | sorted(['b', 'A', 'c'], key=str.lower) | list(reversed([1, 2]))
[1, 2, 3][1:] | [1, 2, 3][::-1] | [1, 2, 3, 4][1::2] | [1, 2, 3].index(2) | [1, 2, 3].index(9) | [1, 1, 2].count(1) | len([[]])
[x * x for x in range(5)] | [x for x in range(10) if x % 3 == 0] | [(x, y) for x in range(2) for y in 'ab'] | list(range(10, 0, -3))
list(range(5))[-2:] | list(zip([1, 2], 'ab', [True, False])) | list(enumerate('ab', 1)) | list(map(str, [1, 2])) | list(filter(None, [0, 1, '', 'a']))
(1, 2) + (3,) | (1,) * 3 | tuple([1, 2]) | (1, 2, 3)[1:] | (1, 2) < (1, 3) | (1, [2]) | () | (1,) | tuple('ab') | hash((1, 2)) == hash((1, 2))
{'a': 1, 'b': 2} | dict(a=1, b=2) | dict([('x', 1)]) | {k: v for k, v in zip('ab', [1, 2])} | {'a': 1}.get('b') | {'a': 1}.get('b', 0)
list({'a': 1, 'b': 2}.items()) | list({'a': 1}.keys()) | list({'a': 1}.values()) | {'a': 1} | {'b': 2} | {**{'a': 1}, 'b': 2} | dict.fromkeys('ab', 0)
{1: 'one'}[2] | {'x': 1}.pop('x') | {'x': 1}.pop('y', None) | {'x': 1}.setdefault('y', 5) | sorted({'b': 1, 'a': 2}) | len({'a': 1, 'a': 2})
{1, 2, 3} | {3, 4} | {1, 2, 3} & {2, 3, 4} | {1, 2, 3} - {2} | {1, 2} ^ {2, 3} | {1, 2} <= {1, 2, 3} | set() | sorted(set('hello')) | frozenset([1, 2])
{x % 3 for x in range(10)} | sorted({3, 1, 2}) | {1, 2}.isdisjoint({3}) | 2 in {1, 2} | len({1, 1, 1}) | {(1, 2), (1, 2)} | {1, 2.5, (3, 4)}
[1, [2, [3, [4]]]] | [[0] * 2 for _ in range(2)] | list('abc') == ['a', 'b', 'c'] | [] == [] | [] is [] | [1, 2] == (1, 2) | max([[1, 2], [1, 3]])
sorted([(2, 'b'), (1, 'z'), (2, 'a')]) | sorted([3, -1, 2], key=abs) | min(['bb', 'a', 'ccc'], key=len) | any([]) | all([]) | any([0, None, 1])
list(range(0)) | range(3) | range(1, 10, 2) | range(5)[2] | range(0, 10, 3)[-1] | len(range(1, 100, 7)) | 5 in range(10) | range(3) == range(0, 3)
bytes([65, 66]) | bytearray(b'ab') | b'abc'[0] | b'abc'[1:] | b'a' + b'b' | b'abc'.hex() | bytes(3) | list(b'hi') | b'x' * 3 | b'abc'.upper()
"""


def split_cases(text):
    out = []
    for line in text.strip().splitlines():
        for part in line.split(" | "):
            part = part.strip()
            if part:
                out.append(part)
    return out


PROGRAMS = {}

PROGRAMS["statements"] = [
    ("if_elif", "x = 5\nif x > 10:\n    print('big')\nelif x > 3:\n    print('medium')\nelse:\n    print('small')\n"),
    ("while_else", "n = 0\nwhile n < 3:\n    n += 1\nelse:\n    print('done', n)\n"),
    ("for_break_else", "for i in range(5):\n    if i == 3:\n        break\nelse:\n    print('no break')\nprint(i)\n"),
    ("for_continue", "for i in range(6):\n    if i % 2:\n        continue\n    print(i, end=' ')\nprint()\n"),
    ("nested_loops", "for i in range(3):\n    for j in range(3):\n        if j > i:\n            break\n        print(i, j)\n"),
    ("walrus", "data = [1, 5, 9]\nif (n := len(data)) > 2:\n    print(f'{n} items')\nprint([y for x in data if (y := x * 2) > 4])\n"),
    ("chained_assign", "a = b = c = [1]\nb.append(2)\nprint(a, c, a is c)\nx, *y, z = range(6)\nprint(x, y, z)\n"),
    ("swap", "a, b = 1, 2\na, b = b, a\nprint(a, b)\n(a, b), c = (3, 4), 5\nprint(a, b, c)\n"),
    ("augmented", "x = 10\nx += 5\nx -= 3\nx *= 2\nx //= 5\nx **= 3\nx %= 7\nx <<= 2\nx |= 1\nx ^= 8\nx &= 0b11011\nx >>= 1\nprint(x)\n"),
    ("del_stmt", "x = [1, 2, 3, 4]\ndel x[1]\nprint(x)\ndel x[:2]\nprint(x)\nd = {'a': 1}\ndel d['a']\nprint(d)\ny = 1\ndel y\nprint('y' in dir())\n"),
    ("global_nonlocal", "count = 0\ndef inc():\n    global count\n    count += 1\ndef outer():\n    v = 1\n    def inner():\n        nonlocal v\n        v += 1\n    inner()\n    return v\ninc()\ninc()\nprint(count, outer())\n"),
    ("closure_counter", "def make():\n    n = 0\n    def step():\n        nonlocal n\n        n += 1\n        return n\n    return step\ns = make()\nprint(s(), s(), s())\n"),
    ("closure_late_binding", "fs = [lambda: i for i in range(3)]\nprint([f() for f in fs])\ngs = [lambda i=i: i for i in range(3)]\nprint([g() for g in gs])\n"),
    ("default_args", "def f(a, b=2, *args, c=3, **kw):\n    return a, b, args, c, kw\nprint(f(1))\nprint(f(1, 5, 6, 7, c=8, d=9))\n"),
    ("mutable_default", "def f(x, acc=[]):\n    acc.append(x)\n    return acc\nprint(f(1), f(2))\n"),
    ("keyword_only", "def f(*, a, b=1):\n    return a + b\nprint(f(a=2))\ntry:\n    f(1)\nexcept TypeError as e:\n    print(e)\n"),
    ("positional_only", "def f(a, b, /, c):\n    return a + b + c\nprint(f(1, 2, c=3))\ntry:\n    f(a=1, b=2, c=3)\nexcept TypeError as e:\n    print(e)\n"),
    ("star_unpack_call", "def f(a, b, c):\n    return a * 100 + b * 10 + c\nargs = [1, 2]\nprint(f(*args, 3), f(**{'a': 1, 'b': 2, 'c': 3}), f(1, *[2], **{'c': 3}))\n"),
    ("lambda_sort", "people = [('bob', 25), ('al', 30), ('cy', 20)]\nprint(sorted(people, key=lambda p: p[1]))\nprint(max(people, key=lambda p: len(p[0])))\n"),
    ("recursion_fib", "def fib(n):\n    return n if n < 2 else fib(n - 1) + fib(n - 2)\nprint([fib(i) for i in range(15)])\n"),
    ("generator_basic", "def gen():\n    yield 1\n    yield 2\n    return 3\ng = gen()\nprint(next(g), next(g))\ntry:\n    next(g)\nexcept StopIteration as e:\n    print('stop', e.value)\n"),
    ("generator_send", "def acc():\n    total = 0\n    while True:\n        x = yield total\n        total += x\ng = acc()\nnext(g)\nprint(g.send(5), g.send(10))\n"),
    ("yield_from", "def inner():\n    yield 1\n    yield 2\n    return 'r'\ndef outer():\n    r = yield from inner()\n    yield r\nprint(list(outer()))\n"),
    ("generator_expression", "print(sum(x * x for x in range(10)), list(x for x in 'ab'), any(c.isdigit() for c in 'a1'))\n"),
    ("class_basic", "class P:\n    def __init__(self, x):\n        self.x = x\n    def __repr__(self):\n        return f'P({self.x})'\nprint(P(3), [P(1)])\n"),
    ("class_inherit", "class A:\n    def hi(self):\n        return 'A'\nclass B(A):\n    def hi(self):\n        return 'B+' + super().hi()\nprint(B().hi(), isinstance(B(), A), issubclass(B, A), B.__mro__)\n"),
    ("class_attrs", "class C:\n    count = 0\n    def __init__(self):\n        C.count += 1\nC()\nC()\nprint(C.count, C().count)\n"),
    ("property", "class T:\n    def __init__(self):\n        self._c = 0\n    @property\n    def c(self):\n        return self._c\n    @c.setter\n    def c(self, v):\n        self._c = max(0, v)\nt = T()\nt.c = -5\nprint(t.c)\nt.c = 7\nprint(t.c)\n"),
    ("staticmethod_classmethod", "class M:\n    factor = 2\n    @staticmethod\n    def s(x):\n        return x + 1\n    @classmethod\n    def c(cls, x):\n        return x * cls.factor\nprint(M.s(1), M.c(5), M().c(2))\n"),
    ("dunder_ops", "class V:\n    def __init__(self, x, y):\n        self.x, self.y = x, y\n    def __add__(self, o):\n        return V(self.x + o.x, self.y + o.y)\n    def __eq__(self, o):\n        return (self.x, self.y) == (o.x, o.y)\n    def __repr__(self):\n        return f'V({self.x}, {self.y})'\n    def __len__(self):\n        return 2\n    def __getitem__(self, i):\n        return (self.x, self.y)[i]\nv = V(1, 2) + V(3, 4)\nprint(v, v == V(4, 6), len(v), v[1], list(v))\n"),
    ("dunder_compare", "from functools import total_ordering\n@total_ordering\nclass N:\n    def __init__(self, n):\n        self.n = n\n    def __lt__(self, o):\n        return self.n < o.n\n    def __eq__(self, o):\n        return self.n == o.n\nprint(N(1) < N(2), N(2) >= N(1), sorted([N(3), N(1)], key=lambda x: x.n)[0].n)\n"),
    ("context_manager", "class CM:\n    def __enter__(self):\n        print('enter')\n        return self\n    def __exit__(self, t, v, tb):\n        print('exit', t.__name__ if t else None)\n        return True\nwith CM():\n    raise ValueError('x')\nprint('after')\n"),
    ("try_finally", "def f():\n    try:\n        return 'try'\n    finally:\n        print('finally')\nprint(f())\n"),
    ("try_else", "try:\n    x = 1\nexcept Exception:\n    print('no')\nelse:\n    print('else', x)\nfinally:\n    print('fin')\n"),
    ("exception_hierarchy", "try:\n    {}['k']\nexcept LookupError as e:\n    print(type(e).__name__, isinstance(e, KeyError), e.args)\n"),
    ("raise_from", "try:\n    try:\n        1 / 0\n    except ZeroDivisionError as e:\n        raise ValueError('bad') from e\nexcept ValueError as e:\n    print(e, type(e.__cause__).__name__)\n"),
    ("custom_exception", "class AppError(Exception):\n    def __init__(self, code):\n        super().__init__(f'code {code}')\n        self.code = code\ntry:\n    raise AppError(42)\nexcept AppError as e:\n    print(e, e.code, repr(e))\n"),
    ("match_literals", "def f(x):\n    match x:\n        case 0:\n            return 'zero'\n        case 1 | 2:\n            return 'small'\n        case int(n) if n < 0:\n            return 'negative'\n        case _:\n            return 'other'\nprint([f(v) for v in [0, 2, -5, 9]])\n"),
    ("match_sequence", "def f(p):\n    match p:\n        case []:\n            return 'empty'\n        case [x]:\n            return f'one {x}'\n        case [x, *rest]:\n            return f'first {x} rest {rest}'\nprint(f([]), f([1]), f([1, 2, 3]))\n"),
    ("match_mapping", "def f(d):\n    match d:\n        case {'type': 'circle', 'r': r}:\n            return f'circle {r}'\n        case {'type': t, **rest}:\n            return f'{t} {rest}'\nprint(f({'type': 'circle', 'r': 2}), f({'type': 'sq', 'w': 1}))\n"),
    ("match_class", "class Pt:\n    __match_args__ = ('x', 'y')\n    def __init__(self, x, y):\n        self.x, self.y = x, y\ndef where(p):\n    match p:\n        case Pt(0, 0):\n            return 'origin'\n        case Pt(x, 0):\n            return f'x-axis {x}'\n        case Pt(x=x, y=y):\n            return f'{x},{y}'\nprint(where(Pt(0, 0)), where(Pt(3, 0)), where(Pt(1, 2)))\n"),
    ("decorator", "def shout(f):\n    def wrapper(*a):\n        return f(*a).upper()\n    return wrapper\n@shout\ndef greet(n):\n    return 'hi ' + n\nprint(greet('bo'))\n"),
    ("decorator_args", "def repeat(n):\n    def deco(f):\n        def w(*a):\n            return [f(*a) for _ in range(n)]\n        return w\n    return deco\n@repeat(3)\ndef one():\n    return 1\nprint(one())\n"),
    ("iterator_protocol", "class Count:\n    def __init__(self, n):\n        self.i, self.n = 0, n\n    def __iter__(self):\n        return self\n    def __next__(self):\n        if self.i >= self.n:\n            raise StopIteration\n        self.i += 1\n        return self.i\nprint(list(Count(3)), sum(Count(4)))\n"),
    ("assert_ok", "assert 1 + 1 == 2, 'math'\nprint('ok')\ntry:\n    assert False, 'boom'\nexcept AssertionError as e:\n    print('assert', e)\n"),
    ("print_options", "print(1, 2, 3, sep='-', end='!\\n')\nprint('a', 'b', sep='')\nprint()\nprint(*[1, 2])\n"),
    ("input_echo", "name = input('Name? ')\nprint('Hello,', name)\n"),
    ("bigint_math", "x = 2 ** 200\nprint(x, x % 1000007, x // 3 ** 50, -x // 7, str(x)[:10], len(str(x)))\n"),
    ("float_formatting", "for v in [0.1, 1/3, 2/3, 1e100, 1.0, -2.5, 123456789012345678.0, 5e-324]:\n    print(v, repr(v), f'{v:.3g}')\n"),
    ("string_building", "parts = []\nfor i in range(5):\n    parts.append(str(i) * i)\nprint(''.join(parts), '|'.join(parts))\ns = ''\nfor c in 'abc':\n    s += c.upper()\nprint(s)\n"),
    ("dict_ordering", "d = {}\nfor w in 'the quick brown fox jumps over the lazy dog'.split():\n    d[w] = d.get(w, 0) + 1\nprint(d)\nprint(sorted(d.items(), key=lambda kv: (-kv[1], kv[0]))[:3])\n"),
    ("set_ordering", "print({5, 3, 1, 9, 7}, {100, 2, 33}, {-1, -2, 3}, set(range(20, 0, -3)))\n"),
    ("nested_functions", "def outer(x):\n    def mid(y):\n        def inner(z):\n            return x + y + z\n        return inner\n    return mid\nprint(outer(1)(2)(3))\n"),
    ("scope_shadow", "x = 'global'\ndef f():\n    x = 'local'\n    return x\nprint(f(), x)\n"),
    ("exec_eval", "print(eval('1 + 2 * 3'))\nns = {}\nexec('y = 5\\nz = y * 2', ns)\nprint(ns['z'])\n"),
    ("type_builtin", "print(type(1), type('a'), type([]), type(None), type(type), type(print), type(lambda: 0).__name__)\n"),
    ("isinstance_tuple", "print(isinstance(3, (int, float)), isinstance('x', (int, float)), isinstance(True, int), issubclass(bool, int))\n"),
    ("getattr_setattr", "class O:\n    pass\no = O()\nsetattr(o, 'v', 4)\nprint(getattr(o, 'v'), getattr(o, 'w', 'dflt'), hasattr(o, 'v'))\ndelattr(o, 'v')\nprint(hasattr(o, 'v'))\n"),
    ("slots", "class S:\n    __slots__ = ('a',)\ns = S()\ns.a = 1\ntry:\n    s.b = 2\nexcept AttributeError as e:\n    print(e)\nprint(s.a)\n"),
    ("str_methods_chain", "print('  Hello, World!  '.strip().lower().replace('world', 'there').split(', '))\n"),
    ("enumerate_zip", "for i, (a, b) in enumerate(zip('xyz', [1, 2, 3]), start=10):\n    print(i, a, b)\n"),
    ("dict_comprehension", "sq = {n: n * n for n in range(6) if n % 2 == 0}\nprint(sq, {v: k for k, v in sq.items()})\n"),
    ("sorted_stability", "data = [('a', 2), ('b', 1), ('c', 2), ('d', 1)]\nprint(sorted(data, key=lambda t: t[1]))\n"),
    ("ternary", "for n in range(-1, 2):\n    print('pos' if n > 0 else 'zero' if n == 0 else 'neg')\n"),
    ("chained_comparisons", "x = 5\nprint(1 < x < 10, 1 < x > 10, x == 5 != 6, 0 <= x <= 4)\n"),
    ("truthiness", "for v in [0, 1, '', 'a', [], [0], {}, None, 0.0, 0j]:\n    print(repr(v), bool(v))\n"),
    ("is_vs_eq", "a = [1]\nb = [1]\nprint(a == b, a is b, None is None, a is not None)\n"),
    ("int_str_conversions", "print(str(255), int('11', 2), format(255, 'b'), '{:08b}'.format(5), int('z', 36), str(-0))\n"),
    ("global_counter_loop", "total = 0\nfor i in range(1, 101):\n    total += i\nprint(total)\n"),
    ("while_true_break", "n = 27\nsteps = 0\nwhile True:\n    if n == 1:\n        break\n    n = n // 2 if n % 2 == 0 else 3 * n + 1\n    steps += 1\nprint(steps)\n"),
    ("list_methods", "l = [3, 1, 2]\nl.append(4)\nl.extend([5, 6])\nl.insert(0, 0)\nl.remove(3)\nprint(l, l.pop(), l.pop(0), l)\nl.reverse()\nprint(l)\nl.clear()\nprint(l)\n"),
    ("list_slice_assign", "l = list(range(10))\nl[2:5] = ['a']\nprint(l)\nl[::2] = [0] * len(l[::2])\nprint(l)\n"),
    ("copy_semantics", "import copy\na = [[1, 2], [3]]\nb = copy.copy(a)\nc = copy.deepcopy(a)\na[0].append(9)\nprint(b, c)\n"),
    ("str_format_alignment", "for name, score in [('al', 9.5), ('beatrice', 10), ('c', 7.25)]:\n    print(f'{name:<10}|{score:>6.2f}|{score:^7}|')\n"),
    ("unpacking_nested", "for (a, b), c in [((1, 2), 3), ((4, 5), 6)]:\n    print(a + b + c)\nfirst, *_, last = 'python'\nprint(first, last)\n"),
    ("class_repr_default", "class Plain:\n    pass\nprint(type(Plain()).__name__, Plain.__name__, Plain.__qualname__, Plain.__module__)\n"),
    ("inheritance_super_init", "class Base:\n    def __init__(self, name):\n        self.name = name\nclass Child(Base):\n    def __init__(self, name, age):\n        super().__init__(name)\n        self.age = age\nc = Child('x', 3)\nprint(c.name, c.age, vars(c))\n"),
    ("multiple_inheritance", "class A:\n    def who(self):\n        return 'A'\nclass B(A):\n    def who(self):\n        return 'B' + super().who()\nclass C(A):\n    def who(self):\n        return 'C' + super().who()\nclass D(B, C):\n    def who(self):\n        return 'D' + super().who()\nprint(D().who(), [k.__name__ for k in D.__mro__])\n"),
    ("abstract_class", "from abc import ABC, abstractmethod\nclass Shape(ABC):\n    @abstractmethod\n    def area(self):\n        pass\nclass Sq(Shape):\n    def __init__(self, s):\n        self.s = s\n    def area(self):\n        return self.s ** 2\nprint(Sq(3).area())\ntry:\n    Shape()\nexcept TypeError as e:\n    print(e)\n"),
]

PROGRAMS["errors"] = [
    ("zero_division", "def f(x):\n    return 10 / x\nprint(f(2))\nprint(f(0))\n"),
    ("name_error", "print(undefined_name)\n"),
    ("name_error_suggestion", "value = 1\nprint(valeu)\n"),
    ("type_error_add", "print('a' + 1)\n"),
    ("type_error_call", "x = 5\nx()\n"),
    ("attribute_error", "class A:\n    pass\nA().missing\n"),
    ("attribute_error_none", "x = None\nx.upper()\n"),
    ("index_error", "l = [1, 2]\nprint(l[5])\n"),
    ("key_error", "d = {'a': 1}\nprint(d['b'])\n"),
    ("value_error_int", "int('12x')\n"),
    ("unbound_local", "x = 1\ndef f():\n    print(x)\n    x = 2\nf()\n"),
    ("recursion_limit", "def r(n):\n    return r(n + 1)\nr(0)\n"),
    ("assertion", "assert 1 > 2, 'impossible'\n"),
    ("custom_raise", "class Boom(Exception):\n    pass\nraise Boom('kaboom')\n"),
    ("raise_from_trace", "try:\n    {}['x']\nexcept KeyError as e:\n    raise RuntimeError('wrapped') from e\n"),
    ("context_trace", "try:\n    1 / 0\nexcept ZeroDivisionError:\n    print(undefined)\n"),
    ("nested_calls_trace", "def a():\n    b()\ndef b():\n    c()\ndef c():\n    [][0]\na()\n"),
    ("method_trace", "class K:\n    def m(self):\n        return self.n()\n    def n(self):\n        raise ValueError('in n')\nK().m()\n"),
    ("generator_trace", "def g():\n    yield 1\n    raise TypeError('gen fail')\nfor v in g():\n    print(v)\n"),
    ("lambda_trace", "f = lambda x: x / 0\nf(1)\n"),
    ("comprehension_trace", "print([1 / x for x in [1, 0]])\n"),
    ("system_exit_code", "import sys\nprint('before')\nsys.exit(3)\n"),
    ("system_exit_message", "raise SystemExit('stopping now')\n"),
    ("keyboard_interrupt_class", "raise KeyboardInterrupt\n"),
    ("stop_iteration", "it = iter([])\nnext(it)\n"),
    ("not_implemented", "raise NotImplementedError('todo')\n"),
    ("too_many_args", "def f(a):\n    pass\nf(1, 2)\n"),
    ("missing_args", "def f(a, b, c):\n    pass\nf(1)\n"),
    ("unexpected_kw", "def f(a):\n    pass\nf(a=1, b=2)\n"),
    ("unhashable", "s = {[1, 2]}\n"),
    ("not_subscriptable", "x = 5\nx[0]\n"),
    ("not_iterable", "for i in 42:\n    pass\n"),
    ("unpack_error", "a, b = [1, 2, 3]\n"),
    ("unpack_too_few", "a, b, c = (1, 2)\n"),
    ("compare_error", "print(1 < 'a')\n"),
    ("overflow_float", "print(2.0 ** 10000)\n"),
    ("import_error", "import no_such_module_here\n"),
    ("import_from_error", "from math import nope\n"),
    ("module_attr", "import math\nmath.nope\n"),
    ("str_index", "'abc'[10]\n"),
    ("dict_iter_change", "d = {1: 1}\nfor k in d:\n    d[k + 1] = 1\n"),
    ("list_remove_missing", "[1, 2].remove(3)\n"),
    ("pop_empty", "[].pop()\n"),
    ("exception_in_except", "try:\n    raise ValueError('first')\nexcept ValueError:\n    raise TypeError('second')\n"),
    ("finally_runs", "try:\n    print('working')\n    raise RuntimeError('fail')\nfinally:\n    print('cleanup')\n"),
    ("syntax_missing_colon", "if True\n    print(1)\n"),
    ("syntax_bad_indent", "def f():\nreturn 1\n"),
    ("syntax_unexpected_indent", "x = 1\n    y = 2\n"),
    ("syntax_unclosed_paren", "print((1, 2)\n"),
    ("syntax_unclosed_string", "s = 'abc\n"),
    ("syntax_invalid", "x = = 1\n"),
    ("syntax_assign_literal", "1 = x\n"),
    ("syntax_print_statement", "print 'hello'\n"),
    ("syntax_return_outside", "return 5\n"),
    ("syntax_break_outside", "break\n"),
    ("syntax_dedent_mismatch", "if True:\n        x = 1\n    y = 2\n"),
    ("syntax_keyword_arg_repeat", "f(a=1, a=2)\n"),
    ("syntax_star_assign", "*a = [1]\n"),
    ("syntax_nonlocal_module", "nonlocal x\n"),
    ("syntax_tab_error", "if True:\n\tx = 1\n        y = 2\n"),
    ("syntax_unmatched_bracket", "x = [1, 2)\n"),
    ("syntax_eof_in_block", "for i in range(3):\n"),
]

FORMATS = """
f"{42:5d}" | f"{42:<5d}|" | f"{42:^7}|" | f"{42:*>6}" | f"{-42:+d}" | f"{42: d}" | f"{42:=+6d}" | f"{1234567:_}" | f"{1234567:,d}"
f"{255:x}" | f"{255:#X}" | f"{8:o}" | f"{5:08b}" | f"{65:c}" | f"{3.14159:.2f}" | f"{3.14159:8.3f}|" | f"{-3.14159:+.1f}" | f"{0.000123:e}"
f"{123456.789:.2e}" | f"{1e-10:g}" | f"{123456789:g}" | f"{0.5:.0%}" | f"{1/3:.3%}" | f"{2.5:.0f}" | f"{3.5:.0f}" | f"{1e16:f}" | f"{1.0:g}"
f"{12345.6789:,.2f}" | f"{'text':>10}|" | f"{'text':.2}" | f"{'text':^10.2}|" | f"{True}" | f"{None!r}" | f"{'q'!r}" | f"{3.0}" | f"{1e300*1e10}"
format(1234.5, ',') | format(0.1, '.17f') | format(2**70, ',') | format(-0.0, '.1f') | format(1.5, 'e') | format(100, 'n') | format(7, '#06x')
'{:010.3f}'.format(-3.14159) | '{:,}'.format(-1234567.891) | '{0:{1}}'.format('x', 5) | '{:{}{}}'.format(1.5, '>', 8) | '{!s:>5}'.format(1)
"%.3s" % "abcdef" | "%-6s|" % "ab" | "%+.2e" % 12345.6789 | "%g" % 0.0001 | "%g" % 1e-5 | "%10.4f" % 3.14159265 | "%i" % 3.9 | "%#x" % 255
f"{3+4j}" | f"{1.5:>{8}}" | f"{[1, 2]!s:>10}" | f"{dict(a=1)}" | f"{(1,)}" | f"{b'hi'}" | f"{12:x>{4}}" | f"{-5:05}" | f"{5:-^9}"
format(float('nan'), '.2f') | format(float('inf'), '10') | format(-float('inf'), '+') | format(1e22, '.0f') | format(12.0, '') | format(12, '')
"""


def write_snip(name, programs):
    path = os.path.join(HERE, name + ".snip")
    with open(path, "w", encoding="latin-1", newline="\n") as f:
        for pname, src in programs:
            f.write("### %s\n%s" % (pname, src if src.endswith("\n") else src + "\n"))
    return path


def parse_snip(path):
    programs = []
    with open(path, encoding="latin-1", newline="\n") as f:
        text = f.read()
    for block in re.split(r"^### ", text, flags=re.M)[1:]:
        name, _, src = block.partition("\n")
        programs.append((name.strip(), src))
    return programs


def run_cpython(src, stdin):
    with tempfile.TemporaryDirectory() as d:
        p = os.path.join(d, "snippet.py")
        with open(p, "w", encoding="latin-1", newline="\n") as f:
            f.write(src)
        env = dict(os.environ, PYTHONHASHSEED="0", PYTHONIOENCODING="latin-1", PYTHONUTF8="0")
        r = subprocess.run([sys.executable, "-B", "-s", "snippet.py"], cwd=d, input=stdin, capture_output=True, env=env,
                           timeout=60)
    out = r.stdout.replace(b"\r\n", b"\n").decode("latin-1")
    err = r.stderr.replace(b"\r\n", b"\n").decode("latin-1")
    err = re.sub(r'File "[^"\n]*snippet\.py"', 'File "/snippet.py"', err)
    return out, err


def main():
    programs = {
        "numbers": [("n%03d" % i, expr_program(e)) for i, e in enumerate(split_cases(NUMBERS))],
        "strings": [("s%03d" % i, expr_program(e)) for i, e in enumerate(split_cases(STRINGS))],
        "collections": [("c%03d" % i, expr_program(e)) for i, e in enumerate(split_cases(COLLECTIONS))],
        "formats": [("f%03d" % i, expr_program(e)) for i, e in enumerate(split_cases(FORMATS))],
    }
    programs.update(PROGRAMS)
    total = 0
    for name, progs in programs.items():
        path = write_snip(name, progs)
        with open(os.path.join(HERE, name + ".expected"), "w", encoding="latin-1", newline="\n") as f:
            for pname, src in parse_snip(path):
                out, err = run_cpython(src, b"Ada\n")
                f.write("@@@ %s\n%d %d\n%s%s" % (pname, len(out), len(err), out, err))
                total += 1
    print("wrote %d snippets" % total)


if __name__ == "__main__":
    main()
