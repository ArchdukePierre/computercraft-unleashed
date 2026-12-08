using System;
using System.Collections.Generic;

class Tree<T> where T : IComparable<T>
{
    private class Node
    {
        public T Value;
        public Node? Left, Right;
        public Node(T v) { Value = v; }
    }

    private Node? root;
    public int Count { get; private set; }

    public void Add(T value)
    {
        root = Insert(root, value);
    }

    private Node Insert(Node? n, T v)
    {
        if (n == null) { Count++; return new Node(v); }
        int c = v.CompareTo(n.Value);
        if (c < 0) n.Left = Insert(n.Left, v);
        else if (c > 0) n.Right = Insert(n.Right, v);
        return n;
    }

    public IEnumerable<T> InOrder() => Walk(root);

    private IEnumerable<T> Walk(Node? n)
    {
        if (n == null) yield break;
        foreach (var x in Walk(n.Left)) yield return x;
        yield return n.Value;
        foreach (var x in Walk(n.Right)) yield return x;
    }

    public int Height() => H(root);
    private static int H(Node? n) => n == null ? 0 : 1 + Math.Max(H(n.Left), H(n.Right));
}

class Program
{
    static void Main()
    {
        var t = new Tree<int>();
        foreach (var x in new[] { 50, 30, 70, 20, 40, 60, 80, 30, 65 }) t.Add(x);
        Console.WriteLine(string.Join(" ", t.InOrder()) + " count=" + t.Count + " height=" + t.Height());
        var s = new Tree<string>();
        foreach (var w in "kiwi apple mango banana cherry apple".Split(' ')) s.Add(w);
        Console.WriteLine(string.Join(",", s.InOrder()));
    }
}
