using System;

class Base
{
    protected readonly string tag;
    public Base() : this("default") { Console.WriteLine("Base()"); }
    public Base(string tag) { this.tag = tag; Console.WriteLine($"Base({tag})"); }
    public virtual void Hello() => Console.WriteLine("hello from base " + tag);
}

class Middle : Base
{
    public Middle() { Console.WriteLine("Middle()"); }
    public Middle(int n) : base("n" + n) { Console.WriteLine($"Middle({n})"); }
}

class Leaf : Middle
{
    private readonly int x = Init("field initializer");
    public Leaf() : base(5) { Console.WriteLine("Leaf()"); }
    static int Init(string s) { Console.WriteLine(s); return 1; }
    public override void Hello()
    {
        base.Hello();
        Console.WriteLine("and from leaf " + x);
    }
}

class Program
{
    static void Main()
    {
        new Middle();
        Console.WriteLine("--");
        var leaf = new Leaf();
        leaf.Hello();
    }
}
