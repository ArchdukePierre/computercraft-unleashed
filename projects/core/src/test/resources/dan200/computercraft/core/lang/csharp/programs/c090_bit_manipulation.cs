using System;

class Program
{
    static int PopCount(uint x)
    {
        int c = 0;
        while (x != 0) { x &= x - 1; c++; }
        return c;
    }

    static string Bin(int x, int width) => Convert.ToString(x, 2).PadLeft(width, '0');

    static void Main()
    {
        Console.WriteLine(PopCount(0b1011_0110) + " " + PopCount(uint.MaxValue));
        int flags = 0;
        flags |= 1 << 3;
        flags |= 1 << 0;
        Console.WriteLine(Bin(flags, 8) + " " + ((flags & (1 << 3)) != 0) + " " + ((flags >> 1) & 1));
        flags ^= 0xFF;
        Console.WriteLine(Bin(flags, 8));
        int neg = -1;
        Console.WriteLine((neg >>> 28) + " " + (neg >> 28) + " " + (neg << 4));
        int maxInt = 0x7FFFFFFF;
        Console.WriteLine(maxInt + 1 + " " + (~0) + " " + (5 & -5) + " " + (12 ^ 10));
        long big = 1L << 40;
        Console.WriteLine(big + " " + (big >> 38) + " " + (big | 3));
        uint r = 0x12345678;
        uint rot = (r << 8) | (r >> 24);
        Console.WriteLine(rot.ToString("X8"));
        Console.WriteLine(int.IsPow2(64) + " " + int.IsPow2(65) + " " + int.PopCount(255));
    }
}
