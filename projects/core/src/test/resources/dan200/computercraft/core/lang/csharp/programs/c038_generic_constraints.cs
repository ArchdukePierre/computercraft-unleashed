using System;
using System.Collections.Generic;

interface IShape { double Area { get; } }
class Sq : IShape { public double S; public double Area => S * S; }
class Ci : IShape { public double R; public double Area => Math.PI * R * R; }

class Repository<T> where T : class, new()
{
    private readonly List<T> items = new();
    public T Create() { var t = new T(); items.Add(t); return t; }
    public int Count => items.Count;
}

class Entity { public int Id; }

static class Ext
{
    public static T Largest<T>(this IEnumerable<T> xs) where T : IShape
    {
        T best = default!;
        double max = double.MinValue;
        foreach (var x in xs) if (x.Area > max) { max = x.Area; best = x; }
        return best;
    }
    public static string Joined<T>(this IEnumerable<T> xs, string sep = ",") => string.Join(sep, xs);
    public static int Twice(this int x) => x * 2;
    public static bool IsBlank(this string? s) => string.IsNullOrWhiteSpace(s);
}

class Program
{
    static T Clamp<T>(T v, T lo, T hi) where T : IComparable<T>
    {
        if (v.CompareTo(lo) < 0) return lo;
        if (v.CompareTo(hi) > 0) return hi;
        return v;
    }

    static void Main()
    {
        var shapes = new List<IShape> { new Sq { S = 2 }, new Ci { R = 1.5 }, new Sq { S = 1 } };
        Console.WriteLine(shapes.Largest().Area.ToString("F3"));
        var repo = new Repository<Entity>();
        repo.Create().Id = 5;
        repo.Create();
        Console.WriteLine(repo.Count);
        Console.WriteLine(new[] { 1, 2, 3 }.Joined("-") + " " + 21.Twice() + " " + "  ".IsBlank() + " " + "x".IsBlank());
        Console.WriteLine(Clamp(15, 0, 10) + " " + Clamp(-2.5, -1.0, 1.0) + " " + Clamp("m", "a", "k"));
    }
}
