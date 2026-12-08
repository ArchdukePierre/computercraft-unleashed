using System;

class Counter
{
    public static int Instances;
    private static readonly string Prefix;
    public int Id { get; }

    static Counter()
    {
        Prefix = "C";
        Console.WriteLine("static init");
    }

    public Counter()
    {
        Instances++;
        Id = Instances;
    }

    public static string Describe() => $"{Prefix}:{Instances}";
    public override string ToString() => Prefix + Id;
}

static class MathUtil
{
    public const double Golden = 1.6180339887;
    public static int Gcd(int a, int b) => b == 0 ? a : Gcd(b, a % b);
    public static int Lcm(int a, int b) => a / Gcd(a, b) * b;
}

class Program
{
    static void Main()
    {
        Console.WriteLine("main");
        var a = new Counter();
        var b = new Counter();
        Console.WriteLine(a + " " + b + " " + Counter.Describe());
        Console.WriteLine(MathUtil.Gcd(84, 36) + " " + MathUtil.Lcm(4, 6) + " " + MathUtil.Golden);
    }
}
