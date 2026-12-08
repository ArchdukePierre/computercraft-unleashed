using System;
using System.Threading.Tasks;

class Program
{
    static async Task<int> ComputeAsync(int x)
    {
        await Task.Delay(10);
        return x * 2;
    }

    static async Task<string> CombineAsync()
    {
        var a = await ComputeAsync(5);
        var b = await ComputeAsync(a);
        return $"{a}+{b}";
    }

    static async Task FailAsync()
    {
        await Task.Yield();
        throw new InvalidOperationException("async boom");
    }

    static async Task Main()
    {
        Console.WriteLine(await CombineAsync());
        var tasks = new[] { ComputeAsync(1), ComputeAsync(2), ComputeAsync(3) };
        var results = await Task.WhenAll(tasks);
        Console.WriteLine(string.Join(",", results));
        try { await FailAsync(); }
        catch (InvalidOperationException e) { Console.WriteLine("caught " + e.Message); }
        var t = Task.Run(() => 40 + 2);
        Console.WriteLine(t.Result);
        Console.WriteLine(await Task.FromResult("done"));
    }
}
