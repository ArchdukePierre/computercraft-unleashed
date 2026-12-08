using System;
using System.Collections.Generic;

class Program
{
    static void Main()
    {
        var list = new List<int> { 5, 3, 9, 1 };
        list.Add(7);
        list.Insert(0, 10);
        list.Remove(9);
        list.RemoveAt(1);
        Console.WriteLine(string.Join(" ", list));
        list.Sort();
        Console.WriteLine(string.Join(" ", list));
        list.Reverse();
        Console.WriteLine(string.Join(" ", list) + " count=" + list.Count);
        Console.WriteLine(list.Contains(7) + " " + list.IndexOf(7) + " " + list.IndexOf(42));

        var dict = new Dictionary<string, int>();
        dict["b"] = 2;
        dict["a"] = 1;
        dict["c"] = 3;
        dict.Remove("a");
        dict["d"] = 4;
        dict["b"] = 20;
        foreach (var kv in dict) Console.WriteLine(kv.Key + "=" + kv.Value);
        Console.WriteLine(dict.ContainsKey("c") + " " + dict.TryGetValue("z", out var z) + " " + z);

        var set = new HashSet<string> { "x", "y" };
        Console.WriteLine(set.Add("x") + " " + set.Add("w") + " " + set.Count);

        var q = new Queue<int>();
        q.Enqueue(1); q.Enqueue(2); q.Enqueue(3);
        Console.WriteLine(q.Dequeue() + " " + q.Peek() + " " + q.Count);

        var st = new Stack<string>();
        st.Push("a"); st.Push("b"); st.Push("c");
        Console.WriteLine(st.Pop() + " " + st.Peek() + " " + string.Join("", st));

        var sorted = new SortedDictionary<string, int> { ["pear"] = 3, ["apple"] = 1, ["fig"] = 2 };
        foreach (var (k, v) in sorted) Console.Write($"{k}:{v} ");
        Console.WriteLine();
    }
}
