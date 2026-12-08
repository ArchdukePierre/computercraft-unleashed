using System;

class Program
{
    static string Shape(int[] xs) => xs switch
    {
        [] => "empty",
        [var a] => $"one {a}",
        [var a, var b] => $"two {a},{b}",
        [0, ..] => "starts with zero",
        [.., 9] => "ends with nine",
        [var first, .. var middle, var last] => $"first {first} last {last} middle {middle.Length}",
    };

    static void Main()
    {
        int[][] inputs = { new int[0], new[] { 5 }, new[] { 1, 2 }, new[] { 0, 1, 2 }, new[] { 3, 9 }, new[] { 4, 5, 6, 9 }, new[] { 1, 2, 3, 4, 5 } };
        foreach (var xs in inputs) Console.WriteLine(Shape(xs));
        string s = "hello";
        if (s is ['h', .., 'o']) Console.WriteLine("h...o");
        var nums = new[] { 1, 2, 3 };
        if (nums is [_, > 1, ..]) Console.WriteLine("second is big");
    }
}
