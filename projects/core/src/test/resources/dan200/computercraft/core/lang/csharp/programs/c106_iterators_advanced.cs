using System;
using System.Collections.Generic;
using System.Linq;

class Tree<T> : IEnumerable<T> where T : IComparable<T>
{
    class Node { public T Value = default!; public Node? Left, Right; }
    Node? root;
    public int Count { get; private set; }
    public void Add(T v)
    {
        Count++;
        if (root == null) { root = new Node { Value = v }; return; }
        var cur = root;
        while (true)
        {
            if (v.CompareTo(cur.Value) < 0) { if (cur.Left == null) { cur.Left = new Node { Value = v }; return; } cur = cur.Left; }
            else { if (cur.Right == null) { cur.Right = new Node { Value = v }; return; } cur = cur.Right; }
        }
    }
    IEnumerable<T> InOrder(Node? n)
    {
        if (n == null) yield break;
        foreach (var x in InOrder(n.Left)) yield return x;
        yield return n.Value;
        foreach (var x in InOrder(n.Right)) yield return x;
    }
    public IEnumerator<T> GetEnumerator() => InOrder(root).GetEnumerator();
    System.Collections.IEnumerator System.Collections.IEnumerable.GetEnumerator() => GetEnumerator();
}

class Program
{
    static IEnumerable<long> Fibs()
    {
        long a = 0, b = 1;
        while (true)
        {
            yield return a;
            (a, b) = (b, a + b);
        }
    }

    static IEnumerable<int> Primes()
    {
        var found = new List<int>();
        for (int n = 2; ; n++)
        {
            if (found.All(p => n % p != 0))
            {
                found.Add(n);
                yield return n;
            }
        }
    }

    static IEnumerable<string> Traced(string tag)
    {
        Console.WriteLine("start " + tag);
        try
        {
            yield return tag + "1";
            yield return tag + "2";
        }
        finally
        {
            Console.WriteLine("dispose " + tag);
        }
    }

    static void Main()
    {
        var t = new Tree<int>();
        foreach (var v in new[] { 50, 30, 70, 20, 40, 60, 80, 35 }) t.Add(v);
        Console.WriteLine(string.Join(",", t) + " count=" + t.Count + " max=" + t.Max() + " evens=" + t.Count(x => x % 20 == 0));
        Console.WriteLine(string.Join(",", Fibs().Skip(10).Take(5)) + " " + Fibs().TakeWhile(f => f < 100).Count());
        Console.WriteLine(string.Join(",", Primes().Take(10)) + " " + Primes().First(p => p > 100));
        foreach (var s in Traced("a")) Console.WriteLine("got " + s);
        var lazy = Traced("b");
        Console.WriteLine("created");
        Console.WriteLine(string.Join("+", lazy));
        using var e = Fibs().GetEnumerator();
        e.MoveNext(); e.MoveNext(); e.MoveNext();
        Console.WriteLine(e.Current);
        var words = new Tree<string>();
        foreach (var w in "the quick brown fox jumps".Split(' ')) words.Add(w);
        Console.WriteLine(string.Join(" ", words.Reverse()));
    }
}
