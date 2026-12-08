using System;
using System.Collections.Generic;
using System.Linq;

class Program
{
    static void Main()
    {
        var edges = new[] { ("a", "b"), ("a", "c"), ("b", "d"), ("c", "d"), ("d", "e"), ("x", "y") };
        var graph = new Dictionary<string, List<string>>();
        foreach (var (from, to) in edges)
        {
            if (!graph.ContainsKey(from)) graph[from] = new List<string>();
            if (!graph.ContainsKey(to)) graph[to] = new List<string>();
            graph[from].Add(to);
        }
        foreach (var (node, outs) in graph) Console.WriteLine($"{node} -> [{string.Join(",", outs)}]");
        var inDegree = graph.Keys.ToDictionary(k => k, k => 0);
        foreach (var outs in graph.Values) foreach (var t in outs) inDegree[t]++;
        var queue = new Queue<string>(inDegree.Where(kv => kv.Value == 0).Select(kv => kv.Key));
        var order = new List<string>();
        while (queue.Count > 0)
        {
            var n = queue.Dequeue();
            order.Add(n);
            foreach (var t in graph[n]) if (--inDegree[t] == 0) queue.Enqueue(t);
        }
        Console.WriteLine("topo: " + string.Join(" ", order));
    }
}
