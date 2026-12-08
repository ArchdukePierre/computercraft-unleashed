using System;

class Program
{
    static string Check(object o)
    {
        switch (o)
        {
            case int n when n > 100:
                return "big int";
            case int n:
                return "int " + n;
            case string { Length: 0 }:
                return "empty";
            case string s:
                return "str " + s.ToUpper();
            case double d:
                return "double " + d.ToString("F1");
            case null:
                return "null!";
            default:
                return "other " + o.GetType().Name;
        }
    }

    static void Main()
    {
        foreach (var o in new object[] { 7, 700, "", "hey", 2.25, 'c', true }) Console.WriteLine(Check(o));
        Console.WriteLine(Check(null!));
        int day = 6;
        string kind;
        switch (day)
        {
            case 0:
            case 6:
                kind = "weekend";
                break;
            default:
                kind = "weekday";
                break;
        }
        Console.WriteLine(kind);
    }
}
