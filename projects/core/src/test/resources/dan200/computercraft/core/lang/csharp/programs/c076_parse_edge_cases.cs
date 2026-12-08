using System;
using System.Globalization;

class Program
{
    static void Try(string s)
    {
        Console.Write($"'{s}': ");
        Console.Write(int.TryParse(s, out var i) ? $"int {i}; " : "no int; ");
        Console.Write(double.TryParse(s, NumberStyles.Float, CultureInfo.InvariantCulture, out var d) ? $"double {d}; " : "no double; ");
        Console.WriteLine(long.TryParse(s, out var l) ? $"long {l}" : "no long");
    }

    static void Main()
    {
        foreach (var s in new[] { "42", " -7 ", "+3", "1.5", "1e3", "2147483648", "-2147483649", "abc", "", "0x10", "9223372036854775807", "NaN" })
            Try(s);
        Console.WriteLine(int.Parse("0042") + " " + double.Parse("-.5") + " " + decimal.Parse("  12.50 "));
        try { int.Parse("12 3"); } catch (FormatException e) { Console.WriteLine(e.Message); }
        try { byte.Parse("256"); } catch (OverflowException e) { Console.WriteLine(e.Message); }
        Console.WriteLine(bool.Parse(" true ") + " " + bool.TryParse("no", out var b) + " " + b);
        Console.WriteLine(char.Parse("x") + " " + int.Parse("7FFF", NumberStyles.HexNumber));
    }
}
