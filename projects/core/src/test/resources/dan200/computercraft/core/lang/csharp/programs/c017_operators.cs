using System;

struct Vec
{
    public double X, Y;
    public Vec(double x, double y) { X = x; Y = y; }
    public static Vec operator +(Vec a, Vec b) => new Vec(a.X + b.X, a.Y + b.Y);
    public static Vec operator -(Vec a) => new Vec(-a.X, -a.Y);
    public static Vec operator *(Vec a, double k) => new Vec(a.X * k, a.Y * k);
    public static bool operator ==(Vec a, Vec b) => a.X == b.X && a.Y == b.Y;
    public static bool operator !=(Vec a, Vec b) => !(a == b);
    public override bool Equals(object? o) => o is Vec v && v == this;
    public override int GetHashCode() => X.GetHashCode() ^ Y.GetHashCode();
    public override string ToString() => $"<{X}, {Y}>";
}

class Money
{
    public long Cents { get; }
    public Money(long cents) { Cents = cents; }
    public static implicit operator Money(long cents) => new Money(cents);
    public static explicit operator double(Money m) => m.Cents / 100.0;
    public static Money operator +(Money a, Money b) => new Money(a.Cents + b.Cents);
    public static bool operator >(Money a, Money b) => a.Cents > b.Cents;
    public static bool operator <(Money a, Money b) => a.Cents < b.Cents;
    public override string ToString() => $"${Cents / 100}.{Cents % 100:D2}";
}

class Program
{
    static void Main()
    {
        var a = new Vec(1, 2);
        var b = new Vec(0.5, -1);
        Console.WriteLine(a + b);
        Console.WriteLine(-a);
        Console.WriteLine(a * 3);
        Console.WriteLine(a == new Vec(1, 2));
        Console.WriteLine(a != b);
        var v = a;
        v += b;
        Console.WriteLine(v);
        Money m = 1250;
        Money n = m + 99;
        Console.WriteLine(n);
        Console.WriteLine((double)n);
        Console.WriteLine(n > m);
    }
}
