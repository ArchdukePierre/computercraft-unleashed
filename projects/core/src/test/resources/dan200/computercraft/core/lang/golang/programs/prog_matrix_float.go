package main

import (
	"fmt"
	"math"
)

type Matrix [][]float64

func identity(n int) Matrix {
	m := make(Matrix, n)
	for i := range m {
		m[i] = make([]float64, n)
		m[i][i] = 1
	}
	return m
}

func (a Matrix) Mul(b Matrix) Matrix {
	n, p, q := len(a), len(b), len(b[0])
	out := make(Matrix, n)
	for i := 0; i < n; i++ {
		out[i] = make([]float64, q)
		for j := 0; j < q; j++ {
			s := 0.0
			for k := 0; k < p; k++ {
				s += a[i][k] * b[k][j]
			}
			out[i][j] = s
		}
	}
	return out
}

func (a Matrix) Det() float64 {
	n := len(a)
	m := make(Matrix, n)
	for i := range a {
		m[i] = append([]float64(nil), a[i]...)
	}
	det := 1.0
	for c := 0; c < n; c++ {
		p := c
		for r := c + 1; r < n; r++ {
			if math.Abs(m[r][c]) > math.Abs(m[p][c]) {
				p = r
			}
		}
		if m[p][c] == 0 {
			return 0
		}
		if p != c {
			m[p], m[c] = m[c], m[p]
			det = -det
		}
		det *= m[c][c]
		for r := c + 1; r < n; r++ {
			f := m[r][c] / m[c][c]
			for k := c; k < n; k++ {
				m[r][k] -= f * m[c][k]
			}
		}
	}
	return det
}

func (a Matrix) Inverse2() Matrix {
	d := a[0][0]*a[1][1] - a[0][1]*a[1][0]
	return Matrix{{a[1][1] / d, -a[0][1] / d}, {-a[1][0] / d, a[0][0] / d}}
}

func (a Matrix) String() string {
	s := ""
	for _, row := range a {
		for j, v := range row {
			if j > 0 {
				s += " "
			}
			s += fmt.Sprintf("%7.3f", v)
		}
		s += "\n"
	}
	return s
}

func main() {
	a := Matrix{{2, -1, 0}, {-1, 2, -1}, {0, -1, 2}}
	b := Matrix{{1, 2}, {3, 4}, {5, 6}}
	fmt.Print(a.Mul(b))
	fmt.Print(a.Mul(identity(3)))
	fmt.Printf("%.4f %.4f %v\n", a.Det(), Matrix{{1, 2}, {2, 4}}.Det(), Matrix{{4, 3}, {6, 3}}.Det())
	inv := Matrix{{4, 7}, {2, 6}}.Inverse2()
	fmt.Print(inv)
	fmt.Print(Matrix{{4, 7}, {2, 6}}.Mul(inv))
}
