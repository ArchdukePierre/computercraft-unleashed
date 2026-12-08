using System;

class Program
{
    static int Divide(int a, int b) => a / b;

    static void Level(int n)
    {
        if (n == 0) throw new InvalidOperationException("deep failure");
        Level(n - 1);
    }

    static void Main()
    {
        Console.WriteLine("start");
        try { Level(2); }
        catch (InvalidOperationException e)
        {
            Console.WriteLine(e.Message);
            Console.WriteLine(e.StackTrace);
        }
        Console.WriteLine(Divide(10, 2));
        Console.WriteLine(Divide(1, 0));
        Console.WriteLine("never");
    }
}
