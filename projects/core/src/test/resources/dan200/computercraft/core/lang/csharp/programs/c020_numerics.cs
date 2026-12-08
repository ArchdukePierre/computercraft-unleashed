using System;

class Program
{
    static void Main()
    {
        int big = int.MaxValue;
        Console.WriteLine(big + 1);
        long l = long.MaxValue;
        Console.WriteLine(l + 1);
        Console.WriteLine(unchecked((int)3000000000L));
        try { Console.WriteLine(checked(big + 1)); }
        catch (OverflowException e) { Console.WriteLine(e.Message); }
        int i300 = 300, i200 = 200, i70k = 70000;
        Console.WriteLine((byte)i300 + " " + (sbyte)i200 + " " + (short)i70k);
        double d399 = 3.99, big19 = 1e19;
        Console.WriteLine((int)d399 + " " + (int)-d399 + " " + (long)big19);
        Console.WriteLine(1 << 35);
        Console.WriteLine(1L << 35);
        Console.WriteLine(-8 >> 1);
        Console.WriteLine(-8 >>> 28);
        Console.WriteLine(0xFF & 0x0F | 0x30 ^ 0x01);
        uint u = 4000000000;
        Console.WriteLine(u * 2);
        Console.WriteLine(u + u);
        ulong ul = ulong.MaxValue;
        Console.WriteLine(ul / 7);
        Console.WriteLine(long.MaxValue / 3 * 2);
        Console.WriteLine(1234567890123L * 1000);
        Console.WriteLine(-9223372036854775807L - 1);
        Console.WriteLine(Math.Abs(-5) + " " + Math.Max(3, 8) + " " + Math.Pow(2, 10) + " " + Math.Sqrt(2));
        Console.WriteLine(Math.Floor(-2.5) + " " + Math.Ceiling(-2.5) + " " + Math.Truncate(-2.5));
        Console.WriteLine(int.Parse("-42") + long.Parse("10000000000"));
        Console.WriteLine(double.Parse("3.25") * 2);
        Console.WriteLine(Convert.ToInt32("123") + Convert.ToInt32(2.5) + Convert.ToInt32(3.5));
        Console.WriteLine(Convert.ToString(255, 2) + " " + Convert.ToString(255, 16));
        Console.WriteLine(10 % 3 + " " + 10.5 % 3);
        decimal price = 19.99m;
        Console.WriteLine(price * 3);
        Console.WriteLine(price / 3);
        Console.WriteLine(Math.Round(price / 3, 2));
    }
}
