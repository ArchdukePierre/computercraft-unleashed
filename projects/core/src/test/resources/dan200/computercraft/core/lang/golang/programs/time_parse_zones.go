package main

import (
	"errors"
	"fmt"
	"time"
)

func main() {
	cases := [][2]string{
		{time.RFC3339, "2024-03-10T14:05:09Z"},
		{time.RFC3339, "2024-03-10T14:05:09+02:00"},
		{time.RFC3339Nano, "2024-03-10T14:05:09.123456789-07:30"},
		{"2006-01-02 15:04:05", "2023-12-31 23:59:59.5"},
		{time.Kitchen, "3:04PM"},
		{"Jan 2, 2006 at 3:04pm (MST)", "Feb 3, 2013 at 7:54pm (PST)"},
		{"02/01/06", "29/02/24"},
		{"2006-002", "2024-060"},
		{"Monday, January 2, 2006", "Friday, July 4, 2025"},
		{"2006-01-02", "2023-13-01"},
		{"2006-01-02", "2023/01/01"},
		{"2006-01-02", "2023-02-30"},
		{"15:04", "25:00"},
		{"15:04", "09:05 extra"},
		{"2006-01-02", "20x3-01-01"},
		{time.DateTime, "2024-01-15 08:30:00"},
	}
	for _, c := range cases {
		t, err := time.Parse(c[0], c[1])
		if err != nil {
			fmt.Println("error:", err)
			continue
		}
		fmt.Println(t, "|", t.UTC().Format(time.RFC3339Nano), t.Weekday())
	}
	_, err := time.Parse(time.RFC3339, "2024-01-01")
	var pe *time.ParseError
	fmt.Printf("%v %q %q\n", errors.As(err, &pe), pe.LayoutElem, pe.ValueElem)
	var zero time.Time
	fmt.Println(zero, zero.IsZero(), time.Unix(0, 0).IsZero(), zero.Year(), zero.Weekday())
	fmt.Println(time.Unix(0, 0).UTC(), time.Unix(1700000000, 5e8).UTC().Format(time.StampMilli))
	t := time.Date(2024, 3, 10, 14, 5, 9, 0, time.FixedZone("EST", -5*3600))
	fmt.Println(t, t.UTC(), t.Unix())
	y, w := time.Date(2021, 1, 3, 0, 0, 0, 0, time.UTC).ISOWeek()
	fmt.Println(y, w)
	r := time.Date(2024, 3, 10, 14, 37, 29, 999, time.UTC)
	fmt.Println(r.Round(time.Hour), r.Truncate(7*time.Minute), r.Round(10*time.Second).Format(time.TimeOnly))
}
