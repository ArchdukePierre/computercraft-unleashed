using System;

class ValidationException : Exception
{
    public string Field { get; }
    public ValidationException(string field, string message) : base(message) { Field = field; }
}

class Validator
{
    public static void Check(string name, int age)
    {
        if (string.IsNullOrEmpty(name)) throw new ValidationException("name", "Name is required");
        if (age < 0) throw new ValidationException("age", $"Age {age} is negative");
    }
}

class Program
{
    static void Main()
    {
        try { Validator.Check("", 5); }
        catch (ValidationException e) { Console.WriteLine($"{e.Field}: {e.Message}"); }
        Validator.Check("Ann", 30);
        Console.WriteLine("ok");
        Validator.Check("Bob", -2);
    }
}
