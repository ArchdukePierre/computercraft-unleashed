using System;
using System.Collections;
using System.Collections.Generic;
using System.Linq;

class Range : IEnumerable<int>
{
    private readonly int start, end, step;
    public Range(int start, int end, int step = 1) { this.start = start; this.end = end; this.step = step; }
    public IEnumerator<int> GetEnumerator()
    {
        for (int i = start; i < end; i += step) yield return i;
    }
    IEnumerator IEnumerable.GetEnumerator() => GetEnumerator();
}

class Countdown : IEnumerator<int>
{
    private int current;
    private readonly int from;
    public Countdown(int from) { this.from = from; current = from + 1; }
    public int Current => current;
    object IEnumerator.Current => current;
    public bool MoveNext() => --current > 0;
    public void Reset() => current = from + 1;
    public void Dispose() { }
}

class Program
{
    static void Main()
    {
        foreach (var i in new Range(0, 10, 3)) Console.Write(i + " ");
        Console.WriteLine();
        Console.WriteLine(new Range(1, 6).Sum() + " " + new Range(1, 6).Where(x => x % 2 == 1).Count());
        var cd = new Countdown(3);
        while (cd.MoveNext()) Console.Write(cd.Current + " ");
        Console.WriteLine();
        var list = new Range(0, 5).Select(x => x * x).ToList();
        Console.WriteLine(string.Join(",", list));
    }
}
