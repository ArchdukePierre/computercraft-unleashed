using System;

class Resource : IDisposable
{
    private readonly string name;
    public Resource(string name) { this.name = name; Console.WriteLine("open " + name); }
    public void Use() => Console.WriteLine("use " + name);
    public void Dispose() => Console.WriteLine("close " + name);
}

class Program
{
    static int Work()
    {
        using var r = new Resource("A");
        r.Use();
        using (var r2 = new Resource("B"))
        {
            r2.Use();
            return 42;
        }
    }

    static void Main()
    {
        Console.WriteLine(Work());
        try
        {
            using (new Resource("C"))
            {
                throw new Exception("inside");
            }
        }
        catch (Exception e) { Console.WriteLine("caught " + e.Message); }
        try
        {
            Console.WriteLine("try");
        }
        finally
        {
            Console.WriteLine("finally");
        }
        for (int i = 0; i < 3; i++)
        {
            try
            {
                if (i == 1) continue;
                Console.WriteLine("loop " + i);
            }
            finally
            {
                Console.WriteLine("fin " + i);
            }
        }
    }
}
