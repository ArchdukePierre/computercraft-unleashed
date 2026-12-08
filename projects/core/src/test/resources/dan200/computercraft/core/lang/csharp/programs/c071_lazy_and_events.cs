using System;

class Program
{
    static int computed;
    static readonly Lazy<int> Expensive = new(() => { computed++; return 42; });

    static event EventHandler? Ping;

    static void Main()
    {
        Console.WriteLine(Expensive.IsValueCreated);
        Console.WriteLine(Expensive.Value + Expensive.Value);
        Console.WriteLine(Expensive.IsValueCreated + " " + computed);
        Ping += (s, e) => Console.WriteLine("ping 1");
        Ping += (s, e) => Console.WriteLine("ping 2 " + (e == EventArgs.Empty));
        Ping?.Invoke(null, EventArgs.Empty);
        Ping = null;
        Ping?.Invoke(null, EventArgs.Empty);
        Console.WriteLine("done");
    }
}
