using System;
using System.Text;

class Program
{
    static void Main()
    {
        var sb = new StringBuilder("Hello");
        sb.Append(' ').Append("World").Append('!', 3);
        Console.WriteLine(sb + " " + sb.Length);
        sb.Insert(5, ",");
        sb.Replace("World", "There");
        Console.WriteLine(sb.ToString());
        sb.Remove(0, 7);
        Console.WriteLine(sb);
        sb[0] = 't';
        Console.WriteLine(sb + " " + sb[1]);
        sb.Clear();
        for (int i = 1; i <= 5; i++) sb.AppendFormat("{0}^2={1}; ", i, i * i);
        Console.WriteLine(sb.ToString().TrimEnd());
        var lines = new StringBuilder();
        lines.AppendLine("first").AppendLine("second");
        Console.Write(lines);
        Console.WriteLine(lines.ToString().Split('\n').Length);
        var joined = new StringBuilder().AppendJoin(", ", new[] { 1, 2, 3 }).ToString();
        Console.WriteLine(joined);
    }
}
