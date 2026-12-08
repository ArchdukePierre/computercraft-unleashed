using System;
using System.Collections.Generic;

class TemperatureChangedEventArgs : EventArgs
{
    public double Old { get; }
    public double New { get; }
    public TemperatureChangedEventArgs(double o, double n) { Old = o; New = n; }
}

class Thermostat
{
    private double temp;
    public event EventHandler<TemperatureChangedEventArgs>? Changed;
    public event Action<string>? Alarm;

    public double Temperature
    {
        get => temp;
        set
        {
            if (value == temp) return;
            var old = temp;
            temp = value;
            Changed?.Invoke(this, new TemperatureChangedEventArgs(old, value));
            if (value > 30) Alarm?.Invoke($"too hot: {value}");
        }
    }
}

class Logger
{
    public readonly List<string> Lines = new();
    public void OnChanged(object? sender, TemperatureChangedEventArgs e) => Lines.Add($"{e.Old}->{e.New}");
}

class Program
{
    static void Main()
    {
        var t = new Thermostat();
        var log = new Logger();
        t.Changed += log.OnChanged;
        int count = 0;
        EventHandler<TemperatureChangedEventArgs> counter = (s, e) => count++;
        t.Changed += counter;
        t.Alarm += msg => Console.WriteLine("ALARM " + msg);
        foreach (var v in new[] { 20.5, 20.5, 25, 31, 35.5, 18 }) t.Temperature = v;
        Console.WriteLine(string.Join(" ", log.Lines) + " count=" + count);
        t.Changed -= counter;
        t.Temperature = 40;
        Console.WriteLine("count=" + count + " lines=" + log.Lines.Count);
        Action chain = () => Console.Write("a");
        chain += () => Console.Write("b");
        chain += () => Console.Write("c");
        chain();
        Console.WriteLine();
        chain -= () => Console.Write("b");
        chain();
        Console.WriteLine(" " + chain.GetInvocationList().Length);
        Func<int, int> f = x => x + 1;
        f += x => x * 10;
        Console.WriteLine(f(5));
    }
}
