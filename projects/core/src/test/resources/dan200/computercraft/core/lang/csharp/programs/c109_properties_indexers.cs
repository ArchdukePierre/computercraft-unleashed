using System;
using System.Collections.Generic;

class Temperature
{
    private double celsius;
    public double Celsius
    {
        get => celsius;
        set
        {
            if (value < -273.15) throw new ArgumentOutOfRangeException(nameof(value), "below absolute zero");
            celsius = value;
        }
    }
    public double Fahrenheit
    {
        get => celsius * 9 / 5 + 32;
        set => Celsius = (value - 32) * 5 / 9;
    }
    public static int Instances { get; private set; }
    public Temperature() => Instances++;
}

class Grid
{
    private readonly int[,] cells;
    public Grid(int w, int h) { cells = new int[w, h]; Width = w; Height = h; }
    public int Width { get; }
    public int Height { get; }
    public int this[int x, int y]
    {
        get => x >= 0 && x < Width && y >= 0 && y < Height ? cells[x, y] : -1;
        set { if (x >= 0 && x < Width && y >= 0 && y < Height) cells[x, y] = value; }
    }
    public string this[string name] => name + "@" + Width + "x" + Height;
}

class Config
{
    public string Name { get; set; } = "default";
    public int Retries { get; init; } = 3;
    public List<string> Tags { get; } = new();
    public required string Owner { get; set; }
}

class Program
{
    static void Main()
    {
        var t = new Temperature { Celsius = 25 };
        Console.WriteLine(t.Celsius + " " + t.Fahrenheit);
        t.Fahrenheit = 212;
        Console.WriteLine(t.Celsius);
        t.Celsius += 10;
        t.Fahrenheit++;
        Console.WriteLine($"{t.Celsius:F3} {Temperature.Instances}");
        try { t.Celsius = -300; }
        catch (ArgumentOutOfRangeException e) { Console.WriteLine(e.ParamName + " " + e.Message); }
        var g = new Grid(3, 2);
        g[1, 1] = 5;
        g[2, 0] += 7;
        g[9, 9] = 1;
        Console.WriteLine(g[1, 1] + " " + g[2, 0] + " " + g[9, 9] + " " + g["grid"]);
        var c = new Config { Owner = "me", Name = "svc" };
        c.Tags.Add("a");
        c.Tags.Add("b");
        Console.WriteLine(c.Name + " " + c.Retries + " " + c.Owner + " " + string.Join(",", c.Tags));
        var c2 = new Config { Owner = "you", Retries = 9 };
        Console.WriteLine(c2.Name + " " + c2.Retries);
        var list = new List<int> { 1, 2, 3 };
        list[1] *= 10;
        list[^1] = 42;
        Console.WriteLine(string.Join(",", list) + " " + list.Count + " " + list.Capacity / list.Capacity);
    }
}
