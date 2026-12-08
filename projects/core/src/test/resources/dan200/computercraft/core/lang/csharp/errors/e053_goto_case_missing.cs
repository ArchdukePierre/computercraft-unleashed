using System;

class Program
{
    static void Main()
    {
        int n = 1;
        switch (n)
        {
            case 1:
                Console.WriteLine("one");
                goto case 5;
            case 2:
                break;
        }
    }
}
