using System;
using System.Collections.Generic;
using System.Linq;

class Program
{
    static void Main()
    {
        var d = new Dictionary<int, string>();
        for (int i = 1; i <= 6; i++) d[i * 10] = "v" + i;
        d.Remove(20);
        d.Remove(40);
        d[70] = "new70";
        d[80] = "new80";
        d[90] = "new90";
        Console.WriteLine(string.Join(" ", d.Keys));
        Console.WriteLine(string.Join(" ", d.Values));
        var set = new HashSet<string> { "a", "b", "c", "d" };
        set.Remove("b");
        set.Add("e");
        set.Add("f");
        Console.WriteLine(string.Join("", set));
        set.UnionWith(new[] { "z", "a" });
        set.IntersectWith(new[] { "a", "c", "z", "q" });
        Console.WriteLine(string.Join("", set));
        var counts = new Dictionary<string, int>();
        foreach (var w in "b a c b a b".Split(' '))
        {
            counts.TryGetValue(w, out int c);
            counts[w] = c + 1;
        }
        foreach (var kv in counts.OrderBy(kv => kv.Key)) Console.Write(kv + " ");
        Console.WriteLine();
        var inverted = counts.ToDictionary(kv => kv.Value, kv => kv.Key);
        Console.WriteLine(inverted[3] + inverted[1]);
        try { d.Add(10, "dup"); }
        catch (ArgumentException e) { Console.WriteLine(e.Message); }
        try { Console.WriteLine(d[999]); }
        catch (KeyNotFoundException e) { Console.WriteLine(e.Message); }
    }
}
