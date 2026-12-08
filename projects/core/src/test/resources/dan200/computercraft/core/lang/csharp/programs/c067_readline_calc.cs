using System;
using System.Collections.Generic;

class Program
{
    static double Eval(string expr)
    {
        var tokens = expr.Split(' ', StringSplitOptions.RemoveEmptyEntries);
        var stack = new Stack<double>();
        foreach (var t in tokens)
        {
            if (double.TryParse(t, out var v)) { stack.Push(v); continue; }
            var b = stack.Pop();
            var a = stack.Pop();
            stack.Push(t switch
            {
                "+" => a + b,
                "-" => a - b,
                "*" => a * b,
                "/" => a / b,
                "^" => Math.Pow(a, b),
                _ => throw new FormatException("bad op " + t),
            });
        }
        return stack.Pop();
    }

    static void Main()
    {
        string? line;
        int n = 0;
        while ((line = Console.ReadLine()) != null)
        {
            n++;
            try { Console.WriteLine($"{n}: {line} = {Eval(line)}"); }
            catch (Exception e) { Console.WriteLine($"{n}: error {e.GetType().Name}: {e.Message}"); }
        }
    }
}
