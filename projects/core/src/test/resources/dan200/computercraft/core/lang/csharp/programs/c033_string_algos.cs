using System;
using System.Linq;
using System.Text;
using System.Collections.Generic;

class Program
{
    static bool IsPalindrome(string s)
    {
        var clean = new string(s.Where(char.IsLetterOrDigit).Select(char.ToLower).ToArray());
        return clean.SequenceEqual(clean.Reverse());
    }

    static string Caesar(string s, int k) =>
        new string(s.Select(c => char.IsLetter(c)
            ? (char)((char.IsUpper(c) ? 'A' : 'a') + (c - (char.IsUpper(c) ? 'A' : 'a') + k + 26) % 26)
            : c).ToArray());

    static string Compress(string s)
    {
        var sb = new StringBuilder();
        for (int i = 0; i < s.Length;)
        {
            int j = i;
            while (j < s.Length && s[j] == s[i]) j++;
            sb.Append(s[i]);
            if (j - i > 1) sb.Append(j - i);
            i = j;
        }
        return sb.ToString();
    }

    static void Main()
    {
        Console.WriteLine(IsPalindrome("A man, a plan, a canal: Panama") + " " + IsPalindrome("hello"));
        Console.WriteLine(Caesar("Hello, World!", 3) + " " + Caesar(Caesar("Hello, World!", 3), -3));
        Console.WriteLine(Compress("aaabccddddde"));
        var text = "the cat and the hat and the bat";
        var freq = text.Split(' ').GroupBy(w => w).OrderByDescending(g => g.Count()).ThenBy(g => g.Key);
        foreach (var g in freq) Console.Write($"{g.Key}={g.Count()} ");
        Console.WriteLine();
        var anagrams = new[] { "listen", "silent", "enlist", "google", "gooegl", "cat" }
            .GroupBy(w => new string(w.OrderBy(c => c).ToArray()))
            .Where(g => g.Count() > 1)
            .Select(g => string.Join("/", g));
        Console.WriteLine(string.Join("; ", anagrams));
        var vowels = text.Count(c => "aeiou".IndexOf(c) >= 0);
        Console.WriteLine(vowels);
        Console.WriteLine(string.Concat(text.Split(' ').Select(w => char.ToUpper(w[0]) + w.Substring(1))));
        var chars = new Dictionary<char, int>();
        foreach (var c in "mississippi") chars[c] = chars.GetValueOrDefault(c) + 1;
        Console.WriteLine(string.Join(",", chars.Select(kv => $"{kv.Key}{kv.Value}")));
    }
}
