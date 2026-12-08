using System;
using System.Collections.Generic;
using System.Linq;

class Program
{
    record Item(string Name, string Category, double Price);

    static void Main()
    {
        var nums = Enumerable.Range(1, 10).ToList();
        Console.WriteLine(string.Join(",", nums.Where(n => n % 2 == 0).Select(n => n * n)));
        Console.WriteLine(nums.Sum() + " " + nums.Average() + " " + nums.Max() + " " + nums.Min());
        Console.WriteLine(nums.Any(n => n > 9) + " " + nums.All(n => n > 0) + " " + nums.Count(n => n % 3 == 0));
        Console.WriteLine(nums.First(n => n > 4) + " " + nums.LastOrDefault(n => n > 100));
        var items = new List<Item>
        {
            new("apple", "fruit", 1.2), new("carrot", "veg", 0.5), new("banana", "fruit", 0.8),
            new("leek", "veg", 1.5), new("cherry", "fruit", 3.0),
        };
        foreach (var g in items.GroupBy(i => i.Category))
        {
            Console.WriteLine($"{g.Key}: {string.Join(", ", g.Select(i => i.Name))} total={g.Sum(i => i.Price):F2}");
        }
        var byPrice = items.OrderByDescending(i => i.Price).ThenBy(i => i.Name).Select(i => i.Name);
        Console.WriteLine(string.Join(" > ", byPrice));
        var dict = items.ToDictionary(i => i.Name, i => i.Price);
        Console.WriteLine(dict["leek"]);
        var words = new[] { "delta", "alpha", "charlie", "bravo" };
        Console.WriteLine(string.Join(" ", words.OrderBy(w => w)));
        Console.WriteLine(string.Join(" ", words.Select((w, i) => $"{i}:{w[0]}")));
        Console.WriteLine(words.Aggregate((a, b) => a + "+" + b));
        Console.WriteLine(string.Join(",", nums.Skip(3).Take(4)));
        Console.WriteLine(string.Join(",", new[] { 3, 1, 3, 2, 1 }.Distinct()));
    }
}
