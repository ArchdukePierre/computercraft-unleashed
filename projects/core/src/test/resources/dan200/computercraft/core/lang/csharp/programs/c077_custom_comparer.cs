using System;
using System.Collections.Generic;
using System.Linq;

class LengthThenAlpha : IComparer<string>
{
    public int Compare(string? x, string? y)
    {
        int c = x!.Length.CompareTo(y!.Length);
        return c != 0 ? c : string.CompareOrdinal(x, y);
    }
}

class Program
{
    static void Main()
    {
        var words = new List<string> { "pear", "fig", "banana", "kiwi", "apple", "date", "plum" };
        words.Sort(new LengthThenAlpha());
        Console.WriteLine(string.Join(" ", words));
        var set = new SortedSet<string>(words, new LengthThenAlpha());
        Console.WriteLine(set.Min + " " + set.Max + " " + set.Count);
        var dict = new SortedDictionary<string, int>(new LengthThenAlpha());
        foreach (var w in words) dict[w] = w.Length;
        Console.WriteLine(string.Join(",", dict.Keys));
        var ordered = words.OrderBy(w => w, new LengthThenAlpha()).Reverse();
        Console.WriteLine(string.Join(" ", ordered));
        var byLast = words.OrderBy(w => w[^1]).ThenBy(w => w);
        Console.WriteLine(string.Join(" ", byLast));
        var stable = new[] { (1, "a"), (0, "b"), (1, "c"), (0, "d") }.OrderBy(t => t.Item1).Select(t => t.Item2);
        Console.WriteLine(string.Join("", stable));
    }
}
