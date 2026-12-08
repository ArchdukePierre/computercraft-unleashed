package main

import (
	"encoding/json"
	"fmt"
)

type Item struct {
	ID    int               `json:"id"`
	Name  string            `json:"name"`
	Tags  []string          `json:"tags,omitempty"`
	Price float64           `json:"price"`
	Meta  map[string]string `json:"meta,omitempty"`
	Note  *string           `json:"note"`
	skip  int
	Raw   string `json:"-"`
}

func main() {
	note := "<fragile> & \"heavy\""
	items := []Item{{ID: 1, Name: "box", Tags: []string{"a", "b"}, Price: 1e21, Note: &note},
		{ID: 2, Name: "pin", Price: 0.000001, Meta: map[string]string{"z": "1", "a": "2"}, skip: 3, Raw: "r"}}
	b, err := json.Marshal(items)
	fmt.Println(string(b), err)
	b, _ = json.MarshalIndent(map[string]any{"n": 1.5, "list": []int{1, 2}, "empty": []int{}, "nil": nil}, "", "  ")
	fmt.Println(string(b))
	var back []Item
	err = json.Unmarshal([]byte(`[{"id": 7, "name": "x\u00e9", "tags": ["q"], "price": 2.50, "note": null, "extra": true}]`), &back)
	fmt.Printf("%+v %v %v\n", back[0].Tags, back[0].Note == nil, err)
	fmt.Println(back[0].ID, back[0].Name, back[0].Price)
	var anyv any
	json.Unmarshal([]byte(`{"a": [1, "two", false, null, {"b": 3}], "c": 1e3}`), &anyv)
	m := anyv.(map[string]any)
	fmt.Println(m["c"], m["a"])
	fmt.Printf("%T %T\n", m["c"], m["a"].([]any)[4])
	err = json.Unmarshal([]byte(`{"id": "seven"}`), &back)
	fmt.Println(err)
	err = json.Unmarshal([]byte(`{bad json}`), &anyv)
	fmt.Println(err)
}
