using System;
using System.Collections.Generic;

interface IStack<T>
{
    void Push(T item);
    T Pop();
    bool IsEmpty { get; }
    int Count { get; }
}

class ArrayStack<T> : IStack<T>
{
    private T[] items = new T[2];
    private int n;
    public void Push(T item)
    {
        if (n == items.Length) Array.Resize(ref items, n * 2);
        items[n++] = item;
    }
    public T Pop()
    {
        if (n == 0) throw new InvalidOperationException("empty");
        var x = items[--n];
        items[n] = default!;
        return x;
    }
    public bool IsEmpty => n == 0;
    public int Count => n;
}

class Program
{
    static void Drain<T>(IStack<T> s)
    {
        while (!s.IsEmpty) Console.Write(s.Pop() + " ");
        Console.WriteLine();
    }

    static void Main()
    {
        IStack<int> s = new ArrayStack<int>();
        for (int i = 1; i <= 5; i++) s.Push(i * i);
        Console.WriteLine(s.Count);
        Drain(s);
        var names = new ArrayStack<string>();
        names.Push("x");
        names.Push("y");
        Drain(names);
        try { names.Pop(); }
        catch (InvalidOperationException e) { Console.WriteLine(e.Message); }
    }
}
