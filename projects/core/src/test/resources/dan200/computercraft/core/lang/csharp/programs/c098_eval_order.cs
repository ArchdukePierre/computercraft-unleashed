using System;
using System.Collections.Generic;

class Program
{
    static int counter = 0;
    static int Next() { counter += 10; return 1; }
    class Box { public int V; }

    static void Main()
    {
        int x = 5;
        x += x++ + ++x;
        Console.WriteLine(x);
        int y = 10;
        y = y++ + y--;
        Console.WriteLine(y);
        int[] arr = { 1, 2, 3 };
        int i = 0;
        arr[i] = i = 2;
        Console.WriteLine(string.Join(",", arr) + " " + i);
        counter = 5;
        counter += Next();
        Console.WriteLine(counter);
        var b = new Box { V = 3 };
        var b2 = new Box { V = 7 };
        var cur = b;
        cur.V += (cur = b2).V;
        Console.WriteLine(b.V + " " + b2.V);
        int k = 1;
        arr[k] += k++ * 10;
        Console.WriteLine(string.Join(",", arr) + " " + k);
        var list = new List<int> { 1, 2, 3 };
        int j = 0;
        list[j] = j = 2;
        Console.WriteLine(string.Join(",", list) + " " + j);
    }
}
