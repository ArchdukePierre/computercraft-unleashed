package main

import "fmt"

func main() {
	const w, h, maxIter = 40, 12, 50
	chars := " .:-=+*#%@"
	for y := 0; y < h; y++ {
		line := make([]byte, w)
		for x := 0; x < w; x++ {
			cr := -2.2 + float64(x)*3.0/float64(w)
			ci := -1.2 + float64(y)*2.4/float64(h)
			zr, zi := 0.0, 0.0
			i := 0
			for ; i < maxIter && zr*zr+zi*zi <= 4; i++ {
				zr, zi = zr*zr-zi*zi+cr, 2*zr*zi+ci
			}
			line[x] = chars[i*(len(chars)-1)/maxIter]
		}
		fmt.Println(string(line))
	}
}
