using System;
using System.Globalization;

class Program
{
    static void Main()
    {
        int n = 42;
        double d = 3.14159;
        string s = "text";
        Console.WriteLine($"[{n,5}] [{n,-5}] [{n:D5}] [{n:X}] [{n:x8}] [{n:N0}] [{n * 1000:N0}]");
        Console.WriteLine($"[{d:F2}] [{d,10:F3}] [{d:E2}] [{d:G3}] [{d:P1}] [{d:0.000}] [{d:#.#}]");
        Console.WriteLine($"[{s,8}] [{s,-8}] [{s.ToUpper()}] [{{braces}}] [{(n > 40 ? "big" : "small")}]");
        Console.WriteLine($"{1234567.891:N2} {0.5:P0} {-12.5:C} {255:X4} {1e6:E} {123.456:F0}");
        var now = new DateTime(2024, 3, 9, 14, 5, 7);
        Console.WriteLine($"{now:yyyy-MM-dd} {now:HH:mm:ss} {now:dd/MM/yy} {now:MMM d} {now:dddd}");
        Console.WriteLine(string.Format("{0} + {0} = {1}", n, n * 2) + " " + string.Format("{0,6:F1}|{1,-4}|", d, "ab"));
        Console.WriteLine($"{n}{s}{d}" + " " + $@"C:\path\{s}" + " " + $"{n,3}{n,3}");
        object o = null!;
        Console.WriteLine($"[{o}] [{null}] [{true}] [{'c'}] [{1.0}] [{1.5f}] [{10m}] [{2.50m}]");
        Console.WriteLine($"{int.MaxValue} {long.MinValue} {double.MaxValue} {float.MinValue} {decimal.MaxValue}");
        Console.WriteLine($"{0.1 + 0.2} {1.0 / 3} {2.0 / 3:F10} {100.0} {1e-7} {123456789012.0} {1e15} {1e16}");
        Console.WriteLine(12.345.ToString("F1", CultureInfo.InvariantCulture) + " " + (-0.5).ToString("F0") + " " + 0.5.ToString("F0") + " " + 1.5.ToString("F0") + " " + 2.5.ToString("F0"));
        Console.WriteLine($"{Math.Round(2.5)} {Math.Round(3.5)} {Math.Round(-2.5)} {Math.Round(2.345, 2)} {Math.Round(2.5, MidpointRounding.AwayFromZero)}");
    }
}
