using System;
using System.Collections.Generic;
using System.Linq;

enum TxKind { Deposit, Withdraw, Transfer }

record Tx(int Id, TxKind Kind, string From, string To, decimal Amount);

class InsufficientFunds : Exception
{
    public InsufficientFunds(string acct, decimal need) : base($"{acct} needs {need:F2} more") { }
}

class Bank
{
    private readonly Dictionary<string, decimal> balances = new();
    private readonly List<Tx> log = new();
    private int nextId = 1;

    public void Open(string name, decimal initial) => balances[name] = initial;

    public void Apply(TxKind kind, string from, string to, decimal amount)
    {
        switch (kind)
        {
            case TxKind.Deposit:
                balances[to] += amount;
                break;
            case TxKind.Withdraw:
                Take(from, amount);
                break;
            case TxKind.Transfer:
                Take(from, amount);
                balances[to] += amount;
                break;
        }
        log.Add(new Tx(nextId++, kind, from, to, amount));
    }

    private void Take(string acct, decimal amount)
    {
        var have = balances[acct];
        if (have < amount) throw new InsufficientFunds(acct, amount - have);
        balances[acct] = have - amount;
    }

    public decimal this[string acct] => balances[acct];
    public IEnumerable<Tx> Log => log;
    public decimal Total => balances.Values.Sum();
}

class Program
{
    static void Main()
    {
        var bank = new Bank();
        bank.Open("alice", 100m);
        bank.Open("bob", 50.25m);
        bank.Open("carol", 0m);
        var ops = new (TxKind, string, string, decimal)[]
        {
            (TxKind.Deposit, "", "carol", 20m), (TxKind.Transfer, "alice", "bob", 30.10m), (TxKind.Withdraw, "bob", "", 100m),
            (TxKind.Transfer, "bob", "carol", 80.35m), (TxKind.Withdraw, "alice", "", 69.90m), (TxKind.Withdraw, "alice", "", 0.01m),
        };
        foreach (var (kind, from, to, amount) in ops)
        {
            try
            {
                bank.Apply(kind, from, to, amount);
                Console.WriteLine($"ok {kind} {amount}");
            }
            catch (InsufficientFunds e)
            {
                Console.WriteLine("failed: " + e.Message);
            }
        }
        foreach (var name in new[] { "alice", "bob", "carol" }) Console.WriteLine($"{name,-6}{bank[name],10:F2}");
        Console.WriteLine($"total {bank.Total} txs {bank.Log.Count()} transfers {bank.Log.Count(t => t.Kind == TxKind.Transfer)}");
        Console.WriteLine(string.Join("; ", bank.Log.Select(t => $"#{t.Id} {t.Kind} {t.Amount}")));
        Console.WriteLine(bank.Log.GroupBy(t => t.Kind).Select(g => $"{g.Key}:{g.Sum(t => t.Amount)}").Aggregate((a, b) => a + " " + b));
        Console.WriteLine(1.10m + 2.20m + " " + 10m / 3 + " " + Math.Round(10m / 3, 2) + " " + 0.1m * 3 + " " + (decimal)0.1 + " " + 5.000m);
    }
}
