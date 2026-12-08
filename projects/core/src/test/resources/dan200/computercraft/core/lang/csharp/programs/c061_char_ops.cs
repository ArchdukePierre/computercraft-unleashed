using System;
using System.Text;

class Program
{
    static void Main()
    {
        string s = "Hello, World! 123";
        int upper = 0, lower = 0, digits = 0, other = 0;
        foreach (char c in s)
        {
            if (char.IsUpper(c)) upper++;
            else if (char.IsLower(c)) lower++;
            else if (char.IsDigit(c)) digits++;
            else other++;
        }
        Console.WriteLine($"{upper} {lower} {digits} {other}");
        var sb = new StringBuilder();
        foreach (var c in s) sb.Append(char.IsLetter(c) ? (char)(c ^ 32) : c);
        Console.WriteLine(sb);
        Console.WriteLine((int)'A' + " " + (char)97 + " " + ('a' + 'b') + " " + (char)('A' + 25));
        char ch = 'x';
        ch++;
        Console.WriteLine(ch + " " + char.ToUpper(ch) + " " + char.IsWhiteSpace(' ') + " " + char.IsPunctuation('!'));
        Console.WriteLine(string.Concat("abc".Reverse()) + " " + "a-b-c".Replace('-', '+'));
        Console.WriteLine(char.GetNumericValue('7') + 1 + " " + ('9' - '0') + " " + char.IsLetterOrDigit('_'));
    }
}
