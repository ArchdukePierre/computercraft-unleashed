var c = new Counter();
c.Inc();
Console.WriteLine(c.N);
int z = 0;
Console.WriteLine(10 / z);

class Counter
{
    public int N;
    public void Inc() { N++; }
}
