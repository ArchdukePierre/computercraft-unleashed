using System;
using System.Collections.Generic;
using System.Linq;

class Program
{
    record Emp(string Name, string Dept, int Salary, int? ManagerId, int Id);
    record Dept(string Code, string Title);

    static void Main()
    {
        var emps = new List<Emp>
        {
            new("Ann", "ENG", 120, null, 1), new("Bob", "ENG", 95, 1, 2), new("Cid", "OPS", 70, 1, 3),
            new("Dee", "OPS", 82, 3, 4), new("Eve", "HR", 64, 1, 5), new("Fay", "ENG", 105, 2, 6),
        };
        var depts = new List<Dept> { new("ENG", "Engineering"), new("OPS", "Operations"), new("FIN", "Finance") };
        foreach (var g in emps.GroupBy(e => e.Dept).OrderBy(g => g.Key))
            Console.WriteLine($"{g.Key}: {g.Count()} {g.Sum(e => e.Salary)} {g.Max(e => e.Salary)} {g.Average(e => e.Salary):F1} [{string.Join(",", g.Select(e => e.Name))}]");
        var joined = from e in emps
                     join d in depts on e.Dept equals d.Code
                     orderby d.Title, e.Salary descending
                     select $"{e.Name}@{d.Title}";
        Console.WriteLine(string.Join(" ", joined));
        var groupJoin = depts.GroupJoin(emps, d => d.Code, e => e.Dept, (d, es) => $"{d.Code}={es.Count()}");
        Console.WriteLine(string.Join(" ", groupJoin));
        var left = from d in depts
                   join e in emps on d.Code equals e.Dept into staff
                   from s in staff.DefaultIfEmpty()
                   select d.Code + ":" + (s?.Name ?? "-");
        Console.WriteLine(string.Join(" ", left));
        var withBoss = from e in emps
                       join m in emps on e.ManagerId equals m.Id
                       select e.Name + "<" + m.Name;
        Console.WriteLine(string.Join(" ", withBoss));
        var lookup = emps.ToLookup(e => e.Salary >= 90);
        Console.WriteLine(string.Join(",", lookup[true].Select(e => e.Name)) + " / " + string.Join(",", lookup[false].Select(e => e.Name)));
        var dict = emps.ToDictionary(e => e.Id, e => e.Name);
        Console.WriteLine(dict[4] + " " + dict.Count + " " + string.Join(",", dict.Keys));
        var nested = emps.GroupBy(e => e.Dept).Select(g => new { Dept = g.Key, Top = g.OrderByDescending(e => e.Salary).First().Name }).OrderBy(x => x.Dept);
        foreach (var n in nested) Console.WriteLine(n);
        Console.WriteLine(emps.Aggregate(0, (acc, e) => acc + e.Salary) + " " + emps.Select(e => e.Name).Aggregate((x, y) => x + y));
        var chunks = Enumerable.Range(1, 10).Chunk(4).Select(c => "[" + string.Join(",", c) + "]");
        Console.WriteLine(string.Join(" ", chunks));
        Console.WriteLine(string.Join(",", emps.DistinctBy(e => e.Dept).Select(e => e.Name)) + " " + emps.MaxBy(e => e.Salary)!.Name + " " + emps.MinBy(e => e.Salary)!.Name);
        var zipped = emps.Take(3).Zip(depts, (e, d) => e.Name + "-" + d.Code);
        Console.WriteLine(string.Join(" ", zipped));
        Console.WriteLine(string.Join(",", emps.Select(e => e.Salary).OrderBy(s => s).Skip(1).SkipLast(1).TakeWhile(s => s < 110)));
    }
}
