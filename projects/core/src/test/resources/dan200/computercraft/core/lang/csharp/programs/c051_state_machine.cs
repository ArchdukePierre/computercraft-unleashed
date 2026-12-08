using System;
using System.Collections.Generic;

enum State { Idle, Running, Paused, Stopped }
enum Command { Start, Pause, Resume, Stop }

class Machine
{
    public State Current { get; private set; } = State.Idle;
    private static readonly Dictionary<(State, Command), State> Transitions = new()
    {
        [(State.Idle, Command.Start)] = State.Running,
        [(State.Running, Command.Pause)] = State.Paused,
        [(State.Paused, Command.Resume)] = State.Running,
        [(State.Running, Command.Stop)] = State.Stopped,
        [(State.Paused, Command.Stop)] = State.Stopped,
    };

    public bool Apply(Command c)
    {
        if (Transitions.TryGetValue((Current, c), out var next))
        {
            Console.WriteLine($"{Current} --{c}--> {next}");
            Current = next;
            return true;
        }
        Console.WriteLine($"{Current}: cannot {c}");
        return false;
    }
}

class Program
{
    static void Main()
    {
        var m = new Machine();
        foreach (var c in new[] { Command.Pause, Command.Start, Command.Pause, Command.Resume, Command.Stop, Command.Start })
            m.Apply(c);
        Console.WriteLine(m.Current);
    }
}
