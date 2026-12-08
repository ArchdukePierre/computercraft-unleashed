using System;

struct Point
{
    public int X;
    public int Y;
    public Point(int x, int y) { X = x; Y = y; }
    public readonly double Length => Math.Sqrt(X * X + Y * Y);
    public void Move(int dx, int dy) { X += dx; Y += dy; }
    public override string ToString() => $"({X}, {Y})";
}

class Program
{
    static void Bump(Point p) { p.X += 100; }
    static void BumpRef(ref Point p) { p.X += 100; }

    static void Main()
    {
        var a = new Point(3, 4);
        var b = a;
        b.Move(1, 1);
        Console.WriteLine(a);
        Console.WriteLine(b);
        Console.WriteLine(a.Length);
        Bump(a);
        Console.WriteLine(a);
        BumpRef(ref a);
        Console.WriteLine(a);
        var arr = new Point[3];
        arr[1].X = 7;
        Console.WriteLine(arr[0] + " " + arr[1]);
        Point c = default;
        Console.WriteLine(c);
        Console.WriteLine(a.Equals(new Point(103, 4)));
        Console.WriteLine(a.Equals(b));
    }
}
