using System;
using System.Collections.Generic;

class Program
{
    static string Describe(object o) => o.GetType().Name + ":" + o;

    static void Main()
    {
        object[] values = { 1, 2L, 3.5, 4.5f, 'x', true, "s", 5m, (byte)6, (short)7, 8u, 9ul };
        foreach (var v in values) Console.Write(Describe(v) + " ");
        Console.WriteLine();
        object o = 42;
        int back = (int)o;
        long widened = back;
        Console.WriteLine(back + widened + " " + (o is int) + " " + (o is long) + " " + o.Equals(42) + " " + o.Equals(42L));
        var list = new List<object> { 1, "two", 3.0 };
        double sum = 0;
        foreach (var item in list) if (item is int i) sum += i; else if (item is double d) sum += d;
        Console.WriteLine(sum);
        IComparable c = 5;
        Console.WriteLine(c.CompareTo(3) + " " + ((IComparable)"b").CompareTo("a"));
        Console.WriteLine(Convert.ToDouble(o) + Convert.ToInt32("17") + " " + Convert.ToInt32(3.6) + " " + (int)3.6);
        object n = null!;
        Console.WriteLine(n == null ? "null object" : "set");
    }
}
