using System;
using System.Collections.Generic;

record Person(string Name, int Age);

record Employee(string Name, int Age, string Role) : Person(Name, Age);

record struct Coord(double X, double Y);

class Program
{
    static void Main()
    {
        var p = new Person("Ann", 30);
        var q = new Person("Ann", 30);
        Console.WriteLine(p);
        Console.WriteLine(p == q);
        Console.WriteLine(ReferenceEquals(p, q));
        var older = p with { Age = 31 };
        Console.WriteLine(older);
        Console.WriteLine(p == older);
        var e = new Employee("Bob", 40, "Dev");
        Console.WriteLine(e);
        var (name, age) = p;
        Console.WriteLine($"{name} {age}");
        var c = new Coord(1.5, -2);
        Console.WriteLine(c);
        var set = new HashSet<Person> { p, q, older };
        Console.WriteLine(set.Count);
    }
}
