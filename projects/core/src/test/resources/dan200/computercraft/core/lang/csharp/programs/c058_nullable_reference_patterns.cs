using System;
using System.Collections.Generic;

class Person
{
    public string Name { get; init; } = "";
    public Person? Manager { get; init; }
    public List<string>? Tags { get; init; }
}

class Program
{
    static string Describe(Person? p) => p switch
    {
        null => "nobody",
        { Manager: null } => $"{p.Name} (top)",
        { Manager.Name: var m, Tags.Count: > 1 } => $"{p.Name} reports to {m}, many tags",
        { Manager: { Name: var m } } => $"{p.Name} reports to {m}",
    };

    static void Main()
    {
        var boss = new Person { Name = "Eve" };
        var dev = new Person { Name = "Sam", Manager = boss, Tags = new() { "a", "b" } };
        var intern = new Person { Name = "Kit", Manager = dev };
        foreach (var p in new[] { boss, dev, intern, null }) Console.WriteLine(Describe(p));
        Console.WriteLine(intern.Manager?.Manager?.Name ?? "?");
        Console.WriteLine(intern.Tags?.Count ?? -1);
        string? maybe = Environment.NewLine.Length > 5 ? "x" : null;
        Console.WriteLine(maybe is null ? "null" : maybe);
        if (dev is { Name: "Sam", Tags: [var first, ..] }) Console.WriteLine("first tag " + first);
    }
}
