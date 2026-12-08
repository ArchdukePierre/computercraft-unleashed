var st = new MyStack<int>(4);
st.Push(1); st.Push(2);
Console.WriteLine(st.Pop() + " " + st.Peek() + " " + st.Count);
Console.WriteLine(st.TryPopOrDefault() + " " + st.TryPopOrDefault() + " " + st.TryPopOrDefault());
Console.WriteLine(Find(new[] { 1, 2, 3 }, x => x > 5) + " " + Find(new[] { "a" }, x => x == "b") + "|");
Console.WriteLine(Default<int>() + " " + Default<bool>() + " " + Default<double>() + " " + (Default<string>() == null) + "|");
var grid = new Grid<int>(2, 2);
grid[1, 1] = 5;
Console.WriteLine(grid[0, 0] + grid[1, 1]);
var flags = new Grid<bool>(1, 1);
Console.WriteLine(flags[0, 0]);
var opt = new Holder<double>();
Console.WriteLine(opt.Value + 1.5);
var dict = new Dictionary<string, int>();
dict.TryGetValue("missing", out int missing);
Console.WriteLine(missing + 1);
var nums = new List<int> { 4, 8 };
Console.WriteLine(nums.Find(x => x > 100) + " " + nums.FirstOrDefault(x => x > 100) + " " + nums.LastOrDefault());

static T Find<T>(T[] items, Predicate<T> p)
{
    foreach (var x in items) if (p(x)) return x;
    return default;
}
static T Default<T>() => default(T);

class MyStack<T>
{
    private T[] items;
    private int count;
    public MyStack(int cap) { items = new T[cap]; }
    public int Count => count;
    public void Push(T x) { items[count++] = x; }
    public T Pop() => items[--count];
    public T Peek() => items[count - 1];
    public T TryPopOrDefault() => count > 0 ? items[--count] : default;
}
class Grid<T>
{
    readonly T[,] cells;
    public Grid(int w, int h) { cells = new T[w, h]; }
    public T this[int x, int y] { get => cells[x, y]; set => cells[x, y] = value; }
}
class Holder<T>
{
    public T Value;
}
