using System;
using System.Linq;

class Program
{
    static void Main()
    {
        int[] a = { 3, 1, 4, 1, 5, 9, 2, 6 };
        Console.WriteLine(a.Length + " " + a.Max() + " " + a[^1] + " " + a[^2]);
        Console.WriteLine(string.Join(",", a[2..5]));
        Console.WriteLine(string.Join(",", a[..3]) + " | " + string.Join(",", a[5..]));
        int[,] grid = new int[3, 4];
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 4; j++) grid[i, j] = i * j;
        Console.WriteLine(grid.GetLength(0) + "x" + grid.GetLength(1) + " " + grid[2, 3] + " " + grid.Length);
        int[][] jag = new int[3][];
        for (int i = 0; i < 3; i++)
        {
            jag[i] = new int[i + 1];
            for (int j = 0; j <= i; j++) jag[i][j] = i + j;
        }
        foreach (var row in jag) Console.WriteLine(string.Join(" ", row));
        var copy = (int[])a.Clone();
        copy[0] = 100;
        Console.WriteLine(a[0] + " " + copy[0]);
        Array.Resize(ref copy, 3);
        Console.WriteLine(string.Join(",", copy));
        var filled = new string[3];
        Array.Fill(filled, "x");
        Console.WriteLine(string.Join("", filled) + " " + (filled[0] == "x"));
        char[] cs = "hello".ToCharArray();
        Array.Reverse(cs);
        Console.WriteLine(new string(cs));
        var b = new bool[2];
        Console.WriteLine(b[0] + " " + (new double[1])[0] + " " + ((new string[1])[0] == null));
        int[,] lit = { { 1, 2 }, { 3, 4 } };
        Console.WriteLine(lit[1, 0] + lit[0, 1]);
        Console.WriteLine(Array.Exists(a, x => x > 8) + " " + Array.Find(a, x => x > 4) + " " + Array.FindIndex(a, x => x == 1));
        try { Console.WriteLine(a[8]); }
        catch (IndexOutOfRangeException e) { Console.WriteLine(e.Message); }
    }
}
