using System;

class Program
{
    static int depth;

    static void Recurse(int n)
    {
        depth++;
        try
        {
            if (n == 0) throw new ApplicationException("bottom reached");
            Recurse(n - 1);
        }
        finally
        {
            Console.WriteLine("unwind " + n);
        }
    }

    static string Classify(Exception e) => e switch
    {
        ArgumentNullException => "null arg",
        ArgumentException ae => "arg: " + ae.ParamName,
        InvalidOperationException => "invalid op",
        _ => e.GetType().Name,
    };

    static void Main()
    {
        try { Recurse(3); }
        catch (ApplicationException e) { Console.WriteLine($"caught {e.Message} at depth {depth}"); }
        Exception[] errors =
        {
            new ArgumentNullException("x"), new ArgumentException("bad", "y"), new InvalidOperationException(),
            new FormatException("f"), new NotImplementedException(),
        };
        foreach (var e in errors) Console.WriteLine(Classify(e) + " | " + e.Message);
        try
        {
            try { throw new InvalidOperationException("first"); }
            finally { Console.WriteLine("inner finally"); }
        }
        catch (Exception e) when (e is InvalidOperationException) { Console.WriteLine("handled " + e.Message); }
        var ex = new Exception("top", new InvalidOperationException("middle", new ArgumentException("root")));
        Console.WriteLine(ex.GetBaseException().Message);
        Console.WriteLine(ex.InnerException!.GetType().FullName);
    }
}
