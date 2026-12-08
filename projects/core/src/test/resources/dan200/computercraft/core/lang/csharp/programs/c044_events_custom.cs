using System;
using System.Collections.Generic;

class TickEventArgs : EventArgs
{
    public int Tick { get; }
    public TickEventArgs(int t) { Tick = t; }
}

class Clock
{
    public event EventHandler<TickEventArgs>? Ticked;
    public void Run(int n)
    {
        for (int i = 1; i <= n; i++) OnTick(i);
    }
    protected virtual void OnTick(int i) => Ticked?.Invoke(this, new TickEventArgs(i));
}

class Program
{
    static void Main()
    {
        var clock = new Clock();
        var seen = new List<int>();
        EventHandler<TickEventArgs> handler = (s, e) => seen.Add(e.Tick);
        clock.Ticked += handler;
        clock.Ticked += (s, e) => { if (e.Tick % 2 == 0) Console.WriteLine("even tick " + e.Tick); };
        clock.Run(4);
        clock.Ticked -= handler;
        clock.Run(2);
        Console.WriteLine(string.Join(",", seen));
    }
}
