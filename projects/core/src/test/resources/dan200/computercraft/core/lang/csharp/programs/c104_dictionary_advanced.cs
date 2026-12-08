using System;
using System.Collections.Generic;
using System.Linq;

class Program
{
    static void Main()
    {
        var d = new Dictionary<string, int>(StringComparer.OrdinalIgnoreCase) { ["One"] = 1, ["two"] = 2 };
        d["ONE"] = 11;
        Console.WriteLine(d.Count + " " + d["one"] + " " + d.ContainsKey("TWO") + " " + string.Join(",", d.Keys));
        Console.WriteLine(d.TryAdd("Two", 5) + " " + d.TryAdd("three", 3) + " " + d.Remove("one", out var removed) + " " + removed);
        if (d.TryGetValue("missing", out var v)) Console.WriteLine("found"); else Console.WriteLine("missing " + v);
        var sd = new SortedDictionary<int, string> { [5] = "five", [1] = "one", [3] = "three" };
        sd.Add(2, "two");
        Console.WriteLine(string.Join(" ", sd.Select(kv => kv.Key + "=" + kv.Value)) + " " + sd.First().Value + " " + sd.Last().Key);
        try
        {
            sd.Add(2, "again");
        }
        catch (ArgumentException e)
        {
            Console.WriteLine(e.Message);
        }
        try
        {
            Console.WriteLine(sd[42]);
        }
        catch (KeyNotFoundException e)
        {
            Console.WriteLine(e.Message);
        }
        var counts = new Dictionary<char, int>();
        foreach (var ch in "abracadabra") counts[ch] = counts.TryGetValue(ch, out var c) ? c + 1 : 1;
        Console.WriteLine(string.Join(",", counts.OrderByDescending(kv => kv.Value).ThenBy(kv => kv.Key).Select(kv => $"{kv.Key}{kv.Value}")));
        var inverted = counts.GroupBy(kv => kv.Value).ToDictionary(g => g.Key, g => string.Concat(g.Select(kv => kv.Key)));
        Console.WriteLine(string.Join(" ", inverted.OrderBy(kv => kv.Key).Select(kv => kv.Key + ":" + kv.Value)));
        var order = new Dictionary<int, string>();
        for (int i = 0; i < 6; i++) order[i] = "v" + i;
        order.Remove(2);
        order.Remove(4);
        order[10] = "ten";
        order[11] = "eleven";
        order[12] = "twelve";
        Console.WriteLine(string.Join(",", order.Keys));
        var sl = new SortedList<string, int> { { "pear", 3 }, { "apple", 1 }, { "fig", 2 } };
        Console.WriteLine(string.Join(",", sl.Keys) + " " + sl.IndexOfKey("fig") + " " + sl.Values[0] + " " + sl.ContainsValue(3));
        var nested = new Dictionary<string, Dictionary<string, int>>();
        foreach (var (k1, k2) in new[] { ("a", "x"), ("a", "y"), ("b", "x"), ("a", "x") })
        {
            if (!nested.TryGetValue(k1, out var inner)) nested[k1] = inner = new Dictionary<string, int>();
            inner[k2] = inner.GetValueOrDefault(k2) + 1;
        }
        Console.WriteLine(string.Join(" ", nested.Select(kv => kv.Key + "{" + string.Join(",", kv.Value.Select(x => x.Key + "=" + x.Value)) + "}")));
    }
}
