using System;

class Program
{
    static void Main()
    {
        var d = new DateTime(2024, 2, 28, 13, 5, 9);
        Console.WriteLine(d.ToString("yyyy-MM-dd HH:mm:ss"));
        var next = d.AddDays(1);
        Console.WriteLine(next.ToString("yyyy-MM-dd") + " " + next.DayOfWeek + " " + next.DayOfYear);
        Console.WriteLine(d.AddMonths(12).ToString("dd MMM yyyy") + " " + DateTime.IsLeapYear(2024) + " " + DateTime.DaysInMonth(2023, 2));
        var span = new DateTime(2024, 12, 25) - new DateTime(2024, 1, 1);
        Console.WriteLine(span.Days + " " + span.TotalHours);
        var t = TimeSpan.FromMinutes(90.5);
        Console.WriteLine(t + " " + t.Hours + " " + t.Minutes + " " + t.TotalSeconds);
        Console.WriteLine(new TimeSpan(1, 2, 3, 4) + " " + TimeSpan.FromSeconds(1.5));
        Console.WriteLine(d.ToString("h:mm tt") + " " + d.ToShortDateString());
        Console.WriteLine(d < next ? "earlier" : "later");
        Console.WriteLine(d.Year + d.Month + d.Day + d.Hour + d.Minute + d.Second);
    }
}
