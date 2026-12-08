using System;
using System.Collections.Generic;

readonly struct Version : IComparable<Version>
{
    public int Major { get; }
    public int Minor { get; }
    public Version(int major, int minor) { Major = major; Minor = minor; }
    public int CompareTo(Version o) => Major != o.Major ? Major.CompareTo(o.Major) : Minor.CompareTo(o.Minor);
    public static bool operator <(Version a, Version b) => a.CompareTo(b) < 0;
    public static bool operator >(Version a, Version b) => a.CompareTo(b) > 0;
    public static Version Parse(string s)
    {
        var parts = s.Split('.');
        return new Version(int.Parse(parts[0]), int.Parse(parts[1]));
    }
    public override string ToString() => $"v{Major}.{Minor}";
}

class Program
{
    static void Main()
    {
        var versions = new List<Version>();
        foreach (var s in new[] { "1.10", "1.2", "2.0", "0.9", "1.2" }) versions.Add(Version.Parse(s));
        versions.Sort();
        Console.WriteLine(string.Join(" ", versions));
        Console.WriteLine(Version.Parse("1.10") > Version.Parse("1.9"));
        Console.WriteLine(versions[0] < versions[1]);
        Console.WriteLine(versions.BinarySearch(new Version(2, 0)));
    }
}
