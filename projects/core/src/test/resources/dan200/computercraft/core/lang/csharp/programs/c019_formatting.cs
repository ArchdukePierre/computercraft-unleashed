using System;

class Program
{
    static void Main()
    {
        double d = 1234.5678;
        Console.WriteLine(d.ToString("F2"));
        Console.WriteLine(d.ToString("N1"));
        Console.WriteLine(d.ToString("E3"));
        Console.WriteLine(d.ToString("0.00"));
        Console.WriteLine(d.ToString("#,##0.0"));
        Console.WriteLine(0.256.ToString("P1"));
        Console.WriteLine(42.ToString("D5") + " " + 255.ToString("X") + " " + 255.ToString("x4"));
        Console.WriteLine(string.Format("{0,8:F3}|{1,-6}|{2:000}", Math.PI, "ab", 7));
        Console.WriteLine($"{d:C}");
        Console.WriteLine(1.0 / 3);
        Console.WriteLine(2.0 / 3 * 3);
        Console.WriteLine(0.1 + 0.2);
        Console.WriteLine(1e20);
        Console.WriteLine(1.5e-7);
        Console.WriteLine(123456789012.0);
        Console.WriteLine((float)1 / 3);
        Console.WriteLine(100.0);
        Console.WriteLine(-1.5);
        Console.WriteLine(double.NaN);
        Console.WriteLine(5m / 3);
        Console.WriteLine(1.10m + 2.205m);
        Console.WriteLine(Math.Round(2.5) + " " + Math.Round(3.5) + " " + Math.Round(2.567, 2));
        Console.WriteLine(Math.Round(2.5, MidpointRounding.AwayFromZero));
        Console.WriteLine(int.MaxValue + " " + long.MinValue + " " + uint.MaxValue);
        Console.WriteLine(7 / 2 + " " + -7 / 2 + " " + -7 % 3 + " " + 7.0 / 2);
    }
}
