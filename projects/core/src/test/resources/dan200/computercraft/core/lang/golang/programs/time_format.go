package main

import (
	"fmt"
	"time"
)

func main() {
	t := time.Date(2023, time.December, 31, 23, 59, 58, 123456789, time.UTC)
	fmt.Println(t.Format(time.RFC3339), t.Format(time.RFC3339Nano))
	fmt.Println(t.Format("Jan 2, 2006 at 3:04pm (MST)"), t.Format("02/01/06 15:04:05.000"))
	fmt.Println(t.Year(), t.Month(), t.Day(), t.Hour(), t.Minute(), t.Second(), t.Nanosecond(), t.Weekday())
	u := t.Add(2 * time.Second)
	fmt.Println(u.Format(time.DateTime), u.Sub(t), u.After(t), t.Before(u))
	d := u.Sub(t) + 90*time.Minute
	fmt.Println(d, d.Hours(), d.Minutes(), d.Round(time.Hour), d.Truncate(time.Hour))
	next := t.AddDate(0, 1, 1)
	fmt.Println(next.Format(time.DateOnly), next.YearDay())
	fmt.Println(time.Unix(0, 0).UTC().Format(time.ANSIC), time.Unix(1700000000, 0).UTC())
	fmt.Println(time.Duration(1234567890), time.Duration(999), 3*time.Hour+25*time.Second)
}
