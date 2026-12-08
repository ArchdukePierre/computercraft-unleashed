using System;
using System.Collections.Generic;

interface IAnimal
{
    string Name { get; }
    string Sound();
    string Speak() => $"{Name} says {Sound()}";
}

interface IPet : IAnimal
{
    int Age { get; set; }
}

class Dog : IPet
{
    public string Name { get; }
    public int Age { get; set; }
    public Dog(string name, int age) { Name = name; Age = age; }
    public string Sound() => "Woof";
}

class Cat : IPet
{
    public string Name { get; init; } = "Cat";
    public int Age { get; set; }
    public string Sound() => "Meow";
    public string Speak() => "The cat ignores you";
}

class Program
{
    static void Main()
    {
        var pets = new List<IPet> { new Dog("Rex", 3), new Cat { Name = "Tom", Age = 5 } };
        foreach (IAnimal a in pets) Console.WriteLine(a.Speak());
        foreach (var p in pets)
        {
            p.Age++;
            Console.WriteLine($"{p.Name} is {p.Age}");
        }
        IAnimal x = pets[1];
        Console.WriteLine(x is IPet ? "pet" : "not pet");
        Console.WriteLine(x is Dog d ? d.Name : "not a dog");
    }
}
