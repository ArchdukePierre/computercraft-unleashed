using System;
using System.Text;

class Program
{
    static void Main()
    {
        string s = "  Hello, World  ";
        Console.WriteLine("[" + s.Trim() + "]");
        Console.WriteLine(s.ToUpper() + s.ToLower());
        Console.WriteLine(s.Contains("World") + " " + s.IndexOf('o') + " " + s.LastIndexOf("o"));
        Console.WriteLine(s.Trim().Substring(7) + "|" + s.Trim().Substring(0, 5));
        Console.WriteLine(s.Replace("l", "L").Trim());
        var parts = "a,b,,c".Split(',');
        Console.WriteLine(parts.Length + " " + string.Join("|", parts));
        var parts2 = "a,b,,c".Split(',', StringSplitOptions.RemoveEmptyEntries);
        Console.WriteLine(parts2.Length);
        Console.WriteLine("abc".PadLeft(6, '*') + "abc".PadRight(6, '-') + "|");
        Console.WriteLine(string.Join("-", "hello".ToCharArray()));
        Console.WriteLine(new string('=', 10));
        Console.WriteLine("Straﬂe".Length + " " + "abc".CompareTo("abd") + " " + string.Compare("b", "a"));
        Console.WriteLine("hello".StartsWith("he") + " " + "hello".EndsWith("lo") + " " + string.IsNullOrEmpty(""));
        var sb = new StringBuilder();
        for (int i = 0; i < 5; i++) sb.Append(i).Append(',');
        sb.Length--;
        sb.Insert(0, "[").Append(']');
        Console.WriteLine(sb.ToString() + " " + sb.Length);
        sb.Clear();
        sb.AppendLine("line1").AppendFormat("{0}-{1}", "x", 2);
        Console.Write(sb);
        Console.WriteLine();
        char c = 'a';
        Console.WriteLine((char)(c + 2) + " " + char.IsLetter(c) + " " + char.ToUpper(c) + " " + (int)c);
        string multi = """
            Raw string
              keeps "quotes"
            """;
        Console.WriteLine(multi);
        Console.WriteLine($"{"left",-8}|{"right",8}|");
        string verbatim = @"C:\path\file.txt";
        Console.WriteLine(verbatim);
        Console.WriteLine("tab\there\\ \"q\"");
    }
}
