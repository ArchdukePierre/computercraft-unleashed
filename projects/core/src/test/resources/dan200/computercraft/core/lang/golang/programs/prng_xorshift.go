package main

import "fmt"

type Rng struct{ state uint64 }

func (r *Rng) Next() uint64 {
	x := r.state
	x ^= x >> 12
	x ^= x << 25
	x ^= x >> 27
	r.state = x
	return x * 0x2545F4914F6CDD1D
}

func (r *Rng) Intn(n int) int { return int(r.Next() % uint64(n)) }

func (r *Rng) Float() float64 { return float64(r.Next()>>11) / (1 << 53) }

func main() {
	r := &Rng{state: 88172645463325252}
	for i := 0; i < 4; i++ {
		fmt.Println(r.Next())
	}
	counts := make([]int, 6)
	for i := 0; i < 600; i++ {
		counts[r.Intn(6)]++
	}
	fmt.Println(counts)
	fmt.Printf("%.6f %.6f\n", r.Float(), r.Float())
	var s uint64 = 1
	for i := 0; i < 70; i++ {
		s = s*6364136223846793005 + 1442695040888963407
	}
	fmt.Println(s, int64(s), uint32(s), int8(s))
}
