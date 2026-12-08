using System;

class Program
{
    static string Describe(int n)
    {
        switch (n)
        {
            case 0:
                return "zero";
            case 1:
            case 2:
            case 3:
                return "small";
            case int x when x < 0:
                return "negative";
            default:
                if (n > 100) return "huge";
                return "medium";
        }
    }

    static void Main()
    {
        foreach (var n in new[] { 0, 2, -5, 50, 500 }) Console.Write(Describe(n) + " ");
        Console.WriteLine();
        string cmd = "stop";
        switch (cmd)
        {
            case "go": Console.WriteLine("going"); break;
            case "stop": Console.WriteLine("stopping"); break;
        }
        for (int i = 0; i < 3; i++)
        {
            for (int j = 0; j < 3; j++)
            {
                if (i * j == 2) goto done;
                Console.Write($"{i}{j} ");
            }
        }
    done:
        Console.WriteLine("out");
        int k = 0;
    again:
        k++;
        if (k < 3) goto again;
        Console.WriteLine(k);
        int total = 0;
        do { total += 5; } while (total < 12);
        Console.WriteLine(total);
        var x = 3;
        while (true)
        {
            if (--x == 0) break;
        }
        Console.WriteLine(x);
    }
}
