using System;
using System.Collections.Generic;

class Rect
{
    public double W, H;
    public Rect(double w, double h) { W = w; H = h; }
    public void Deconstruct(out double w, out double h) { w = W; h = H; }
    public void Deconstruct(out double w, out double h, out double area) { w = W; h = H; area = W * H; }
}

struct Ym { public int Y, M; }

static class Ext
{
    public static void Deconstruct(this Ym d, out int y, out int m) { y = d.Y; m = d.M; }
}

class Program
{
    static void Main()
    {
        var r = new Rect(2, 3.5);
        var (w, h) = r;
        Console.WriteLine($"{w} x {h}");
        var (_, _, area) = r;
        Console.WriteLine(area);
        (double a, double b) = r;
        Console.WriteLine(a + b);
        var (year, month) = new Ym { Y = 2023, M = 7 };
        Console.WriteLine(year + "/" + month);
        var list = new List<Rect> { new(1, 1), new(2, 5) };
        foreach (var (rw, rh) in list) Console.Write(rw * rh + " ");
        Console.WriteLine();
        if (r is var (x, y) && x < y) Console.WriteLine("tall");
    }
}
