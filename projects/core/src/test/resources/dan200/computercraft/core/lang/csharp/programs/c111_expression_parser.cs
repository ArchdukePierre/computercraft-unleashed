using System;
using System.Collections.Generic;

abstract record Node;
record Num(double Value) : Node;
record Bin(char Op, Node Left, Node Right) : Node;
record Neg(Node Inner) : Node;

class Parser
{
    private readonly string src;
    private int pos;
    public Parser(string s) { src = s; }

    private char Peek() { while (pos < src.Length && src[pos] == ' ') pos++; return pos < src.Length ? src[pos] : '\0'; }

    public Node ParseExpr()
    {
        var left = ParseTerm();
        while (Peek() is '+' or '-') { var op = src[pos++]; left = new Bin(op, left, ParseTerm()); }
        return left;
    }

    private Node ParseTerm()
    {
        var left = ParseFactor();
        while (Peek() is '*' or '/') { var op = src[pos++]; left = new Bin(op, left, ParseFactor()); }
        return left;
    }

    private Node ParseFactor()
    {
        var c = Peek();
        if (c == '-') { pos++; return new Neg(ParseFactor()); }
        if (c == '(') { pos++; var e = ParseExpr(); Peek(); pos++; return e; }
        int start = pos;
        while (pos < src.Length && (char.IsDigit(src[pos]) || src[pos] == '.')) pos++;
        if (start == pos) throw new FormatException($"Unexpected '{c}' at {pos}");
        return new Num(double.Parse(src[start..pos]));
    }
}

class Program
{
    static double Eval(Node n) => n switch
    {
        Num(var v) => v,
        Neg(var inner) => -Eval(inner),
        Bin('+', var l, var r) => Eval(l) + Eval(r),
        Bin('-', var l, var r) => Eval(l) - Eval(r),
        Bin('*', var l, var r) => Eval(l) * Eval(r),
        Bin('/', var l, var r) => Eval(l) / Eval(r),
        _ => throw new InvalidOperationException(),
    };

    static string Show(Node n) => n switch
    {
        Num num => num.Value.ToString(),
        Neg neg => "-" + Show(neg.Inner),
        Bin b => $"({Show(b.Left)} {b.Op} {Show(b.Right)})",
        _ => "?",
    };

    static void Main()
    {
        foreach (var s in new[] { "1 + 2 * 3", "(1 + 2) * 3", "-(4 - 6) * 2.5", "10 / 4 - 1", "2 * (3 + (4 - 1)) / 3", "1 / 0", "-1 / 0" })
        {
            var tree = new Parser(s).ParseExpr();
            Console.WriteLine($"{s} => {Show(tree)} = {Eval(tree)}");
        }
        Console.WriteLine(new Parser("1 + 2").ParseExpr());
        try { new Parser("3 + * 4").ParseExpr(); }
        catch (FormatException e) { Console.WriteLine(e.Message); }
        var a = new Bin('+', new Num(1), new Num(2));
        var b = new Bin('+', new Num(1), new Num(2));
        Console.WriteLine((a == b) + " " + a.Equals(b) + " " + (a with { Op = '-' }) + " " + ReferenceEquals(a, b));
    }
}
