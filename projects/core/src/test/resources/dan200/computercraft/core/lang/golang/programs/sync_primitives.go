package main

import (
	"fmt"
	"sync"
	"sync/atomic"
)

type SafeMap struct {
	mu sync.RWMutex
	m  map[string]int
}

func (s *SafeMap) Inc(k string) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.m[k]++
}

func (s *SafeMap) Get(k string) int {
	s.mu.RLock()
	defer s.mu.RUnlock()
	return s.m[k]
}

func main() {
	var once sync.Once
	calls := 0
	for i := 0; i < 3; i++ {
		once.Do(func() { calls++ })
	}
	fmt.Println("once:", calls)

	sm := &SafeMap{m: map[string]int{}}
	var wg sync.WaitGroup
	var total atomic.Int64
	var hits int32
	for i := 0; i < 20; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			sm.Inc([]string{"a", "b"}[i%2])
			total.Add(int64(i))
			atomic.AddInt32(&hits, 1)
		}()
	}
	wg.Wait()
	fmt.Println(sm.Get("a"), sm.Get("b"), total.Load(), atomic.LoadInt32(&hits))

	var flag atomic.Bool
	fmt.Println(flag.CompareAndSwap(false, true), flag.CompareAndSwap(false, true), flag.Load())
	var v atomic.Value
	v.Store([]string{"cfg"})
	fmt.Println(v.Load().([]string)[0])

	results := make([]int, 5)
	var mu sync.Mutex
	cond := sync.NewCond(&mu)
	ready := false
	for i := range results {
		wg.Add(1)
		go func() {
			defer wg.Done()
			mu.Lock()
			for !ready {
				cond.Wait()
			}
			results[i] = i * 10
			mu.Unlock()
		}()
	}
	mu.Lock()
	ready = true
	cond.Broadcast()
	mu.Unlock()
	wg.Wait()
	fmt.Println(results)
	p := sync.Pool{New: func() any { return new(int) }}
	ip := p.Get().(*int)
	*ip = 9
	p.Put(ip)
	fmt.Println(*p.Get().(*int) >= 0)
}
