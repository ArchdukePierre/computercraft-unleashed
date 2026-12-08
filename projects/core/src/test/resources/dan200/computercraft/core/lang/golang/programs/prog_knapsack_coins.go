package main

import "fmt"

type item struct {
	name          string
	weight, value int
}

func knapsack(items []item, cap int) (int, []string) {
	n := len(items)
	dp := make([][]int, n+1)
	for i := range dp {
		dp[i] = make([]int, cap+1)
	}
	for i := 1; i <= n; i++ {
		it := items[i-1]
		for w := 0; w <= cap; w++ {
			dp[i][w] = dp[i-1][w]
			if it.weight <= w && dp[i-1][w-it.weight]+it.value > dp[i][w] {
				dp[i][w] = dp[i-1][w-it.weight] + it.value
			}
		}
	}
	var chosen []string
	w := cap
	for i := n; i > 0; i-- {
		if dp[i][w] != dp[i-1][w] {
			chosen = append(chosen, items[i-1].name)
			w -= items[i-1].weight
		}
	}
	return dp[n][cap], chosen
}

func coins(amount int, denoms []int) (int, int) {
	ways := make([]int, amount+1)
	ways[0] = 1
	for _, d := range denoms {
		for a := d; a <= amount; a++ {
			ways[a] += ways[a-d]
		}
	}
	const inf = int(^uint(0) >> 1)
	best := make([]int, amount+1)
	for a := 1; a <= amount; a++ {
		best[a] = inf
		for _, d := range denoms {
			if d <= a && best[a-d] != inf && best[a-d]+1 < best[a] {
				best[a] = best[a-d] + 1
			}
		}
	}
	return ways[amount], best[amount]
}

func main() {
	items := []item{{"map", 9, 150}, {"compass", 13, 35}, {"water", 153, 200}, {"sandwich", 50, 160},
		{"glucose", 15, 60}, {"tin", 68, 45}, {"banana", 27, 60}, {"apple", 39, 40}}
	v, chosen := knapsack(items, 200)
	fmt.Println(v, chosen)
	fmt.Println(coins(100, []int{1, 5, 10, 25, 50}))
	fmt.Println(coins(11, []int{2, 5}))
	fmt.Println(coins(3, []int{2}))
}
