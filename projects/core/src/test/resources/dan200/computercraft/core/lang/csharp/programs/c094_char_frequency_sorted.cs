using System;
using System.Linq;

class Program
{
    static void Main()
    {
        string text = Console.ReadLine() ?? "";
        var counts = text.Where(char.IsLetter).Select(char.ToLower).GroupBy(c => c)
            .Select(g => (Letter: g.Key, Count: g.Count()))
            .OrderByDescending(x => x.Count).ThenBy(x => x.Letter);
        foreach (var (letter, count) in counts) Console.WriteLine($"{letter}: {count}");
        Console.WriteLine(text.Length + " " + text.Split(' ', StringSplitOptions.RemoveEmptyEntries).Length);
    }
}
