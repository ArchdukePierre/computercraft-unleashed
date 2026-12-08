using System;
using System.Collections.Generic;

class Box<T>
{
    public T Value { get; set; }
    public Box(T value) { Value = value; }
    public Box<U> Map<U>(Func<T, U> f) => new Box<U>(f(Value));
    public override string ToString() => $"Box({Value})";
}

class Pair<A, B>
{
    public A First;
    public B Second;
    public Pair(A a, B b) { First = a; Second = b; }
}

static class Util
{
    public static T Max<T>(T a, T b) where T : IComparable<T> => a.CompareTo(b) >= 0 ? a : b;
    public static void Swap<T>(ref T a, ref T b) { T t = a; a = b; b = t; }
    public static List<T> Repeat<T>(T x, int n)
    {
        var list = new List<T>();
        for (int i = 0; i < n; i++) list.Add(x);
        return list;
    }
}

class Program
{
    static void Main()
    {
        var b = new Box<int>(21);
        var s = b.Map(x => x * 2).Map(x => "v" + x);
        Console.WriteLine(b);
        Console.WriteLine(s);
        Console.WriteLine(Util.Max(3, 9));
        Console.WriteLine(Util.Max("pear", "apple"));
        Console.WriteLine(Util.Max(2.5, -1.0));
        int x = 1, y = 2;
        Util.Swap(ref x, ref y);
        Console.WriteLine($"{x} {y}");
        var p = new Pair<string, double>("pi", 3.14159);
        Console.WriteLine(p.First + "=" + p.Second);
        Console.WriteLine(string.Join(",", Util.Repeat('z', 3)));
        Console.WriteLine(string.Join(",", Util.Repeat(1.5, 2)));
    }
}
