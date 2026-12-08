using System;
using System.Linq;

class Program
{
    static void Main()
    {
        Console.WriteLine(Math.Clamp(15, 0, 10) + " " + Math.Clamp(-0.5, 0.0, 1.0) + " " + Math.Sign(-3.2) + " " + Math.Sign(0));
        Console.WriteLine(Math.Log10(1000) + " " + Math.Log2(1024) + " " + Math.Log(Math.E) + " " + Math.Exp(0));
        Console.WriteLine(Math.Sin(0) + " " + Math.Cos(0) + " " + Math.Round(Math.Atan2(1, 1) * 4, 10));
        Console.WriteLine(Math.Min(int.MinValue, -1) + " " + Math.Max(1.5, double.NaN) + " " + Math.Abs(int.MinValue + 1));
        Console.WriteLine(Math.Truncate(9.99) + " " + Math.Ceiling(9.01) + " " + Math.Floor(-9.01) + " " + Math.Round(-9.5));
        Console.WriteLine(int.MaxValue.ToString().Length + " " + float.MaxValue);
        Console.WriteLine(Convert.ToInt32("FF", 16) + " " + Convert.ToString(-1, 2).Length + " " + Convert.ToBoolean("TRUE"));
        Console.WriteLine(string.Join(",", Enumerable.Range(1, 5).Select(i => i * i).Reverse()));
        Console.WriteLine(Enumerable.Range(1, 10).Aggregate(1L, (acc, x) => acc * x));
        Console.WriteLine(double.IsNaN(0.0 / 0) + " " + double.IsInfinity(1 / 0.0) + " " + (0.1 * 3 == 0.3));
        Console.WriteLine(BitConverter.DoubleToInt64Bits(1.0) + " " + BitConverter.Int64BitsToDouble(4611686018427387904L));
    }
}
