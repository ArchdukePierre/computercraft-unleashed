using System;
using System.Collections.Generic;
using System.Linq;

class Program
{
    static long Ackermann(long m, long n) => m == 0 ? n + 1 : n == 0 ? Ackermann(m - 1, 1) : Ackermann(m - 1, Ackermann(m, n - 1));

    static void Hanoi(int n, char from, char to, char via, List<string> moves)
    {
        if (n == 0) return;
        Hanoi(n - 1, from, via, to, moves);
        moves.Add($"{from}{to}");
        Hanoi(n - 1, via, to, from, moves);
    }

    static IEnumerable<string> Permutations(string s)
    {
        if (s.Length <= 1) { yield return s; yield break; }
        for (int i = 0; i < s.Length; i++)
            foreach (var rest in Permutations(s.Remove(i, 1)))
                yield return s[i] + rest;
    }

    static List<List<int>> Subsets(int[] items)
    {
        var all = new List<List<int>> { new() };
        foreach (var x in items)
        {
            int n = all.Count;
            for (int i = 0; i < n; i++) all.Add(new List<int>(all[i]) { x });
        }
        return all;
    }

    static void Main()
    {
        Console.WriteLine(Ackermann(2, 3));
        var moves = new List<string>();
        Hanoi(4, 'A', 'C', 'B', moves);
        Console.WriteLine(moves.Count + ": " + string.Join(" ", moves.Take(7)));
        Console.WriteLine(string.Join(" ", Permutations("abc")));
        Console.WriteLine(string.Join(" ", Subsets(new[] { 1, 2, 3 }).Select(s => "{" + string.Join(",", s) + "}")));
    }
}
