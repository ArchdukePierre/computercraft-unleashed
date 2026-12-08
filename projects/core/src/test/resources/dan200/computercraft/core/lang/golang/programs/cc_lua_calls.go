package main

import (
	"cc/colors"
	"cc/lua"
	"fmt"
)

type Rec struct {
	Name string
	N    int
	tag  string
}

func main() {
	r := lua.Call("math.max", 3, 9, 4)
	fmt.Println(r, r[0].(int)+1)
	fmt.Println(lua.Call("string.rep", "ab", 3)[0])
	fmt.Println(lua.Call("table.concat", []string{"x", "y", "z"}, "-")[0])
	parts := lua.Call("select", 2, "a", "b", "c")
	fmt.Println(len(parts), parts)
	fn := lua.Call("load", "return {1, 2, 3}, {a = 1, b = true}, 2.5, nil, 'str'")[0].(*lua.Object)
	res := fn.Invoke()
	fmt.Printf("%v %T %v %T %v %v %v\n", res[0], res[1], res[1], res[2], res[2], res[3], res[4])
	fmt.Println(lua.Global("math.pi"))
	str := lua.Global("string").(*lua.Object)
	fmt.Println(str.Call("upper", "hi")[0], str.Type())
	f := lua.Call("load", "return function(t) return t.Name .. ':' .. t.N end")[0].(*lua.Object).Invoke()[0].(*lua.Object)
	fmt.Println(f.Invoke(Rec{"rec", 7, "hidden"})[0])
	fmt.Println(colors.Combine(colors.Red, colors.Blue), colors.Test(colors.Combine(colors.Red, colors.Blue), colors.Red), colors.ToBlit(colors.Red), colors.FromBlit("f"))
	defer func() {
		r := recover()
		fmt.Println("recovered:", r)
	}()
	lua.Call("error", "custom failure", 0)
}
