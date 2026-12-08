using System;
using System.Collections.Generic;

class Program
{
    static void Main()
    {
        var ss = new SortedSet<int> { 5, 1, 9, 3, 7 };
        ss.Add(4);
        ss.Remove(9);
        Console.WriteLine(string.Join(",", ss) + " min=" + ss.Min + " max=" + ss.Max);
        Console.WriteLine(string.Join(",", ss.GetViewBetween(3, 6)));
        var ll = new LinkedList<string>();
        ll.AddLast("b");
        ll.AddFirst("a");
        ll.AddLast("d");
        ll.AddAfter(ll.Find("b")!, "c");
        Console.WriteLine(string.Join("->", ll) + " " + ll.Count + " " + ll.First!.Value + ll.Last!.Value);
        ll.RemoveFirst();
        ll.Remove("d");
        Console.WriteLine(string.Join("->", ll));
        var pq = new PriorityQueue<string, int>();
        pq.Enqueue("low", 5);
        pq.Enqueue("high", 1);
        pq.Enqueue("mid", 3);
        pq.Enqueue("also-high", 1);
        while (pq.Count > 0) Console.Write(pq.Dequeue() + " ");
        Console.WriteLine();
        var sl = new SortedList<string, int> { ["b"] = 2, ["a"] = 1, ["c"] = 3 };
        Console.WriteLine(sl.Keys[0] + sl.Values[2] + " " + sl.IndexOfKey("c"));
        var q = new Queue<int>(new[] { 1, 2, 3 });
        q.Enqueue(4);
        Console.WriteLine(string.Join(",", q.ToArray()) + " " + q.Contains(3));
        var st = new Stack<int>(new[] { 1, 2, 3 });
        Console.WriteLine(string.Join(",", st) + " " + st.Peek());
        Console.WriteLine(st.TryPop(out var top) + " " + top);
        var empty = new Stack<int>();
        Console.WriteLine(empty.TryPop(out var none) + " " + none);
    }
}
