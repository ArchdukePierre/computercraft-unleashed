import json
import string
from string import Template, Formatter

data = {"name": "Turtle", "fuel": 1000, "pos": [1.5, -2, 3e20], "ok": True, "none": None, "nested": {"a": [], "b": {}}}
s = json.dumps(data)
print(s)
print(json.dumps(data, indent=2, sort_keys=True))
print(json.dumps([1, "two", 3.0], separators=(",", ":")), json.dumps("caf\u00e9 \"quoted\"\n\ttab"), json.dumps("caf\u00e9", ensure_ascii=False))
print(json.dumps({1: "a", 2.5: "b", True: "c", None: "d"}), json.dumps(float("inf")), json.dumps([float("nan")]))
print(json.dumps((1, 2)), json.dumps({"k": (3, 4)}, indent="--"), json.dumps(12345678901234567890))
back = json.loads(s)
print(back == data, back["pos"], type(back["fuel"]).__name__, type(back["pos"][0]).__name__)
print(json.loads('[1, 2.5, "x", true, false, null, {"a": {"b": [1e3, -0.5]}}]'))
print(json.loads('"\\u00e9\\n\\t\\"\\\\"'), json.loads(' {"x" : 1 , "y":[ ]} '), json.loads("123"), json.loads("-0"), json.loads("1E2"))
print(json.loads('{"a": 1, "a": 2}'), json.loads("NaN"), json.loads("[Infinity, -Infinity]"))
print(json.loads('{"b": 1, "a": 2}', object_pairs_hook=list), json.loads('{"v": 1.5}', parse_float=str))
print(json.loads('{"x": 1}', object_hook=lambda d: sorted(d.items())))
for bad in ['', '[1, 2', '{"a" 1}', '{"a": 1,}', '[1,]', '"abc', 'tru', '{1: 2}', '[1] x', '"\\x"', '"a\tb"', '01', '{"a":1 "b":2}']:
    try:
        json.loads(bad)
    except json.JSONDecodeError as e:
        print(repr(bad), "->", e, "|", e.msg, e.pos, e.lineno, e.colno)
try:
    json.dumps({"s": {1, 2}})
except TypeError as e:
    print("TypeError:", e)
try:
    json.dumps({(1, 2): 3})
except TypeError as e:
    print("TypeError:", e)
print(json.dumps({(1, 2): 3, "ok": 1}, skipkeys=True))
circ = []
circ.append(circ)
try:
    json.dumps(circ)
except ValueError as e:
    print("ValueError:", e)


class Pt:
    def __init__(self, x, y):
        self.x, self.y = x, y


class PtEncoder(json.JSONEncoder):
    def default(self, o):
        if isinstance(o, Pt):
            return {"x": o.x, "y": o.y}
        return super().default(o)


print(json.dumps([Pt(1, 2)], cls=PtEncoder), json.dumps(Pt(3, 4), default=lambda o: o.__dict__))
print(json.loads(json.dumps({"deep": [[[{"k": "v"}]]]})), json.dumps(json.loads('{"z": 1, "a": 2}')))

print(string.ascii_letters, string.digits, string.hexdigits, string.octdigits)
print(repr(string.punctuation), repr(string.whitespace), len(string.printable))
print(string.capwords("hello   world  foo"), string.capwords("a-b c-d", "-"))
t = Template("$who likes $what, ${who}s cost $$5")
print(t.substitute(who="tim", what="kung pao"), t.safe_substitute(who="x"))
print(Template("$a $b").substitute({"a": 1}, b=2), Template("no vars").substitute())
try:
    Template("$missing").substitute()
except KeyError as e:
    print("KeyError", e)
try:
    Template("bad $ placeholder").substitute()
except ValueError as e:
    print("ValueError", e)
f = Formatter()
print(f.format("{0} and {1}", "spam", "eggs"), f.format("{name:>8}|{n:.2f}", name="x", n=3.14159))
print(list(f.parse("a{0}b{x!r:>3}c{{d}}")))
