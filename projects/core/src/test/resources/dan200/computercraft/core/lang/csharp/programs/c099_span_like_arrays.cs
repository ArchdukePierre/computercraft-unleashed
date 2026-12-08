using System;
using System.Linq;

class Program
{
    static void Main()
    {
        int[] a = { 5, 3, 8, 1, 9, 2 };
        int[] slice = a[1..4];
        Console.WriteLine(string.Join(",", slice) + " " + a[^1] + " " + a[^2] + " " + string.Join(",", a[..2]) + " " + string.Join(",", a[4..]));
        Array.Reverse(a);
        Console.WriteLine(string.Join(",", a));
        Array.Sort(a);
        Console.WriteLine(string.Join(",", a) + " " + Array.BinarySearch(a, 8) + " " + Array.IndexOf(a, 3) + " " + Array.LastIndexOf(a, 42));
        var copy = new int[8];
        Array.Copy(a, 0, copy, 2, 4);
        Console.WriteLine(string.Join(",", copy));
        Array.Resize(ref copy, 3);
        Console.WriteLine(string.Join(",", copy) + " " + copy.Length);
        Array.Fill(copy, 7);
        Console.WriteLine(string.Join(",", copy) + " " + Array.Exists(a, x => x > 8) + " " + Array.Find(a, x => x > 4) + " " + Array.FindIndex(a, x => x > 4));
        int[,] grid = new int[3, 4];
        for (int r = 0; r < grid.GetLength(0); r++)
            for (int c = 0; c < grid.GetLength(1); c++)
                grid[r, c] = r * 10 + c;
        Console.WriteLine(grid.Length + " " + grid.Rank + " " + grid[2, 3] + " " + grid[1, 0]);
        int[][] jag = new int[3][];
        for (int i = 0; i < jag.Length; i++) jag[i] = Enumerable.Range(0, i + 1).ToArray();
        Console.WriteLine(string.Join(" | ", jag.Select(row => string.Join(",", row))));
        string[] names = { "delta", "alpha", "charlie", "bravo" };
        Array.Sort(names, (x, y) => y.CompareTo(x));
        Console.WriteLine(string.Join(" ", names) + " " + Array.TrueForAll(names, n => n.Length > 4));
        var cloned = (string[])names.Clone();
        cloned[0] = "zulu";
        Console.WriteLine(names[0] + " " + cloned[0] + " " + names.Contains("alpha") + " " + Array.Empty<int>().Length);
        char[] chars = "hello".ToCharArray();
        Array.Reverse(chars);
        Console.WriteLine(new string(chars) + " " + new string('*', 5) + " " + string.Concat(chars.OrderBy(c => c)));
    }
}
