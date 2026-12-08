using System;

class Program
{
    static int Factorial(int n)
    {
        checked
        {
            int r = 1;
            for (int i = 2; i <= n; i++) r *= i;
            return r;
        }
    }

    static void Main()
    {
        for (int n = 10; n <= 14; n++)
        {
            try { Console.WriteLine($"{n}! = {Factorial(n)}"); }
            catch (OverflowException) { Console.WriteLine($"{n}! overflows int"); }
        }
        int big = int.MaxValue;
        int wrapped = unchecked(big * 2);
        Console.WriteLine(wrapped);
        long l = long.MaxValue;
        try { l = checked(l + 1); } catch (OverflowException e) { Console.WriteLine("long: " + e.Message); }
        byte b = 250;
        try { b = checked((byte)(b + 10)); } catch (OverflowException) { Console.WriteLine("byte overflow"); }
        b += 10;
        Console.WriteLine(b);
        short s = short.MinValue;
        s--;
        Console.WriteLine(s);
        uint u = 0;
        u--;
        Console.WriteLine(u);
        int minValue = int.MinValue;
        try { Console.WriteLine(checked(-minValue)); } catch (OverflowException) { Console.WriteLine("negate overflow"); }
        try { Console.WriteLine(Math.Abs(int.MinValue)); } catch (OverflowException e) { Console.WriteLine(e.Message); }
    }
}
