package main

import "fmt"

type T struct {
	A int
	B string
	C []int
	D map[string]int
	E *int
}

func main() {
	fmt.Printf("%d %5d %-5d| %05d %x %X %o %b %c %U\n", 42, 42, 42, 42, 255, 255, 8, 5, 'G', 'G')
	fmt.Printf("%f %.2f %8.3f %e %E %g %G\n", 3.14159, 3.14159, 3.14159, 1234.5678, 1234.5678, 0.000012345, 1e21)
	fmt.Printf("%s %q %v %10s|%-10s| %x\n", "go", "go", "go", "go", "go", "go")
	fmt.Printf("%t %v %p\n", true, false, nil)
	fmt.Printf("%v %+d %+d % d\n", -7, 7, -7, 7)
	fmt.Printf("%08.3f %+.1e %x\n", -3.5, 12345.678, -255)
	fmt.Printf("%#x %#o %#b %#q\n", 255, 8, 5, "hi")
	fmt.Printf("%3c|%-3c|\n", 'a', 'b')
	fmt.Printf("%v %d\n", []int{1, 2}, []int{1, 2})
	fmt.Printf("%v %v\n", [2]bool{true, false}, map[string]int{"z": 1, "a": 2})
	x := 5
	t := T{1, "s", []int{3}, map[string]int{"k": 1}, nil}
	fmt.Printf("%v\n%+v\n", t, t)
	fmt.Printf("%T %T %T %T\n", x, &x, t.C, t.D)
	fmt.Printf("%6.2f%%\n", 12.3456)
	fmt.Printf("%d %s\n", "str", 5)
	fmt.Printf("%d\n")
	fmt.Printf("%d %d\n", 1, 2, 3)
	fmt.Printf("%!\n")
	fmt.Printf("%*d|%-*d|\n", 5, 1, 4, 2)
	fmt.Printf("%[2]d %[1]d\n", 10, 20)
	fmt.Printf("%v %v\n", int8(-5), uint8(200))
	fmt.Printf("%x %X\n", "hello", []byte{1, 171})
	fmt.Printf("%q %q\n", 'x', '\n')
	fmt.Printf("%.3s|%.10s|\n", "abcdef", "ab")
	fmt.Printf("%5.1f|%-8.2e|\n", 9.96, 0.00123)
	fmt.Printf("%v %v %v\n", 1e6, 1e-7, 123456789.0)
	fmt.Printf("%v %v\n", float32(0.1), 2.5e-5)
	fmt.Printf("%g %g %g\n", 100000.0, 1000000.0, 0.0001)
	fmt.Printf("%v|%s|%d\n", nil, nil, nil)
	var ip *int
	fmt.Printf("%v\n", ip)
	fmt.Printf("%v %v\n", struct{}{}, [0]int{})
	fmt.Printf("%08b %o %O\n", 5, 64, 64)
	fmt.Printf("%.0f %.0f %.0f %.0f\n", 0.5, 1.5, 2.5, 3.5)
	fmt.Printf("%.1f %.1f %.2f\n", 0.05, 0.15, 1.005)
	fmt.Printf("%t\n", 1)
	fmt.Println(fmt.Sprintf("%v", []string{"a b", "c"}), fmt.Sprintf("%q", []string{"a b", "c"}))
	fmt.Printf("%v %v\n", complex(1, 2), complex(-1.5, -0.5))
	fmt.Printf("%x\n", 3.5)
	fmt.Printf("%6.3v|%-6v|\n", 3.14159, 42)
	fmt.Printf("% x\n", "abc")
	fmt.Printf("%U %#U\n", 0x1F600, 'A')
}
