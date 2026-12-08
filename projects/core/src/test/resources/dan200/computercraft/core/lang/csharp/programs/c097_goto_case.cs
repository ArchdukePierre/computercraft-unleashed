using System;
using System.Collections.Generic;

class Program
{
    enum Level { Low, Mid, High }

    static string Describe(int n)
    {
        var parts = new List<string>();
        switch (n)
        {
            case 0:
                parts.Add("zero");
                goto case 2;
            case 1:
                parts.Add("one");
                goto default;
            case 2:
                parts.Add("two");
                break;
            case 3:
                parts.Add("three");
                goto case 1;
            default:
                parts.Add("other");
                break;
        }
        return string.Join("+", parts);
    }

    static int Steps(string s)
    {
        int count = 0;
        switch (s)
        {
            case "start":
                count++;
                goto case "middle";
            case "middle":
                count += 10;
                for (int i = 0; i < 3; i++)
                {
                    if (i == 2) goto case "end";
                    count++;
                }
                break;
            case "end":
                count += 100;
                break;
        }
        return count;
    }

    static string Grade(Level l)
    {
        switch (l)
        {
            case Level.High:
                return "high";
            case Level.Mid:
                goto case Level.High;
            default:
                return "low";
        }
    }

    static void Main()
    {
        for (int i = 0; i <= 4; i++) Console.WriteLine(i + ": " + Describe(i));
        Console.WriteLine(Steps("start") + " " + Steps("middle") + " " + Steps("end") + " " + Steps("none"));
        Console.WriteLine(Grade(Level.Low) + " " + Grade(Level.Mid) + " " + Grade(Level.High));
        int total = 0;
        for (int round = 0; round < 3; round++)
        {
            switch (round % 2)
            {
                case 0:
                    total += 1;
                    if (round == 2) goto default;
                    break;
                default:
                    total += 10;
                    continue;
            }
            total += 100;
        }
        Console.WriteLine(total);
        object o = 5;
        switch (o)
        {
            case int x when x > 3:
                Console.WriteLine("big " + x);
                goto case "s";
            case "s":
                Console.WriteLine("string case");
                break;
        }
    }
}
