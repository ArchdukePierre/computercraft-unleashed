package main

import "fmt"

func bubble(a []int) {
	for i := 0; i < len(a); i++ {
		for j := 0; j < len(a)-1-i; j++ {
			if a[j] > a[j+1] {
				a[j], a[j+1] = a[j+1], a[j]
			}
		}
	}
}

func quick(a []int) []int {
	if len(a) < 2 {
		return a
	}
	pivot := a[0]
	var less, more []int
	for _, v := range a[1:] {
		if v < pivot {
			less = append(less, v)
		} else {
			more = append(more, v)
		}
	}
	return append(append(quick(less), pivot), quick(more)...)
}

func merge(a, b []int) []int {
	out := make([]int, 0, len(a)+len(b))
	i, j := 0, 0
	for i < len(a) && j < len(b) {
		if a[i] <= b[j] {
			out = append(out, a[i])
			i++
		} else {
			out = append(out, b[j])
			j++
		}
	}
	out = append(out, a[i:]...)
	return append(out, b[j:]...)
}

func mergeSort(a []int) []int {
	if len(a) <= 1 {
		return a
	}
	m := len(a) / 2
	return merge(mergeSort(a[:m]), mergeSort(a[m:]))
}

func binarySearch(a []int, x int) int {
	lo, hi := 0, len(a)-1
	for lo <= hi {
		mid := (lo + hi) / 2
		switch {
		case a[mid] == x:
			return mid
		case a[mid] < x:
			lo = mid + 1
		default:
			hi = mid - 1
		}
	}
	return -1
}

func main() {
	data := []int{38, 27, 43, 3, 9, 82, 10}
	b := append([]int(nil), data...)
	bubble(b)
	fmt.Println(b)
	fmt.Println(quick(data))
	fmt.Println(mergeSort(data))
	fmt.Println(data)
	fmt.Println(binarySearch(b, 43), binarySearch(b, 5))
}
