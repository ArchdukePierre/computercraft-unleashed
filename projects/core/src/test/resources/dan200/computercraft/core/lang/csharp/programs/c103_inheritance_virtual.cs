using System;
using System.Collections.Generic;

abstract class Shape
{
    private static int created;
    public int Id { get; }
    protected Shape() { Id = ++created; }
    public abstract double Area();
    public virtual string Name => GetType().Name;
    public override string ToString() => $"{Name}#{Id} area={Area():F2}";
    public static int Created => created;
}

class Rect : Shape
{
    public double W { get; }
    public double H { get; }
    public Rect(double w, double h) { W = w; H = h; }
    public override double Area() => W * H;
}

sealed class Square : Rect
{
    public Square(double s) : base(s, s) { }
    public override string Name => "Square(" + W + ")";
}

class Circle : Shape
{
    public double R { get; init; }
    public override double Area() => Math.PI * R * R;
    public new string ToString() => "hidden";
}

class Program
{
    static string Describe(Shape s) => s switch
    {
        Square sq => "square " + sq.W,
        Rect { W: var w, H: var h } when w > h => "wide rect",
        Rect => "rect",
        Circle { R: > 1 } c => "big circle " + c.R,
        _ => "other",
    };

    static void Main()
    {
        var shapes = new List<Shape> { new Rect(4, 2), new Square(3), new Circle { R = 2 }, new Circle { R = 0.5 }, new Rect(1, 5) };
        foreach (var s in shapes) Console.WriteLine(s + " | " + Describe(s));
        Console.WriteLine(Shape.Created);
        Shape first = shapes[0];
        Console.WriteLine((first is Rect) + " " + (first is Square) + " " + (first as Square == null) + " " + first.GetType().Name + " " + typeof(Square).BaseType!.Name);
        var c = (Circle)shapes[2];
        Console.WriteLine(c.ToString() + " " + ((Shape)c).ToString());
        shapes.Sort((x, y) => x.Area().CompareTo(y.Area()));
        Console.WriteLine(string.Join(", ", shapes.ConvertAll(s => s.Id.ToString())));
        object o = shapes[0];
        try
        {
            var r = (Rect)o;
            Console.WriteLine("cast ok " + r.W);
        }
        catch (InvalidCastException e)
        {
            Console.WriteLine(e.GetType().Name);
        }
    }
}
