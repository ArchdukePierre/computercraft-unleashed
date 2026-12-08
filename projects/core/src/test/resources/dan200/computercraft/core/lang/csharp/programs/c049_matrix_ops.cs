using System;

class Program
{
    static int[,] Multiply(int[,] a, int[,] b)
    {
        int n = a.GetLength(0), m = b.GetLength(1), k = a.GetLength(1);
        var r = new int[n, m];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < m; j++)
                for (int x = 0; x < k; x++)
                    r[i, j] += a[i, x] * b[x, j];
        return r;
    }

    static int[,] Transpose(int[,] a)
    {
        var t = new int[a.GetLength(1), a.GetLength(0)];
        for (int i = 0; i < a.GetLength(0); i++)
            for (int j = 0; j < a.GetLength(1); j++)
                t[j, i] = a[i, j];
        return t;
    }

    static void Print(int[,] m)
    {
        for (int i = 0; i < m.GetLength(0); i++)
        {
            for (int j = 0; j < m.GetLength(1); j++) Console.Write($"{m[i, j],4}");
            Console.WriteLine();
        }
    }

    static void Main()
    {
        int[,] a = { { 1, 2, 3 }, { 4, 5, 6 } };
        int[,] b = { { 7, 8 }, { 9, 10 }, { 11, 12 } };
        Print(Multiply(a, b));
        Print(Transpose(a));
        var id = new int[3, 3];
        for (int i = 0; i < 3; i++) id[i, i] = 1;
        Print(Multiply(Transpose(a), new int[,] { { 1, 0, 0 }, { 0, 1, 0 } }));
        Console.WriteLine(id.Rank + " " + id.Length);
    }
}
