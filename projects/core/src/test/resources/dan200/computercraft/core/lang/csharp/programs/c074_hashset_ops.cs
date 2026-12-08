using System;
using System.Collections.Generic;
using System.Linq;

class Program
{
    static string Show<T>(IEnumerable<T> s) => "{" + string.Join(",", s) + "}";

    static void Main()
    {
        var a = new HashSet<int> { 1, 2, 3, 4, 5 };
        var b = new HashSet<int> { 4, 5, 6, 7 };
        var union = new HashSet<int>(a); union.UnionWith(b);
        var inter = new HashSet<int>(a); inter.IntersectWith(b);
        var diff = new HashSet<int>(a); diff.ExceptWith(b);
        var sym = new HashSet<int>(a); sym.SymmetricExceptWith(b);
        Console.WriteLine(Show(union) + " " + Show(inter) + " " + Show(diff) + " " + Show(sym));
        Console.WriteLine(a.IsSubsetOf(union) + " " + a.Overlaps(b) + " " + inter.IsProperSubsetOf(a) + " " + a.SetEquals(new[] { 5, 4, 3, 2, 1 }));
        Console.WriteLine(a.RemoveWhere(x => x % 2 == 0) + " " + Show(a));
        var words = new HashSet<string>(StringComparer.OrdinalIgnoreCase) { "Apple", "apple", "APPLE", "pear" };
        Console.WriteLine(words.Count + " " + words.Contains("PEAR"));
        var seen = new HashSet<char>();
        var dupes = "programming".Where(c => !seen.Add(c)).Distinct();
        Console.WriteLine(new string(dupes.ToArray()));
    }
}
