using System;
using System.Text;
using System.Linq;

class Program
{
    static string WordWrap(string text, int width)
    {
        var sb = new StringBuilder();
        int line = 0;
        foreach (var word in text.Split(' ', StringSplitOptions.RemoveEmptyEntries))
        {
            if (line > 0 && line + 1 + word.Length > width) { sb.AppendLine(); line = 0; }
            else if (line > 0) { sb.Append(' '); line++; }
            sb.Append(word);
            line += word.Length;
        }
        return sb.ToString();
    }

    static string Center(string s, int width)
    {
        int pad = Math.Max(0, width - s.Length);
        return new string('.', pad / 2) + s + new string('.', pad - pad / 2);
    }

    static void Main()
    {
        var text = "The quick brown fox jumps over the lazy dog and keeps running far away";
        Console.WriteLine(WordWrap(text, 16));
        Console.WriteLine(Center("title", 11) + "|" + Center("odd", 8) + "|");
        var sb = new StringBuilder("0123456789");
        sb.Insert(5, "-").Remove(0, 2).Replace("7", "seven").Append('!', 3);
        Console.WriteLine(sb + " " + sb.Length + " " + sb[3] + " " + sb.ToString(2, 4));
        sb.Clear();
        for (int i = 1; i <= 5; i++) sb.AppendFormat("{0}^2={1}; ", i, i * i);
        Console.WriteLine(sb.ToString().TrimEnd(' ', ';'));
        sb.Length = 4;
        Console.WriteLine("[" + sb + "]");
        var table = new StringBuilder();
        var rows = new[] { ("apple", 3, 0.5), ("kiwi", 12, 0.25), ("watermelon", 1, 3.75) };
        table.AppendLine($"{"item",-12}{"qty",5}{"price",8}");
        foreach (var (item, qty, price) in rows) table.AppendLine($"{item,-12}{qty,5}{price,8:F2}");
        table.Append($"{"total",-12}{rows.Sum(r => r.Item2),5}{rows.Sum(r => r.Item2 * r.Item3),8:F2}");
        Console.WriteLine(table);
        Console.WriteLine(string.Join("", "hello world".Select(c => char.IsLetter(c) ? char.ToUpper(c) : '_')));
        Console.WriteLine("Mississippi".Replace("ss", "SS").IndexOf("SS", 3) + " " + "a,b;c d".Split(new[] { ',', ';', ' ' }).Length);
        Console.WriteLine(string.Concat(Enumerable.Repeat("ab", 3)) + " " + "abc".PadLeft(6, '*') + " " + "abc".PadRight(6, '-') + "|");
    }
}
