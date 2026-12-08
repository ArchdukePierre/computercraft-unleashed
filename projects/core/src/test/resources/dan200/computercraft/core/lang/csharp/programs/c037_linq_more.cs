using System;
using System.Collections.Generic;
using System.Linq;

class Program
{
    record Order(int Id, string Customer, decimal Total);
    record Customer(string Name, string City);

    static void Main()
    {
        var customers = new List<Customer> { new("Ann", "Oslo"), new("Bob", "Rome"), new("Cid", "Oslo") };
        var orders = new List<Order> { new(1, "Ann", 30.5m), new(2, "Bob", 12m), new(3, "Ann", 7.25m), new(4, "Dee", 99m) };
        var joined = customers.Join(orders, c => c.Name, o => o.Customer, (c, o) => $"{c.Name}@{c.City}:{o.Total}");
        Console.WriteLine(string.Join(" ", joined));
        var totals = from c in customers
                     join o in orders on c.Name equals o.Customer into g
                     select new { c.Name, Sum = g.Sum(o => o.Total), Count = g.Count() };
        foreach (var t in totals) Console.WriteLine(t);
        var query = from o in orders
                    where o.Total > 10
                    orderby o.Total descending
                    select o.Id;
        Console.WriteLine(string.Join(",", query));
        var byCity = customers.ToLookup(c => c.City);
        Console.WriteLine(string.Join(",", byCity["Oslo"].Select(c => c.Name)) + " " + byCity["Paris"].Count());
        var nums = new[] { 1, 2, 3, 4, 5, 6 };
        Console.WriteLine(string.Join(" ", nums.Zip(nums.Skip(1), (a, b) => a * b)));
        Console.WriteLine(string.Join(" ", nums.Chunk(4).Select(ch => ch.Sum())));
        Console.WriteLine(nums.Aggregate(0, (acc, x) => acc * 10 + x));
        Console.WriteLine(string.Join(",", nums.TakeWhile(x => x < 4)) + " " + string.Join(",", nums.SkipWhile(x => x < 4)));
        Console.WriteLine(nums.Average(x => x * 1.5) + " " + nums.Sum(x => (long)x * 1000000000));
        Console.WriteLine(string.Join(",", nums.Where((x, i) => i % 2 == 0)));
        Console.WriteLine(string.Join(",", new[] { 3, 1, 2 }.Union(new[] { 2, 5 })) + " " + string.Join(",", new[] { 3, 1, 2 }.Except(new[] { 1 })));
        Console.WriteLine(orders.MaxBy(o => o.Total)!.Id + " " + orders.MinBy(o => o.Total)!.Customer);
        var flat = new[] { new[] { 1, 2 }, new[] { 3 } }.SelectMany(x => x);
        Console.WriteLine(string.Join(",", flat) + " " + Enumerable.Repeat("ab", 3).Count());
        Console.WriteLine(orders.Sum(o => o.Total) + " " + orders.Average(o => o.Total));
        Console.WriteLine(nums.Select(x => x * x).Where(x => x > 10).FirstOrDefault() + " " + nums.FirstOrDefault(x => x > 100));
    }
}
