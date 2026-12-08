using System;
using System.Collections.Generic;

struct Vec
{
    public double X, Y;
    public Vec(double x, double y) { X = x; Y = y; }
    public double Length => Math.Sqrt(X * X + Y * Y);
    public static Vec operator +(Vec a, Vec b) => new Vec(a.X + b.X, a.Y + b.Y);
    public static Vec operator *(Vec a, double k) => new Vec(a.X * k, a.Y * k);
    public static bool operator ==(Vec a, Vec b) => a.X == b.X && a.Y == b.Y;
    public static bool operator !=(Vec a, Vec b) => !(a == b);
    public override bool Equals(object? o) => o is Vec v && v == this;
    public override int GetHashCode() => HashCode.Combine(X, Y);
    public override string ToString() => $"({X}, {Y})";
    public void Scale(double k) { X *= k; Y *= k; }
}

readonly struct Money
{
    public readonly decimal Amount;
    public readonly string Currency;
    public Money(decimal amount, string currency) { Amount = amount; Currency = currency; }
    public Money Add(Money o) => new Money(Amount + o.Amount, Currency);
    public override string ToString() => $"{Amount:F2} {Currency}";
}

class Program
{
    static void Bump(Vec v) { v.X += 100; }
    static void BumpRef(ref Vec v) { v.X += 100; }

    static void Main()
    {
        var a = new Vec(3, 4);
        var b = a;
        b.X = 10;
        Console.WriteLine(a + " " + b + " " + a.Length);
        Bump(a);
        Console.WriteLine(a);
        BumpRef(ref a);
        Console.WriteLine(a);
        var list = new List<Vec> { new Vec(1, 1), new Vec(2, 2) };
        var item = list[0];
        item.Scale(5);
        Console.WriteLine(list[0] + " " + item);
        Vec[] arr = { new Vec(1, 2), new Vec(3, 4) };
        arr[0].Scale(10);
        Console.WriteLine(arr[0] + " " + (arr[1] + arr[1] * 2) + " " + (arr[1] == new Vec(3, 4)) + " " + arr[1].Equals(new Vec(3, 4)));
        var set = new HashSet<Vec> { new Vec(1, 1), new Vec(1, 1), new Vec(2, 1) };
        Console.WriteLine(set.Count);
        Vec def = default;
        Console.WriteLine(def + " " + new Vec() + " " + def.Length);
        var m = new Money(10.5m, "EUR").Add(new Money(2.25m, "EUR"));
        Console.WriteLine(m);
        (int, string) t1 = (1, "a");
        var t2 = t1;
        t2.Item1 = 99;
        Console.WriteLine(t1 + " " + t2 + " " + (t1 == (1, "a")));
        var dict = new Dictionary<string, Vec> { ["p"] = new Vec(0, 0) };
        var p = dict["p"];
        p.X = 5;
        Console.WriteLine(dict["p"] + " " + p);
    }
}
