using System;
using System.Collections.Generic;

var names = new List<string> { "Ada", "Grace", "Linus" };
foreach (var n in names)
{
    Console.WriteLine($"Hello, {n}! ({n.Length})");
}
int Square(int x) => x * x;
Console.WriteLine(Square(12));
Console.WriteLine(args.Length);
