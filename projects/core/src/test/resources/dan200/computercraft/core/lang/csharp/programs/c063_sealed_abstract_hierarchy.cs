using System;
using System.Collections.Generic;

abstract class Employee
{
    public string Name { get; }
    protected Employee(string name) => Name = name;
    public abstract decimal Pay();
    public override string ToString() => $"{GetType().Name} {Name}: {Pay():F2}";
}

class Salaried : Employee
{
    private readonly decimal annual;
    public Salaried(string n, decimal annual) : base(n) => this.annual = annual;
    public override decimal Pay() => Math.Round(annual / 12, 2);
}

class Hourly : Employee
{
    public decimal Rate { get; init; }
    public int Hours { get; init; }
    public Hourly(string n) : base(n) { }
    public override decimal Pay() => Hours <= 160 ? Rate * Hours : Rate * 160 + (Hours - 160) * Rate * 1.5m;
}

sealed class Contractor : Hourly
{
    public Contractor(string n) : base(n) { }
    public override decimal Pay() => base.Pay() * 0.9m;
}

class Program
{
    static void Main()
    {
        var staff = new List<Employee>
        {
            new Salaried("Ada", 96000), new Hourly("Bob") { Rate = 20, Hours = 170 }, new Contractor("Cy") { Rate = 50, Hours = 100 },
        };
        decimal total = 0;
        foreach (var e in staff)
        {
            Console.WriteLine(e);
            total += e.Pay();
        }
        Console.WriteLine($"Total {total:C}");
        Console.WriteLine(staff[2] is Hourly h ? h.Rate : 0);
    }
}
