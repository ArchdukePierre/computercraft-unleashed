using System;

class InsufficientFunds : Exception
{
    public decimal Needed { get; }
    public InsufficientFunds(decimal needed) : base($"Need {needed} more") { Needed = needed; }
}

class Program
{
    static void Withdraw(decimal balance, decimal amount)
    {
        if (amount > balance) throw new InsufficientFunds(amount - balance);
        Console.WriteLine("ok " + (balance - amount));
    }

    static int Parse(string s)
    {
        try
        {
            return int.Parse(s);
        }
        catch (FormatException e)
        {
            Console.WriteLine("bad: " + e.Message);
            return -1;
        }
        finally
        {
            Console.WriteLine("parsed " + s);
        }
    }

    static void Main()
    {
        Withdraw(100m, 30m);
        try { Withdraw(10m, 25.5m); }
        catch (InsufficientFunds e) { Console.WriteLine(e.Message + " / " + e.Needed); }
        Console.WriteLine(Parse("12"));
        Console.WriteLine(Parse("x2"));
        try
        {
            int[] a = new int[2];
            a[5] = 1;
        }
        catch (IndexOutOfRangeException e) { Console.WriteLine(e.GetType().Name + ": " + e.Message); }
        try
        {
            object o = "text";
            int n = (int)o;
        }
        catch (InvalidCastException e) { Console.WriteLine(e.Message); }
        try { throw new InvalidOperationException("nope"); }
        catch (Exception e) when (e.Message == "nope") { Console.WriteLine("filtered " + e.Message); }
        try
        {
            try { throw new ArgumentException("inner"); }
            catch (ArgumentException e) { throw new Exception("outer", e); }
        }
        catch (Exception e) { Console.WriteLine(e.Message + " <- " + e.InnerException?.Message); }
        string s = null;
        try { Console.WriteLine(s.Length); }
        catch (NullReferenceException e) { Console.WriteLine(e.Message); }
        int zero = 0;
        try { Console.WriteLine(10 / zero); }
        catch (DivideByZeroException e) { Console.WriteLine(e.Message); }
    }
}
