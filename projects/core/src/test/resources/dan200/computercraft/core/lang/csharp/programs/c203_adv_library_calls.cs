int[] arr = { 5, 3, 1, 4 };
Console.WriteLine(string.Join(",", arr.Reverse()) + " " + string.Join(",", arr));
int? maybe = null;
Console.WriteLine(maybe.GetValueOrDefault() + " " + maybe.GetValueOrDefault(7));
maybe = 3;
Console.WriteLine(maybe.GetValueOrDefault());
int q = Math.DivRem(17, 5, out int rem);
Console.WriteLine(q + " " + rem + " " + Math.DivRem(-17, 5, out rem) + " " + rem);
var c = Color.Green;
Console.WriteLine(c + "!");
Console.WriteLine("x" + Color.Blue);
Console.WriteLine(Color.Blue + "x" + 1);
string s = "a" + c + Color.Red;
Console.WriteLine(s);

enum Color { Red, Green, Blue }
