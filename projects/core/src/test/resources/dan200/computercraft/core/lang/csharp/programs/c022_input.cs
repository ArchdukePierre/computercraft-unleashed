using System;
using System.Collections.Generic;

class Program
{
    static void Main()
    {
        int n = int.Parse(Console.ReadLine()!);
        var nums = new List<int>();
        for (int i = 0; i < n; i++) nums.Add(int.Parse(Console.ReadLine()!.Trim()));
        string? line;
        var words = new List<string>();
        while ((line = Console.ReadLine()) != null)
        {
            if (line.Length == 0) continue;
            words.AddRange(line.Split(' ', StringSplitOptions.RemoveEmptyEntries));
        }
        Console.WriteLine($"sum={nums.Sum()} words={words.Count}");
        words.Sort(StringComparer.Ordinal);
        Console.WriteLine(string.Join(",", words));
    }
}
