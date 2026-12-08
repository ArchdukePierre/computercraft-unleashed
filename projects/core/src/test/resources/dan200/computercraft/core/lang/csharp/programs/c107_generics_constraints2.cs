using System;
using System.Collections.Generic;

interface IEntity { int Id { get; } }
interface IRepository<T> where T : class, IEntity
{
    void Add(T item);
    T? Find(int id);
    IReadOnlyList<T> All { get; }
}

class Repo<T> : IRepository<T> where T : class, IEntity
{
    private readonly List<T> items = new();
    public void Add(T item) => items.Add(item);
    public T? Find(int id) => items.Find(i => i.Id == id);
    public IReadOnlyList<T> All => items;
}

class User : IEntity
{
    public int Id { get; init; }
    public string Name { get; init; } = "";
    public override string ToString() => $"User({Id}, {Name})";
}

class Pair<TFirst, TSecond>
{
    public TFirst First { get; }
    public TSecond Second { get; }
    public Pair(TFirst f, TSecond s) { First = f; Second = s; }
    public Pair<TSecond, TFirst> Swap() => new(Second, First);
    public override string ToString() => $"<{First}, {Second}>";
}

static class Ext
{
    public static T MaxOf<T>(this IEnumerable<T> src) where T : IComparable<T>
    {
        using var e = src.GetEnumerator();
        if (!e.MoveNext()) throw new InvalidOperationException("empty");
        var best = e.Current;
        while (e.MoveNext()) if (e.Current.CompareTo(best) > 0) best = e.Current;
        return best;
    }
    public static string Joined<T>(this IEnumerable<T> src, string sep = ",") => string.Join(sep, src);
    public static TResult Pipe<T, TResult>(this T value, Func<T, TResult> f) => f(value);
}

class Program
{
    static T Create<T>() where T : new() => new T();
    static void Swap<T>(ref T a, ref T b) { (a, b) = (b, a); }
    static bool IsDefault<T>(T value) => EqualityComparer<T>.Default.Equals(value, default!);

    static void Main()
    {
        IRepository<User> repo = new Repo<User>();
        repo.Add(new User { Id = 1, Name = "ann" });
        repo.Add(new User { Id = 2, Name = "bob" });
        Console.WriteLine(repo.Find(2) + " " + (repo.Find(3) == null) + " " + repo.All.Count);
        var p = new Pair<int, string>(1, "one");
        Console.WriteLine(p + " " + p.Swap() + " " + p.Swap().First.Length);
        Console.WriteLine(new[] { 3, 9, 2 }.MaxOf() + " " + new[] { "b", "a" }.MaxOf() + " " + new List<int> { 1, 2, 3 }.Joined("|") + " " + 5.Pipe(x => x * x));
        var u = Create<User>();
        Console.WriteLine(u + " " + Create<List<int>>().Count);
        int x = 1, y = 2;
        Swap(ref x, ref y);
        string s1 = "a", s2 = "b";
        Swap(ref s1, ref s2);
        Console.WriteLine(x + " " + y + " " + s1 + " " + s2);
        Console.WriteLine(IsDefault<string?>(null) + " " + IsDefault("") + " " + IsDefault<User?>(null) + " " + IsDefault(u));
        try { Array.Empty<int>().MaxOf(); }
        catch (InvalidOperationException e) { Console.WriteLine(e.Message); }
    }
}
