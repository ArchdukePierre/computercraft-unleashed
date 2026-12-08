using System;

interface ILogger
{
    void Log(string msg);
    void Info(string msg) => Log("INFO " + msg);
    void Warn(string msg) => Log("WARN " + msg);
    static string Stamp(int n) => $"[{n:D3}]";
}

class ConsoleLogger : ILogger
{
    private int count;
    public void Log(string msg) => Console.WriteLine(ILogger.Stamp(++count) + " " + msg);
}

class LoudLogger : ILogger
{
    public void Log(string msg) => Console.WriteLine(msg.ToUpper());
    public void Warn(string msg) => Log("!!! " + msg);
}

class Program
{
    static void Main()
    {
        ILogger a = new ConsoleLogger();
        a.Info("started");
        a.Warn("low disk");
        a.Log("plain");
        ILogger b = new LoudLogger();
        b.Info("hello");
        b.Warn("careful");
    }
}
