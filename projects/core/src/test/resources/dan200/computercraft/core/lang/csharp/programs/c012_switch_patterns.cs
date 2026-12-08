using System;

abstract record Shape;
record Circle(double R) : Shape;
record Square(double Side) : Shape;
record Tri(double A, double B, double C) : Shape;

class Program
{
    static string Classify(object o) => o switch
    {
        null => "null",
        int i when i < 0 => "negative int",
        int i => $"int {i}",
        string { Length: 0 } => "empty string",
        string s => $"string of {s.Length}",
        double d => $"double {d}",
        int[] { Length: > 2 } arr => $"big array {arr[0]}",
        _ => "something else",
    };

    static double Area(Shape s) => s switch
    {
        Circle(var r) => Math.PI * r * r,
        Square { Side: var x } => x * x,
        Tri(var a, var b, var c) => Heron(a, b, c),
        _ => throw new ArgumentException("unknown"),
    };

    static double Heron(double a, double b, double c)
    {
        double p = (a + b + c) / 2;
        return Math.Sqrt(p * (p - a) * (p - b) * (p - c));
    }

    static string Grade(int score) => score switch
    {
        >= 90 => "A",
        >= 80 and < 90 => "B",
        >= 70 => "C",
        < 0 or > 100 => "invalid",
        _ => "F",
    };

    static void Main()
    {
        object[] things = { 5, -3, "", "hello", 2.5, new[] { 9, 8, 7 }, new[] { 1 }, null, 'c' };
        foreach (var t in things) Console.WriteLine(Classify(t));
        Console.WriteLine(Area(new Circle(1)).ToString("F4"));
        Console.WriteLine(Area(new Square(3)));
        Console.WriteLine(Area(new Tri(3, 4, 5)));
        foreach (var s in new[] { 95, 85, 75, 50, -1, 101 }) Console.Write(Grade(s) + " ");
        Console.WriteLine();
        var point = (3, -2);
        var quadrant = point switch
        {
            (0, 0) => "origin",
            ( > 0, > 0) => "Q1",
            ( < 0, > 0) => "Q2",
            ( < 0, < 0) => "Q3",
            _ => "Q4",
        };
        Console.WriteLine(quadrant);
    }
}
