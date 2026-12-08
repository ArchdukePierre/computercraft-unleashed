using System;
using System.Collections.Generic;
using System.Linq;

interface IProducer<out T> { T Produce(); }
class Animal { public virtual string Name => "animal"; }
class Cat : Animal { public override string Name => "cat"; }
class CatShelter : IProducer<Cat> { public Cat Produce() => new Cat(); }

class Program
{
    static void PrintAll(IEnumerable<Animal> animals)
    {
        foreach (var a in animals) Console.Write(a.Name + " ");
        Console.WriteLine();
    }

    static void Main()
    {
        IProducer<Animal> p = new CatShelter();
        Console.WriteLine(p.Produce().Name);
        var cats = new List<Cat> { new Cat(), new Cat() };
        PrintAll(cats);
        IEnumerable<object> objs = new List<string> { "a", "b" };
        Console.WriteLine(objs.Count());
        Action<Animal> act = a => Console.WriteLine("acting on " + a.Name);
        Action<Cat> catAct = act;
        catAct(new Cat());
        Func<Cat> make = () => new Cat();
        Func<Animal> makeAnimal = make;
        Console.WriteLine(makeAnimal().Name);
    }
}
