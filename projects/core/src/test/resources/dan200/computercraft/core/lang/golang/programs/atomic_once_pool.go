package main

import (
	"fmt"
	"sync"
	"sync/atomic"
)

func main() {
	var n int64
	var wg sync.WaitGroup
	for i := 0; i < 50; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			atomic.AddInt64(&n, 2)
		}()
	}
	wg.Wait()
	fmt.Println(atomic.LoadInt64(&n))
	var flag int32
	fmt.Println(atomic.CompareAndSwapInt32(&flag, 0, 1), atomic.CompareAndSwapInt32(&flag, 0, 1), flag)
	var c atomic.Int64
	c.Add(5)
	c.Store(c.Load() * 3)
	fmt.Println(c.Load(), c.Swap(1), c.Load())
	var b atomic.Bool
	b.Store(true)
	fmt.Println(b.Load())
	var v atomic.Value
	v.Store("config-1")
	fmt.Println(v.Load().(string))
	var once sync.Once
	count := 0
	for i := 0; i < 3; i++ {
		once.Do(func() { count++ })
	}
	fmt.Println(count)
	get := sync.OnceValue(func() int {
		fmt.Println("computing")
		return 42
	})
	fmt.Println(get(), get())
	pool := sync.Pool{New: func() any { return new([]byte) }}
	p := pool.Get().(*[]byte)
	*p = append(*p, 'x')
	pool.Put(p)
	q := pool.Get().(*[]byte)
	fmt.Println(len(*q))
	var m sync.Map
	m.Store("a", 1)
	m.Store("b", 2)
	val, ok := m.Load("a")
	fmt.Println(val, ok)
	actual, loaded := m.LoadOrStore("a", 9)
	fmt.Println(actual, loaded)
	m.Delete("a")
	_, ok = m.Load("a")
	fmt.Println(ok)
}
