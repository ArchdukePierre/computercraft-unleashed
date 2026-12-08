using System;
using System.Collections.Generic;

class ValidationException : Exception
{
    public string Field { get; }
    public ValidationException(string field, string message) : base(message) { Field = field; }
}

class Program
{
    static int Depth(int n)
    {
        if (n == 0) throw new InvalidOperationException("bottom reached");
        return Depth(n - 1) + 1;
    }

    static void Validate(Dictionary<string, string> form)
    {
        foreach (var (k, v) in form)
            if (string.IsNullOrWhiteSpace(v)) throw new ValidationException(k, $"{k} is required");
    }

    static string Classify(Exception e) => e switch
    {
        ValidationException ve => "validation:" + ve.Field,
        ArgumentNullException ane => "null:" + ane.ParamName,
        ArgumentException ae => "argument:" + ae.Message,
        _ => "other:" + e.GetType().Name,
    };

    static void Main()
    {
        try { Depth(3); }
        catch (InvalidOperationException e) when (e.Message.Contains("bottom")) { Console.WriteLine("filtered " + e.Message); }
        try { Validate(new Dictionary<string, string> { ["name"] = "x", ["email"] = " " }); }
        catch (ValidationException e) { Console.WriteLine(Classify(e) + " " + e.Message); }
        var errors = new List<Exception> { new ArgumentNullException("arg"), new ArgumentException("bad value"), new FormatException("fmt") };
        foreach (var e in errors) Console.WriteLine(Classify(e));
        int attempts = 0;
        while (true)
        {
            try
            {
                attempts++;
                if (attempts < 3) throw new TimeoutException("try " + attempts);
                Console.WriteLine("succeeded after " + attempts);
                break;
            }
            catch (TimeoutException e) when (attempts < 5)
            {
                Console.WriteLine("retry: " + e.Message);
            }
            finally
            {
                Console.WriteLine("finally " + attempts);
            }
        }
        try
        {
            try { throw new FormatException("inner"); }
            catch (FormatException e) { throw new InvalidOperationException("outer", e); }
        }
        catch (Exception e)
        {
            Console.WriteLine(e.Message + " <- " + e.InnerException!.Message + " " + (e.InnerException is FormatException));
        }
        try { int.Parse("12x"); }
        catch (FormatException e) { Console.WriteLine(e.Message); }
        try { checked { int x = int.MaxValue; x++; } }
        catch (OverflowException e) { Console.WriteLine(e.Message); }
        try { object s = "s"; var n = (int)s; }
        catch (InvalidCastException e) { Console.WriteLine(e.Message); }
        try { string? s = null; Console.WriteLine(s!.Length); }
        catch (NullReferenceException e) { Console.WriteLine(e.Message); }
        try { var l = new List<int>(); Console.WriteLine(l[0]); }
        catch (ArgumentOutOfRangeException e) { Console.WriteLine(e.Message); }
        try { throw new NotImplementedException(); }
        catch (Exception e) { Console.WriteLine(e.Message); }
    }
}
