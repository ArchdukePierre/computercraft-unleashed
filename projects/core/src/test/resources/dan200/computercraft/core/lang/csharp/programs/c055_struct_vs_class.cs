using System;
using System.Collections.Generic;

struct SPoint { public int X; public SPoint(int x) { X = x; } }
class CPoint { public int X; public CPoint(int x) { X = x; } }

class Program
{
    static void Main()
    {
        var s1 = new SPoint(1);
        var s2 = s1;
        s2.X = 99;
        var c1 = new CPoint(1);
        var c2 = c1;
        c2.X = 99;
        Console.WriteLine($"{s1.X} {s2.X} {c1.X} {c2.X}");
        var list = new List<SPoint> { new SPoint(5) };
        var copy = list[0];
        copy.X = 6;
        Console.WriteLine(list[0].X + " " + copy.X);
        var arr = new SPoint[2];
        arr[0].X = 7;
        Console.WriteLine(arr[0].X + " " + arr[1].X);
        SPoint[] arr2 = (SPoint[])arr.Clone();
        arr2[0].X = 8;
        Console.WriteLine(arr[0].X + " " + arr2[0].X);
        var dict = new Dictionary<string, SPoint> { ["a"] = new SPoint(1) };
        var p = dict["a"];
        p.X = 2;
        Console.WriteLine(dict["a"].X);
        object boxed = s1;
        s1.X = 42;
        Console.WriteLine(((SPoint)boxed).X + " " + s1.X);
        Console.WriteLine(s1.Equals(new SPoint(42)) + " " + c1.Equals(new CPoint(99)));
    }
}
