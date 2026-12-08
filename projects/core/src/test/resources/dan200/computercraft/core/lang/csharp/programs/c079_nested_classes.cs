using System;
using System.Collections.Generic;

class Outer
{
    private int secret = 7;
    public static int Created;

    public class Inner
    {
        private readonly Outer owner;
        public Inner(Outer o) { owner = o; Created++; }
        public int Reveal() => owner.secret * 2;
    }

    public enum Mode { Fast, Slow }

    public struct Pair
    {
        public int A, B;
        public int Sum => A + B;
    }

    public Inner Make() => new Inner(this);
}

class Program
{
    static void Main()
    {
        var o = new Outer();
        var i = o.Make();
        var j = new Outer.Inner(o);
        Console.WriteLine(i.Reveal() + j.Reveal() + " " + Outer.Created);
        var mode = Outer.Mode.Slow;
        Console.WriteLine(mode + " " + (int)mode);
        var p = new Outer.Pair { A = 3, B = 4 };
        Console.WriteLine(p.Sum);
        var list = new List<Outer.Pair> { p, new() { A = 1 } };
        Console.WriteLine(list[1].Sum);
        Console.WriteLine(typeof(Outer.Inner).Name + " " + i.GetType().FullName);
    }
}
