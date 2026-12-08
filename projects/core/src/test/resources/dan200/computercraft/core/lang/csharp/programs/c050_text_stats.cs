using System;
using System.Linq;
using System.Collections.Generic;

class Program
{
    static void Main()
    {
        string text = "It was the best of times, it was the worst of times, it was the age of wisdom.";
        var words = text.ToLower().Split(new[] { ' ', ',', '.' }, StringSplitOptions.RemoveEmptyEntries);
        Console.WriteLine($"words={words.Length} unique={words.Distinct().Count()} chars={text.Length}");
        var freq = new SortedDictionary<string, int>();
        foreach (var w in words) freq[w] = freq.TryGetValue(w, out var n) ? n + 1 : 1;
        foreach (var kv in freq.Where(kv => kv.Value > 1)) Console.WriteLine($"{kv.Key}: {new string('*', kv.Value)}");
        var longest = words.OrderByDescending(w => w.Length).ThenBy(w => w).First();
        Console.WriteLine("longest: " + longest);
        var letters = text.Where(char.IsLetter).GroupBy(char.ToLower).OrderByDescending(g => g.Count()).ThenBy(g => g.Key).Take(3);
        Console.WriteLine(string.Join(" ", letters.Select(g => $"{g.Key}{g.Count()}")));
        var sentence = string.Join(" ", words.Select((w, i) => i % 2 == 0 ? w.ToUpper() : w));
        Console.WriteLine(sentence);
        Console.WriteLine(text.IndexOf("worst") + " " + text.Replace("times", "days").Substring(0, 30));
    }
}
