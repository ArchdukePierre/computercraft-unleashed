class Program
{
    static void Main()
    {
        int n = 2;
        string s = n switch { 1 => "one", 2 => 2, _ => "many" };
    }
}
