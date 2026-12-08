using System;

class Node
{
    public int Value;
    public Node? Next;
    public Node(int v, Node? next = null) { Value = v; Next = next; }
}

class Program
{
    static int? Find(int[] xs, int target)
    {
        for (int i = 0; i < xs.Length; i++) if (xs[i] == target) return i;
        return null;
    }

    static void Main()
    {
        int? a = 5;
        int? b = null;
        Console.WriteLine(a.HasValue + " " + b.HasValue);
        Console.WriteLine(a + 1);
        Console.WriteLine(b + 1);
        Console.WriteLine((b + 1) == null);
        Console.WriteLine(b ?? -1);
        Console.WriteLine(a.GetValueOrDefault(9) + " " + b.GetValueOrDefault(9));
        Console.WriteLine(Find(new[] { 4, 5, 6 }, 6));
        Console.WriteLine(Find(new[] { 4, 5, 6 }, 7)?.ToString() ?? "missing");
        var list = new Node(1, new Node(2, new Node(3)));
        Console.WriteLine(list.Next?.Next?.Value);
        Console.WriteLine(list.Next?.Next?.Next?.Value == null);
        string? name = null;
        name ??= "default";
        Console.WriteLine(name);
        Console.WriteLine(a > 3);
        Console.WriteLine(b > 3);
        Console.WriteLine(b < 3);
        double? d = 2.5;
        Console.WriteLine(d * 2);
        try { int x = b.Value; }
        catch (InvalidOperationException e) { Console.WriteLine(e.Message); }
    }
}
