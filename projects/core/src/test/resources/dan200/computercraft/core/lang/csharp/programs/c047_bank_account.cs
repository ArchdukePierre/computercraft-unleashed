using System;
using System.Collections.Generic;

class Account
{
    private static int nextId = 1000;
    public int Id { get; } = nextId++;
    public string Owner { get; }
    public decimal Balance { get; private set; }
    private readonly List<string> log = new();
    public Account(string owner) => Owner = owner;
    public void Deposit(decimal amount)
    {
        if (amount <= 0) throw new ArgumentException("Deposit must be positive", nameof(amount));
        Balance += amount;
        log.Add($"+{amount:F2}");
    }
    public bool Withdraw(decimal amount)
    {
        if (amount > Balance) { log.Add($"!{amount:F2}"); return false; }
        Balance -= amount;
        log.Add($"-{amount:F2}");
        return true;
    }
    public string History => string.Join(" ", log);
}

class Program
{
    static void Main()
    {
        var a = new Account("Ann");
        var b = new Account("Ben");
        a.Deposit(100);
        a.Withdraw(30.5m);
        a.Withdraw(500);
        b.Deposit(12.25m);
        Console.WriteLine($"{a.Id} {a.Owner} {a.Balance} [{a.History}]");
        Console.WriteLine($"{b.Id} {b.Owner} {b.Balance:C}");
        try { b.Deposit(-1); }
        catch (ArgumentException e) { Console.WriteLine(e.Message + " | " + e.ParamName); }
    }
}
