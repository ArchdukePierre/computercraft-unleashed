using System;
using System.Linq;

class Program
{
    static int Sum(params int[] xs) => xs.Sum();
    static string Greet(string name, string greeting = "Hello", int times = 1)
    {
        var s = "";
        for (int i = 0; i < times; i++) s += $"{greeting}, {name}! ";
        return s.TrimEnd();
    }
    static void Divide(int a, int b, out int q, out int r)
    {
        q = a / b;
        r = a % b;
    }
    static void Triple(ref int x) => x *= 3;
    static double Avg(in double a, in double b) => (a + b) / 2;

    static void Main()
    {
        Console.WriteLine(Sum());
        Console.WriteLine(Sum(1, 2, 3));
        Console.WriteLine(Sum(new[] { 4, 5 }));
        Console.WriteLine(Greet("Ann"));
        Console.WriteLine(Greet("Bob", "Hi"));
        Console.WriteLine(Greet("Cy", times: 2));
        Console.WriteLine(Greet(greeting: "Yo", name: "Di"));
        Divide(17, 5, out int q, out var r);
        Console.WriteLine($"{q} r {r}");
        int v = 7;
        Triple(ref v);
        Triple(ref v);
        Console.WriteLine(v);
        Console.WriteLine(Avg(1, 2));
        if (int.TryParse("123", out var parsed)) Console.WriteLine(parsed + 1);
        Console.WriteLine(int.TryParse("abc", out var bad) + " " + bad);
    }
}
