using System;

class Program
{
    static void Main()
    {
        var rows = new (string Name, int Qty, double Price)[]
        {
            ("Widget", 4, 3.5), ("Gadget", 12, 12.25), ("Thingamajig", 1, 199.99), ("Doohickey", 250, 0.05),
        };
        Console.WriteLine($"{"Item",-12}|{"Qty",5}|{"Price",9}|{"Total",10}");
        Console.WriteLine(new string('-', 39));
        double grand = 0;
        foreach (var (name, qty, price) in rows)
        {
            double total = qty * price;
            grand += total;
            Console.WriteLine($"{name,-12}|{qty,5}|{price,9:F2}|{total,10:N2}");
        }
        Console.WriteLine(new string('-', 39));
        Console.WriteLine(string.Format("{0,-12}|{1,5}|{2,9}|{3,10:N2}", "TOTAL", "", "", grand));
        Console.WriteLine(string.Format("{0:P0} {1:0.0%} {2:E2} {3:X4} {4:000.00}", 0.456, 0.123, 98765.4321, 48879, 3.14159));
    }
}
