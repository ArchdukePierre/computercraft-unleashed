using System;

class Animal
{
    public virtual string Name => "animal";
    public string Kind() => "Animal";
    public virtual string Describe() => $"I am {Name}";
}

class Dog : Animal
{
    public override string Name => "dog";
    public new string Kind() => "Dog";
    public override string Describe() => base.Describe() + " and I bark";
}

class Puppy : Dog
{
    public override string Name => "puppy";
    public sealed override string Describe() => "small " + base.Describe();
}

class Program
{
    static void Main()
    {
        Animal a = new Puppy();
        Dog d = (Dog)a;
        Console.WriteLine(a.Describe());
        Console.WriteLine(a.Kind() + " " + d.Kind());
        Console.WriteLine(a.Name);
        Console.WriteLine(a is Dog ? "dog-like" : "other");
        Console.WriteLine(a.GetType().Name);
        Console.WriteLine(new Animal().Describe());
        object o = d;
        Console.WriteLine(o is Animal an && an.Name == "puppy");
        Animal x = a as Dog;
        Console.WriteLine(x != null);
        Console.WriteLine((new Animal() as Dog) == null);
    }
}
