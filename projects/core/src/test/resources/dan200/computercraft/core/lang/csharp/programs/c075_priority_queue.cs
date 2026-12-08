using System;
using System.Collections.Generic;

class Program
{
    static void Main()
    {
        var pq = new PriorityQueue<string, int>();
        var tasks = new (string, int)[] { ("write", 3), ("test", 1), ("deploy", 5), ("review", 2), ("plan", 1), ("fix", 2), ("ship", 5) };
        foreach (var (t, p) in tasks) pq.Enqueue(t, p);
        Console.WriteLine(pq.Count + " peek=" + pq.Peek());
        while (pq.TryDequeue(out var task, out var pri)) Console.Write($"{task}({pri}) ");
        Console.WriteLine();
        var maxHeap = new PriorityQueue<int, int>(Comparer<int>.Create((x, y) => y.CompareTo(x)));
        foreach (var x in new[] { 5, 1, 9, 3, 7 }) maxHeap.Enqueue(x, x);
        Console.Write("max-first:");
        while (maxHeap.Count > 0) Console.Write(" " + maxHeap.Dequeue());
        Console.WriteLine();
        var dist = new Dictionary<char, int> { ['A'] = 0 };
        var graph = new Dictionary<char, (char, int)[]>
        {
            ['A'] = new[] { ('B', 4), ('C', 1) }, ['B'] = new[] { ('D', 1) }, ['C'] = new[] { ('B', 2), ('D', 5) }, ['D'] = Array.Empty<(char, int)>(),
        };
        var q = new PriorityQueue<char, int>();
        q.Enqueue('A', 0);
        while (q.TryDequeue(out var u, out var du))
        {
            if (du > dist[u]) continue;
            foreach (var (v, w) in graph[u])
            {
                if (!dist.TryGetValue(v, out var dv) || du + w < dv)
                {
                    dist[v] = du + w;
                    q.Enqueue(v, du + w);
                }
            }
        }
        foreach (var kv in dist) Console.Write($"{kv.Key}={kv.Value} ");
        Console.WriteLine();
    }
}
