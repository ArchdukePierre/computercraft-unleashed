package main

import "fmt"

func main() {
	var board [3][3]rune
	for i := range board {
		for j := range board[i] {
			board[i][j] = '.'
		}
	}
	board[1][1] = 'X'
	board[0][2] = 'O'
	for _, row := range board {
		fmt.Println(string(row[:]))
	}
	copyBoard := board
	copyBoard[2][0] = 'Z'
	fmt.Println(string(board[2][:]), string(copyBoard[2][:]))
	type cell struct{ r, c int }
	moves := [...]cell{{0, 0}, {1, 2}, {2, 1}}
	fmt.Println(len(moves), moves[1], moves == [3]cell{{0, 0}, {1, 2}, {2, 1}})
	sums := [4]int{}
	for i := 0; i < 10; i++ {
		sums[i%4] += i
	}
	fmt.Println(sums, len(sums))
	p := &sums
	p[0] = -1
	fmt.Println(sums[0], (*p)[1])
	for i, v := range p {
		if i == 1 {
			fmt.Println("range over array pointer", v)
		}
	}
}
