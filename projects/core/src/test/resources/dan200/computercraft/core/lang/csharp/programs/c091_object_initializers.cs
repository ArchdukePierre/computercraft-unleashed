using System;
using System.Collections.Generic;

class Address { public string City { get; set; } = ""; public string Zip { get; set; } = ""; }
class Customer
{
    public string Name { get; set; } = "";
    public Address Home { get; } = new Address();
    public List<string> Tags { get; } = new();
    public Dictionary<string, int> Scores { get; init; } = new();
}

class Program
{
    static void Main()
    {
        var c = new Customer
        {
            Name = "Lee",
            Home = { City = "Oslo", Zip = "0150" },
            Tags = { "vip", "early" },
            Scores = new() { ["a"] = 1, ["b"] = 2 },
        };
        Console.WriteLine($"{c.Name} {c.Home.City} {c.Home.Zip} {string.Join("+", c.Tags)} {c.Scores["b"]}");
        var list = new List<Customer> { new() { Name = "A" }, new() { Name = "B" } };
        Console.WriteLine(list.Count + list[1].Name);
        var arr = new int[,] { { 1, 2 }, { 3, 4 } };
        Console.WriteLine(arr[1, 1]);
        var anon = new { Id = 1, Label = "one", Nested = new { X = 2.5 } };
        Console.WriteLine(anon + " " + anon.Nested.X);
        var dict = new Dictionary<int, string> { { 1, "a" }, { 2, "b" } };
        Console.WriteLine(dict[2]);
    }
}
