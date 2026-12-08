class Point
{
    public int X { get; }
    public Point(int x) { X = x; }
}
class Program
{
    static void Main()
    {
        var p = new Point(1);
        p.X = 5;
    }
}
