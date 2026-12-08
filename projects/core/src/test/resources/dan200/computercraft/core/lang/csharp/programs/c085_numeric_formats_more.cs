using System;

class Program
{
    static void Main()
    {
        double[] values = { 0, 1, -1, 0.5, 1234567.891, 0.000123, 1e-8, 123456789012345.0 };
        foreach (var v in values)
            Console.WriteLine($"{v,18} | {v,14:F3} | {v,16:N1} | {v,12:E2} | {v,10:G4} | {v:0.##}");
        int[] ints = { 0, 7, -7, 255, 65535, int.MinValue };
        foreach (var i in ints) Console.WriteLine($"{i,12} {i,12:D6} {i,10:X} {i,14:N0} {i:+#;-#;0}");
        Console.WriteLine(1.0 / 7 + " " + 22.0 / 7 + " " + 100.0 / 3 + " " + 2.0 / 3 * 1e20);
        Console.WriteLine((1.0f / 7) + " " + (float)Math.PI + " " + 3.0e38f * 2);
        Console.WriteLine(12.5m.ToString("F0") + " " + 13.5m.ToString("F0") + " " + (-12.5m).ToString("N1") + " " + 1234.5678m.ToString("#,##0.00"));
    }
}
