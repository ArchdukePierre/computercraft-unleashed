using System;
using System.Collections.Generic;

record Shape(string Kind)
{
    public virtual double Area => 0;
    public override string ToString() => $"{Kind} with area {Area:F1}";
}

record Circle(double R) : Shape("circle")
{
    public override double Area => Math.PI * R * R;
}

record Point(int X, int Y)
{
    public double Dist => Math.Sqrt(X * X + Y * Y);
    public Point Move(int dx, int dy) => this with { X = X + dx, Y = Y + dy };
}

readonly record struct Money(decimal Amount, string Currency)
{
    public static Money operator +(Money a, Money b) => a.Currency == b.Currency ? new(a.Amount + b.Amount, a.Currency) : throw new InvalidOperationException("currency mismatch");
}

class Program
{
    static void Main()
    {
        Shape s = new Circle(2);
        Console.WriteLine(s);
        Console.WriteLine(s is Circle { R: > 1 });
        var p = new Point(3, 4);
        Console.WriteLine(p + " " + p.Dist + " " + p.Move(1, 1));
        Console.WriteLine(p == new Point(3, 4) && p != p.Move(0, 1));
        var m = new Money(1.5m, "EUR") + new Money(2.25m, "EUR");
        Console.WriteLine(m);
        try { var bad = m + new Money(1, "USD"); }
        catch (InvalidOperationException e) { Console.WriteLine(e.Message); }
        var set = new HashSet<Point> { new(1, 1), new(1, 1), new(2, 2) };
        Console.WriteLine(set.Count);
        var dict = new Dictionary<Money, string> { [new(1, "X")] = "one" };
        Console.WriteLine(dict[new Money(1, "X")]);
    }
}
