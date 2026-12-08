package main

import (
	"encoding/json"
	"fmt"
	"os"
)

type Address struct {
	Street string `json:"street"`
	City   string `json:"city,omitempty"`
}

type Person struct {
	Name   string         `json:"name"`
	Age    int            `json:"age"`
	Email  string         `json:"email,omitempty"`
	Tags   []string       `json:"tags"`
	Addr   *Address       `json:"address,omitempty"`
	Meta   map[string]int `json:"meta"`
	secret string
	Score  float64 `json:"score"`
	Active bool    `json:"-"`
}

func main() {
	p := Person{Name: "Ann", Age: 30, Tags: []string{"a", "b"}, Addr: &Address{Street: "Main <1>"}, Meta: map[string]int{"z": 1, "a": 2}, Score: 9.5}
	b, err := json.Marshal(p)
	fmt.Println(string(b), err)
	b, _ = json.MarshalIndent(map[string]any{"x": 1, "list": []int{1, 2}, "empty": []int{}, "nested": map[string]bool{}}, "", "  ")
	fmt.Println(string(b))
	var q Person
	err = json.Unmarshal([]byte(`{"name":"Bob","age":41,"tags":["x"],"address":{"street":"S","city":"C"},"meta":{"k":7},"score":1e2,"extra":true}`), &q)
	fmt.Println(err, q.Name, q.Age, q.Tags, q.Addr.City, q.Meta, q.Score)
	var anyv any
	err = json.Unmarshal([]byte(`[1, "two", {"three": 3.5, "n": null}, true]`), &anyv)
	fmt.Println(err, anyv)
	arr := anyv.([]any)
	fmt.Printf("%T %T %T\n", arr[0], arr[2], arr[3])
	err = json.Unmarshal([]byte(`{"name": 5}`), &q)
	fmt.Println(err)
	err = json.Unmarshal([]byte(`{"name": "x",}`), &q)
	fmt.Println(err)
	err = json.Unmarshal([]byte(`[1, 2`), &anyv)
	fmt.Println(err)
	var n int
	err = json.Unmarshal([]byte(`3.5`), &n)
	fmt.Println(err, n)
	b, err = json.Marshal([]any{1.5, 1e21, 0.000001, 1e-7, "é\n\"q\"", nil, []byte("hi")})
	fmt.Println(string(b), err)
	enc := json.NewEncoder(os.Stdout)
	enc.SetIndent("", " ")
	enc.Encode(struct {
		A int
		B []string
	}{1, nil})
	fmt.Println(json.Valid([]byte(`{"a":1}`)), json.Valid([]byte(`{a:1}`)))
	var m map[string][]int
	fmt.Println(json.Unmarshal([]byte(`{"a":[1,2],"b":[]}`), &m), m)
}
