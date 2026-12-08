using System;

abstract class Shape
{
    public string Name { get; }
    protected Shape(string name) { Name = name; }
    public abstract double Area();
    public virtual string Describe() => $"{Name} with area {Area():F2}";
    public override string ToString() => $"Shape({Name})";
}

class Circle : Shape
{
    private readonly double r;
    public Circle(double r) : base("circle") { this.r = r; }
    public override double Area() => Math.PI * r * r;
}

class Rect : Shape
{
    public double W { get; set; }
    public double H { get; set; }
    public Rect(double w, double h) : base("rect") { W = w; H = h; }
    public override double Area() => W * H;
    public override string Describe() => base.Describe() + " [" + W + "x" + H + "]";
}

class Program
{
    static void Main()
    {
        Shape[] shapes = { new Circle(1.5), new Rect(2, 3.5), new Circle(0.5) };
        double total = 0;
        foreach (var s in shapes)
        {
            Console.WriteLine(s.Describe());
            total += s.Area();
        }
        Console.WriteLine($"Total: {total:F3}");
        Console.WriteLine(shapes[1]);
        var r = (Rect)shapes[1];
        r.W = 10;
        Console.WriteLine(r.Area());
        Console.WriteLine(shapes[0] is Circle);
        Console.WriteLine(shapes[0] is Rect);
    }
}
