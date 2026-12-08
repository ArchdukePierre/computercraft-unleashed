using System;

enum Color { Red, Green, Blue }

[Flags]
enum Perm { None = 0, Read = 1, Write = 2, Exec = 4, All = Read | Write | Exec }

class Program
{
    static void Main()
    {
        Color c = Color.Green;
        Console.WriteLine(c);
        Console.WriteLine((int)c);
        Console.WriteLine((Color)2);
        Console.WriteLine((Color)7);
        Perm p = Perm.Read | Perm.Exec;
        Console.WriteLine(p);
        Console.WriteLine(p.HasFlag(Perm.Read));
        Console.WriteLine(p.HasFlag(Perm.Write));
        Console.WriteLine(Perm.All);
        Console.WriteLine(Perm.None);
        foreach (var v in Enum.GetValues<Color>()) Console.Write(v + " ");
        Console.WriteLine();
        Console.WriteLine(Enum.Parse<Color>("Blue") == Color.Blue);
        Console.WriteLine(Enum.TryParse<Color>("Purple", out var bad) + " " + bad);
        switch (c)
        {
            case Color.Red: Console.WriteLine("red!"); break;
            case Color.Green: Console.WriteLine("green!"); break;
            default: Console.WriteLine("other"); break;
        }
        c++;
        Console.WriteLine(c);
    }
}
