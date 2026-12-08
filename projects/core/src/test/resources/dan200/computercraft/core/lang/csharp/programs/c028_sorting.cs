using System;
using System.Collections.Generic;
using System.Linq;

class Student : IComparable<Student>
{
    public string Name { get; set; } = "";
    public int Grade { get; set; }
    public int CompareTo(Student? other) => other == null ? 1 : Grade.CompareTo(other.Grade);
    public override string ToString() => $"{Name}({Grade})";
}

class ByName : IComparer<Student>
{
    public int Compare(Student? x, Student? y) => string.Compare(x!.Name, y!.Name);
}

class Program
{
    static void Main()
    {
        var students = new List<Student>
        {
            new() { Name = "Zoe", Grade = 88 }, new() { Name = "adam", Grade = 92 },
            new() { Name = "Bea", Grade = 75 }, new() { Name = "carl", Grade = 88 },
            new() { Name = "Dan", Grade = 60 },
        };
        students.Sort();
        Console.WriteLine(string.Join(" ", students));
        students.Sort(new ByName());
        Console.WriteLine(string.Join(" ", students));
        students.Sort((a, b) => b.Grade != a.Grade ? b.Grade - a.Grade : string.CompareOrdinal(a.Name, b.Name));
        Console.WriteLine(string.Join(" ", students));
        var arr = new[] { 5, -2, 9, 0, 3, 3, -7 };
        Array.Sort(arr);
        Console.WriteLine(string.Join(",", arr));
        Array.Reverse(arr);
        Console.WriteLine(string.Join(",", arr));
        var words = new[] { "banana", "Apple", "cherry", "apple", "Banana" };
        Array.Sort(words);
        Console.WriteLine(string.Join(",", words));
        Array.Sort(words, StringComparer.Ordinal);
        Console.WriteLine(string.Join(",", words));
        Console.WriteLine(string.Join(",", words.OrderBy(w => w.Length).ThenByDescending(w => w)));
        Console.WriteLine(Array.IndexOf(arr, 3) + " " + Array.BinarySearch(new[] { 1, 3, 5, 7 }, 5));
    }
}
