using System;
using System.Linq;

enum Planet : long { Mercury = 1, Venus = 2, Earth = 3, Mars = 4 }
enum Level { Low = 10, Medium = 20, High = 30 }

[Flags]
enum Style { None = 0, Bold = 1, Italic = 2, Underline = 4, Strike = 8 }

class Program
{
    static void Main()
    {
        foreach (Level l in Enum.GetValues(typeof(Level))) Console.Write($"{l}={(int)l} ");
        Console.WriteLine();
        Console.WriteLine(string.Join(",", Enum.GetNames<Planet>()));
        var s = Style.Bold | Style.Underline;
        Console.WriteLine(s + " " + (int)s + " " + s.HasFlag(Style.Italic));
        s |= Style.Italic;
        s &= ~Style.Bold;
        Console.WriteLine(s);
        Console.WriteLine((Style)15 + " " + (Style)16);
        Console.WriteLine(Enum.IsDefined(typeof(Level), 20) + " " + Enum.IsDefined(typeof(Level), 25));
        var parsed = Enum.Parse<Style>("Bold, Strike");
        Console.WriteLine(parsed + " " + (int)parsed);
        Console.WriteLine(Level.High > Level.Low);
        Console.WriteLine(Enum.GetValues<Level>().Max() + " " + Planet.Earth.ToString("D") + " " + Level.Medium.ToString("X"));
        Level unknown = (Level)99;
        Console.WriteLine(unknown + " " + unknown.ToString());
    }
}
