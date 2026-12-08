package main

import (
	"fmt"
	"time"
)

func main() {
	ds := []time.Duration{0, 1, 1500 * time.Millisecond, 90 * time.Minute, 2*time.Hour + 3*time.Second, 500 * time.Microsecond,
		-time.Second, 36*time.Hour + 12*time.Minute + 30500*time.Millisecond, 999 * time.Nanosecond, 1001 * time.Microsecond}
	for _, d := range ds {
		fmt.Print(d, " ")
	}
	fmt.Println()
	d := 3*time.Hour + 25*time.Minute + 45*time.Second + 500*time.Millisecond
	fmt.Println(d.Hours(), d.Minutes(), d.Seconds(), d.Milliseconds(), int64(d))
	fmt.Println(d.Round(time.Hour), d.Round(time.Minute), d.Truncate(time.Minute), d.Round(0))
	pd, err := time.ParseDuration("1h15m30.5s")
	fmt.Println(pd, err, pd.Seconds())
	_, err = time.ParseDuration("5 minutes")
	fmt.Println(err)
	t := time.Date(2024, time.February, 28, 22, 30, 0, 0, time.UTC)
	t2 := t.Add(3 * time.Hour)
	fmt.Println(t2.Format("2006-01-02 15:04 Mon"), t2.YearDay(), t2.Weekday())
	fmt.Println(t.AddDate(0, 1, 1).Format(time.DateOnly), t.AddDate(1, 0, 1).Format("Jan 2, 2006"))
	t3 := time.Date(2025, 1, 1, 0, 0, 0, 0, time.UTC)
	fmt.Println(t3.Sub(t), t3.Sub(t).Hours(), t3.After(t), t.Before(t3), t.Equal(t))
	fmt.Println(t.Format(time.RFC3339), t.Format("3:04PM"), t.Format("Monday, 02-Jan-06"), t.Unix())
	y, m, dd := t.Date()
	fmt.Println(y, m, dd, t.Month() == time.February, int(m))
	p, err := time.Parse("2006-01-02 15:04", "2023-07-04 09:05")
	fmt.Println(p, err, p.Weekday())
	fmt.Println(time.Duration(1<<62), time.Unix(0, 0).UTC())
}
