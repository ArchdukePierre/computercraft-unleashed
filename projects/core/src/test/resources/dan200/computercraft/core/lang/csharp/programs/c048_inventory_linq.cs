using System;
using System.Linq;
using System.Collections.Generic;

record Product(string Name, string Category, int Stock, decimal Price);

class Program
{
    static void Main()
    {
        var products = new List<Product>
        {
            new("Pen", "Office", 120, 1.20m), new("Desk", "Furniture", 3, 250m), new("Chair", "Furniture", 0, 99.99m),
            new("Paper", "Office", 500, 4.50m), new("Lamp", "Furniture", 12, 35m), new("Stapler", "Office", 0, 12.75m),
        };
        var outOfStock = products.Where(p => p.Stock == 0).Select(p => p.Name);
        Console.WriteLine("Out: " + string.Join(", ", outOfStock));
        var value = products.Sum(p => p.Stock * p.Price);
        Console.WriteLine($"Value: {value:N2}");
        foreach (var g in products.GroupBy(p => p.Category).OrderBy(g => g.Key))
        {
            var top = g.OrderByDescending(p => p.Price).First();
            Console.WriteLine($"{g.Key,-10}{g.Count(),3}{g.Average(p => p.Price),10:F2} top={top.Name}");
        }
        var cheap = products.Where(p => p.Price < 20).OrderBy(p => p.Price).ToList();
        Console.WriteLine(string.Join(" < ", cheap.Select(p => $"{p.Name}({p.Price})")));
        Console.WriteLine(products.Any(p => p.Price > 200) + " " + products.All(p => p.Price > 1) + " " + products.Max(p => p.Stock));
        var lookup = products.ToDictionary(p => p.Name);
        Console.WriteLine(lookup["Lamp"]);
    }
}
