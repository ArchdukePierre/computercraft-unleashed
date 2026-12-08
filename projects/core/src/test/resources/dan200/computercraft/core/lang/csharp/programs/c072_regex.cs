using System;
using System.Text.RegularExpressions;

class Program
{
    static void Main()
    {
        var text = "Contact: ann@example.com, bob@test.org; phone 555-1234 or 555-9876.";
        foreach (Match m in Regex.Matches(text, @"(\w+)@(\w+)\.(\w+)"))
            Console.WriteLine($"{m.Value} user={m.Groups[1].Value} domain={m.Groups[2].Value} at {m.Index}");
        Console.WriteLine(Regex.IsMatch(text, @"\d{3}-\d{4}") + " " + Regex.IsMatch("abc", "^\\d+$"));
        Console.WriteLine(Regex.Replace(text, @"\d{3}-(\d{4})", "XXX-$1"));
        var parts = Regex.Split("a1b22c333d", @"\d+");
        Console.WriteLine(string.Join("|", parts));
        var m2 = Regex.Match("2024-03-15", @"(?<y>\d{4})-(?<m>\d\d)-(?<d>\d\d)");
        Console.WriteLine(m2.Success + " " + m2.Groups["y"].Value + "/" + m2.Groups["m"].Value + "/" + m2.Groups["d"].Value);
        Console.WriteLine(Regex.Replace("hello world", @"\b(\w)", mm => mm.Value.ToUpper()));
        var r = new Regex("o+", RegexOptions.IgnoreCase);
        Console.WriteLine(r.Matches("fOOd foo bar boo").Count + " " + r.Replace("fOOd", "0"));
        Console.WriteLine(Regex.Match("no digits", @"\d").Success);
    }
}
