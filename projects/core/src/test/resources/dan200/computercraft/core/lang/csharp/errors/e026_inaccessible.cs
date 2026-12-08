class Safe
{
    private int code = 42;
}
class Program
{
    static void Main()
    {
        var s = new Safe();
        System.Console.WriteLine(s.code);
    }
}
