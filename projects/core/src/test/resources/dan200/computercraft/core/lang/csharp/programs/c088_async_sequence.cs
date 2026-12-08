using System;
using System.Collections.Generic;
using System.Threading.Tasks;

class Program
{
    static async Task<int> Square(int x)
    {
        await Task.Delay(1);
        return x * x;
    }

    static async Task<List<int>> All(int n)
    {
        var results = new List<int>();
        for (int i = 1; i <= n; i++) results.Add(await Square(i));
        return results;
    }

    static async Task<string> Safe(Func<Task<string>> f)
    {
        try { return await f(); }
        catch (Exception e) { return "failed: " + e.Message; }
        finally { Console.WriteLine("cleanup"); }
    }

    static async Task Main()
    {
        var squares = await All(5);
        Console.WriteLine(string.Join(",", squares));
        Console.WriteLine(await Safe(async () => { await Task.Yield(); return "ok"; }));
        Console.WriteLine(await Safe(() => throw new TimeoutException("too slow")));
        var t1 = Square(7);
        var t2 = Square(8);
        Console.WriteLine(await t1 + await t2);
        Task<int>[] many = { Square(1), Square(2), Square(3) };
        int[] got = await Task.WhenAll(many);
        Console.WriteLine(got.Length + " " + got[2]);
        Console.WriteLine(Task.CompletedTask.IsCompleted);
    }
}
