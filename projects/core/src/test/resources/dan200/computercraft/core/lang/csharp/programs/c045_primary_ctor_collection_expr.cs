using System;
using System.Collections.Generic;
using System.Linq;

class Account(string owner, decimal balance)
{
    public string Owner => owner;
    public decimal Balance { get; private set; } = balance;
    public void Deposit(decimal amount) => Balance += amount;
    public override string ToString() => $"{owner}: {Balance}";
}

class Program
{
    static void Main()
    {
        var acc = new Account("Kim", 10m);
        acc.Deposit(5.5m);
        Console.WriteLine(acc);
        int[] a = [1, 2, 3];
        List<string> names = ["x", "y"];
        int[] more = [.. a, 4, 5];
        Console.WriteLine(string.Join(",", more) + " " + names.Count + " " + a.Sum());
        HashSet<char> letters = ['a', 'b', 'a'];
        Console.WriteLine(letters.Count);
        var empty = new List<int>();
        Console.WriteLine(empty.Count);
    }
}
