using System;
using System.Collections.Generic;

class Matrix
{
    private readonly double[,] data;
    public int Rows { get; }
    public int Cols { get; }

    public Matrix(int rows, int cols)
    {
        Rows = rows;
        Cols = cols;
        data = new double[rows, cols];
    }

    public double this[int r, int c]
    {
        get => data[r, c];
        set => data[r, c] = value;
    }

    public static Matrix operator *(Matrix a, Matrix b)
    {
        var m = new Matrix(a.Rows, b.Cols);
        for (int i = 0; i < a.Rows; i++)
            for (int j = 0; j < b.Cols; j++)
            {
                double s = 0;
                for (int k = 0; k < a.Cols; k++) s += a[i, k] * b[k, j];
                m[i, j] = s;
            }
        return m;
    }

    public override string ToString()
    {
        var lines = new List<string>();
        for (int i = 0; i < Rows; i++)
        {
            var row = new List<string>();
            for (int j = 0; j < Cols; j++) row.Add(data[i, j].ToString("F1"));
            lines.Add(string.Join(" ", row));
        }
        return string.Join("\n", lines);
    }
}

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
}

class Program
{
    static void Main()
    {
        var a = new Matrix(2, 2);
        a[0, 0] = 1; a[0, 1] = 2; a[1, 0] = 3; a[1, 1] = 4;
        var b = new Matrix(2, 1);
        b[0, 0] = 5; b[1, 0] = 6;
        Console.WriteLine(a * b);
        var t = new Temperature { Celsius = 100 };
        Console.WriteLine(t.Fahrenheit);
        t.Fahrenheit = 32;
        Console.WriteLine(t.Celsius);
        try { t.Celsius = -300; }
        catch (ArgumentOutOfRangeException e) { Console.WriteLine(e.Message); }
    }
}
