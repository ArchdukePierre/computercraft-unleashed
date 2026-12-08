using System;
using System.Collections.Generic;
using System.Linq;

class Program
{
    static bool Balanced(string s)
    {
        var st = new Stack<char>();
        var pairs = new Dictionary<char, char> { [')'] = '(', [']'] = '[', ['}'] = '{' };
        foreach (var c in s)
        {
            if ("([{".Contains(c)) st.Push(c);
            else if (pairs.ContainsKey(c))
            {
                if (st.Count == 0 || st.Pop() != pairs[c]) return false;
            }
        }
        return st.Count == 0;
    }

    static List<int> Primes(int n)
    {
        var sieve = new bool[n + 1];
        var result = new List<int>();
        for (int i = 2; i <= n; i++)
        {
            if (sieve[i]) continue;
            result.Add(i);
            for (long j = (long)i * i; j <= n; j += i) sieve[j] = true;
        }
        return result;
    }

    static int BinarySearch(int[] a, int x)
    {
        int lo = 0, hi = a.Length - 1;
        while (lo <= hi)
        {
            int mid = lo + (hi - lo) / 2;
            if (a[mid] == x) return mid;
            if (a[mid] < x) lo = mid + 1; else hi = mid - 1;
        }
        return -1;
    }

    static long Knapsack(int[] w, int[] v, int cap)
    {
        var dp = new long[cap + 1];
        for (int i = 0; i < w.Length; i++)
            for (int c = cap; c >= w[i]; c--)
                dp[c] = Math.Max(dp[c], dp[c - w[i]] + v[i]);
        return dp[cap];
    }

    static Dictionary<int, int> Bfs(Dictionary<int, List<int>> g, int start)
    {
        var dist = new Dictionary<int, int> { [start] = 0 };
        var q = new Queue<int>();
        q.Enqueue(start);
        while (q.Count > 0)
        {
            var u = q.Dequeue();
            foreach (var v in g[u])
            {
                if (dist.ContainsKey(v)) continue;
                dist[v] = dist[u] + 1;
                q.Enqueue(v);
            }
        }
        return dist;
    }

    static void Main()
    {
        foreach (var s in new[] { "([]{})", "([)]", "((", "" }) Console.Write(Balanced(s) + " ");
        Console.WriteLine();
        Console.WriteLine(string.Join(" ", Primes(50)));
        var sorted = Primes(100).ToArray();
        Console.WriteLine(BinarySearch(sorted, 61) + " " + BinarySearch(sorted, 62));
        Console.WriteLine(Knapsack(new[] { 1, 3, 4, 5 }, new[] { 1, 4, 5, 7 }, 7));
        var g = new Dictionary<int, List<int>>
        {
            [1] = new() { 2, 3 }, [2] = new() { 4 }, [3] = new() { 4, 5 }, [4] = new() { 6 }, [5] = new() { 6 }, [6] = new(),
        };
        foreach (var (node, d) in Bfs(g, 1)) Console.Write($"{node}:{d} ");
        Console.WriteLine();
        var memo = new Dictionary<int, long>();
        long Fib(int n) => n < 2 ? n : memo.TryGetValue(n, out var m) ? m : memo[n] = Fib(n - 1) + Fib(n - 2);
        Console.WriteLine(Fib(80));
    }
}
