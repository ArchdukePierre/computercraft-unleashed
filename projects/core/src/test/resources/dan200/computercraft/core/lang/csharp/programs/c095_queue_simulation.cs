using System;
using System.Collections.Generic;

class Program
{
    record Customer(int Id, int Arrival, int Service);

    static void Main()
    {
        var rng = new Random(2024);
        var queue = new Queue<Customer>();
        int t = 0;
        for (int i = 1; i <= 8; i++)
        {
            t += rng.Next(1, 4);
            queue.Enqueue(new Customer(i, t, rng.Next(2, 6)));
        }
        int clock = 0, totalWait = 0;
        while (queue.Count > 0)
        {
            var c = queue.Dequeue();
            if (clock < c.Arrival) clock = c.Arrival;
            int wait = clock - c.Arrival;
            totalWait += wait;
            clock += c.Service;
            Console.WriteLine($"#{c.Id} arrives {c.Arrival,2} waits {wait,2} leaves {clock,3}");
        }
        Console.WriteLine($"average wait {totalWait / 8.0:F3}");
    }
}
