var counter = 0;
int total = 10, other;
other = 5;
var (a, b) = (1, 2);
Bump(); Bump();
Console.WriteLine(counter + " " + Twice(total) + " " + a + b + other);
if (int.TryParse("42", out var parsed)) Console.WriteLine(parsed + Twice(1));
object o = 3;
if (o is int n) Console.WriteLine(n + Twice(n));
string s = $"{Twice(2)}";
Console.WriteLine(s);
var list = new List<int> { 3, 1, 2 };
list.Sort((x, y) => Cmp(x, y));
Console.WriteLine(string.Join(",", list));
foreach (var x in Evens(6)) Console.Write(x + " ");
Console.WriteLine();
Console.WriteLine(Fib(20) + " " + new Calc().Run(4) + " " + Calc.Sum(new[] { 1, 2, 3 }));
var fs = new List<Func<int>>();
for (int i = 0; i < 3; i++) { int sq = i * i; fs.Add(() => sq + Twice(0)); }
Console.WriteLine(string.Join(",", fs.Select(f => f())));
void Bump() => counter++;
int Twice(int v) => v * 2 + counter * 0;
static int Cmp(int x, int y) => y.CompareTo(x);
static IEnumerable<int> Evens(int max) { for (int i = 0; i <= max; i += 2) yield return i; }
static long Fib(int n) => n < 2 ? n : Fib(n - 1) + Fib(n - 2);
Console.WriteLine("after funcs " + Twice(counter));

class Calc
{
    public int Run(int x)
    {
        return Square(x) + Helper();
        int Square(int v) => v * v;
        int Helper() { var t = 1; return t + x; }
    }

    public static int Sum(int[] xs)
    {
        int acc = 0;
        foreach (var v in xs) Add(v);
        return acc;
        void Add(int v) => acc += v;
    }
}
