using System;
using System.Linq;

class Program
{
    static void Main()
    {
        string s = "The quick brown fox jumps over the lazy dog";
        Console.WriteLine(s.Split(' ').Length + " " + s.Count(c => c == 'o') + " " + s.LastIndexOf(' ') + " " + s.IndexOf("the", StringComparison.OrdinalIgnoreCase));
        Console.WriteLine(s.Substring(4, 5).ToUpper() + "|" + s[^3..] + "|" + s[..3]);
        Console.WriteLine(string.Join(" ", s.Split(' ').Select(w => w.Length > 3 ? w[..3] + "." : w)));
        Console.WriteLine(s.StartsWith("the", StringComparison.OrdinalIgnoreCase) + " " + s.EndsWith("Dog") + " " + s.Contains("FOX", StringComparison.OrdinalIgnoreCase));
        Console.WriteLine("  padded ".Trim().PadLeft(10, '.') + "|" + "x".PadRight(3) + "|" + "--a--".Trim('-'));
        Console.WriteLine("a,b;c d".Split(new[] { ',', ';', ' ' }).Length + " " + "one  two".Split(' ').Length);
        Console.WriteLine(string.Join("|", "a, b ,c".Split(',', StringSplitOptions.TrimEntries)));
        Console.WriteLine(string.Concat(Enumerable.Repeat("ab", 3)) + " " + new string('-', 5) + " " + string.Empty.Length);
        Console.WriteLine("Hello".Insert(5, " World").Remove(0, 1) + " " + "mississippi".Replace("ss", "SS"));
        Console.WriteLine(string.Compare("apple", "Apple") + " " + string.Compare("apple", "Apple", true) + " " + "b".CompareTo("a") + " " + string.Equals("a", "A", StringComparison.OrdinalIgnoreCase));
        Console.WriteLine("tab\tsep".Split('\t')[1] + " " + "line1\nline2".Split('\n').Length + " " + "abc".IndexOfAny(new[] { 'x', 'c' }));
        Console.WriteLine(string.IsNullOrWhiteSpace("   ") + " " + string.IsNullOrEmpty(null) + " " + "ABC".ToLowerInvariant());
    }
}
