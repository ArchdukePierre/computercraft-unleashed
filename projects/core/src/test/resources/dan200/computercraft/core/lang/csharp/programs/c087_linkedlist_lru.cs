using System;
using System.Collections.Generic;

class LruCache
{
    private readonly int capacity;
    private readonly Dictionary<int, LinkedListNode<(int Key, string Value)>> map = new();
    private readonly LinkedList<(int Key, string Value)> order = new();

    public LruCache(int capacity) => this.capacity = capacity;

    public string? Get(int key)
    {
        if (!map.TryGetValue(key, out var node)) return null;
        order.Remove(node);
        order.AddFirst(node.Value);
        map[key] = order.First!;
        return node.Value.Value;
    }

    public void Put(int key, string value)
    {
        if (map.TryGetValue(key, out var node)) order.Remove(node);
        else if (map.Count == capacity)
        {
            var last = order.Last!;
            map.Remove(last.Value.Key);
            order.RemoveLast();
        }
        order.AddFirst((key, value));
        map[key] = order.First!;
    }

    public override string ToString() => string.Join(" ", order);
}

class Program
{
    static void Main()
    {
        var c = new LruCache(3);
        c.Put(1, "one"); c.Put(2, "two"); c.Put(3, "three");
        Console.WriteLine(c);
        Console.WriteLine(c.Get(1) ?? "miss");
        c.Put(4, "four");
        Console.WriteLine(c);
        Console.WriteLine(c.Get(2) ?? "miss");
        c.Put(3, "THREE");
        Console.WriteLine(c);
    }
}
