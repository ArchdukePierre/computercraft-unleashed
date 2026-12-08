// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
// SPDX-License-Identifier: MPL-2.0
#pragma once
#include <stddef.h>
#include <type_traits>
namespace std {
struct input_iterator_tag {};
struct output_iterator_tag {};
struct forward_iterator_tag : input_iterator_tag {};
struct bidirectional_iterator_tag : forward_iterator_tag {};
struct random_access_iterator_tag : bidirectional_iterator_tag {};
struct contiguous_iterator_tag : random_access_iterator_tag {};

template <class It> struct iterator_traits {
    typedef typename It::difference_type difference_type;
    typedef typename It::value_type value_type;
    typedef typename It::pointer pointer;
    typedef typename It::reference reference;
    typedef typename It::iterator_category iterator_category;
};
template <class T> struct iterator_traits<T*> {
    typedef ptrdiff_t difference_type;
    typedef remove_cv_t<T> value_type;
    typedef T* pointer;
    typedef T& reference;
    typedef random_access_iterator_tag iterator_category;
};

template <class C, class T, class D = ptrdiff_t, class P = T*, class R = T&> struct iterator {
    typedef C iterator_category;
    typedef T value_type;
    typedef D difference_type;
    typedef P pointer;
    typedef R reference;
};

template <class It> constexpr void __advance(It& it, long n, input_iterator_tag) {
    while (n > 0) { ++it; --n; }
}
template <class It> constexpr void __advance(It& it, long n, bidirectional_iterator_tag) {
    if (n > 0) while (n--) ++it;
    else while (n++) --it;
}
template <class It> constexpr void __advance(It& it, long n, random_access_iterator_tag) { it += n; }
template <class It, class D> constexpr void advance(It& it, D n) {
    __advance(it, (long)n, typename iterator_traits<It>::iterator_category());
}
template <class It> constexpr long __distance(It first, It last, input_iterator_tag) {
    long n = 0;
    while (first != last) { ++first; ++n; }
    return n;
}
template <class It> constexpr long __distance(It first, It last, random_access_iterator_tag) { return last - first; }
template <class It> constexpr typename iterator_traits<It>::difference_type distance(It first, It last) {
    return __distance(first, last, typename iterator_traits<It>::iterator_category());
}
template <class It> constexpr It next(It it, typename iterator_traits<It>::difference_type n = 1) {
    std::advance(it, n);
    return it;
}
template <class It> constexpr It prev(It it, typename iterator_traits<It>::difference_type n = 1) {
    std::advance(it, -n);
    return it;
}

template <class It> class reverse_iterator {
protected:
    It current;
public:
    typedef It iterator_type;
    typedef typename iterator_traits<It>::iterator_category iterator_category;
    typedef typename iterator_traits<It>::value_type value_type;
    typedef typename iterator_traits<It>::difference_type difference_type;
    typedef typename iterator_traits<It>::pointer pointer;
    typedef typename iterator_traits<It>::reference reference;
    constexpr reverse_iterator() : current() {}
    constexpr explicit reverse_iterator(It x) : current(x) {}
    template <class U> constexpr reverse_iterator(const reverse_iterator<U>& o) : current(o.base()) {}
    constexpr It base() const { return current; }
    constexpr reference operator*() const {
        It tmp = current;
        return *--tmp;
    }
    constexpr pointer operator->() const {
        It tmp = current;
        --tmp;
        return &*tmp;
    }
    constexpr reverse_iterator& operator++() {
        --current;
        return *this;
    }
    constexpr reverse_iterator operator++(int) {
        reverse_iterator tmp = *this;
        --current;
        return tmp;
    }
    constexpr reverse_iterator& operator--() {
        ++current;
        return *this;
    }
    constexpr reverse_iterator operator--(int) {
        reverse_iterator tmp = *this;
        ++current;
        return tmp;
    }
    constexpr reverse_iterator operator+(difference_type n) const { return reverse_iterator(current - n); }
    constexpr reverse_iterator operator-(difference_type n) const { return reverse_iterator(current + n); }
    constexpr reverse_iterator& operator+=(difference_type n) {
        current -= n;
        return *this;
    }
    constexpr reverse_iterator& operator-=(difference_type n) {
        current += n;
        return *this;
    }
    constexpr reference operator[](difference_type n) const { return *(*this + n); }
};
template <class A, class B> constexpr bool operator==(const reverse_iterator<A>& a, const reverse_iterator<B>& b) { return a.base() == b.base(); }
template <class A, class B> constexpr bool operator!=(const reverse_iterator<A>& a, const reverse_iterator<B>& b) { return a.base() != b.base(); }
template <class A, class B> constexpr bool operator<(const reverse_iterator<A>& a, const reverse_iterator<B>& b) { return b.base() < a.base(); }
template <class A, class B> constexpr bool operator>(const reverse_iterator<A>& a, const reverse_iterator<B>& b) { return b.base() > a.base(); }
template <class A, class B> constexpr bool operator<=(const reverse_iterator<A>& a, const reverse_iterator<B>& b) { return b.base() <= a.base(); }
template <class A, class B> constexpr bool operator>=(const reverse_iterator<A>& a, const reverse_iterator<B>& b) { return b.base() >= a.base(); }
template <class A, class B> constexpr long operator-(const reverse_iterator<A>& a, const reverse_iterator<B>& b) { return b.base() - a.base(); }
template <class It> constexpr reverse_iterator<It> operator+(long n, const reverse_iterator<It>& r) { return r + n; }
template <class It> constexpr reverse_iterator<It> make_reverse_iterator(It it) { return reverse_iterator<It>(it); }

template <class C> constexpr auto begin(C& c) -> decltype(c.begin()) { return c.begin(); }
template <class C> constexpr auto begin(const C& c) -> decltype(c.begin()) { return c.begin(); }
template <class C> constexpr auto end(C& c) -> decltype(c.end()) { return c.end(); }
template <class C> constexpr auto end(const C& c) -> decltype(c.end()) { return c.end(); }
template <class T, size_t N> constexpr T* begin(T (&a)[N]) noexcept { return a; }
template <class T, size_t N> constexpr T* end(T (&a)[N]) noexcept { return a + N; }
template <class C> constexpr auto cbegin(const C& c) -> decltype(c.begin()) { return c.begin(); }
template <class C> constexpr auto cend(const C& c) -> decltype(c.end()) { return c.end(); }
template <class C> constexpr auto rbegin(C& c) -> decltype(c.rbegin()) { return c.rbegin(); }
template <class C> constexpr auto rend(C& c) -> decltype(c.rend()) { return c.rend(); }
template <class C> constexpr auto size(const C& c) -> decltype(c.size()) { return c.size(); }
template <class T, size_t N> constexpr size_t size(const T (&)[N]) noexcept { return N; }
template <class C> constexpr long ssize(const C& c) { return (long)c.size(); }
template <class C> constexpr auto empty(const C& c) -> decltype(c.empty()) { return c.empty(); }
template <class T, size_t N> constexpr bool empty(const T (&)[N]) noexcept { return false; }
template <class C> constexpr auto data(C& c) -> decltype(c.data()) { return c.data(); }
template <class T, size_t N> constexpr T* data(T (&a)[N]) noexcept { return a; }
template <class C> class back_insert_iterator {
protected:
    C* container;
public:
    typedef output_iterator_tag iterator_category;
    typedef void value_type;
    typedef ptrdiff_t difference_type;
    typedef void pointer;
    typedef void reference;
    typedef C container_type;
    explicit back_insert_iterator(C& c) : container(&c) {}
    back_insert_iterator& operator=(const typename C::value_type& v) {
        container->push_back(v);
        return *this;
    }
    back_insert_iterator& operator=(typename C::value_type&& v) {
        container->push_back(std::move(v));
        return *this;
    }
    back_insert_iterator& operator*() { return *this; }
    back_insert_iterator& operator++() { return *this; }
    back_insert_iterator operator++(int) { return *this; }
};
template <class C> back_insert_iterator<C> back_inserter(C& c) { return back_insert_iterator<C>(c); }

template <class C> class front_insert_iterator {
protected:
    C* container;
public:
    typedef output_iterator_tag iterator_category;
    typedef void value_type;
    typedef ptrdiff_t difference_type;
    typedef void pointer;
    typedef void reference;
    typedef C container_type;
    explicit front_insert_iterator(C& c) : container(&c) {}
    front_insert_iterator& operator=(const typename C::value_type& v) {
        container->push_front(v);
        return *this;
    }
    front_insert_iterator& operator=(typename C::value_type&& v) {
        container->push_front(std::move(v));
        return *this;
    }
    front_insert_iterator& operator*() { return *this; }
    front_insert_iterator& operator++() { return *this; }
    front_insert_iterator operator++(int) { return *this; }
};
template <class C> front_insert_iterator<C> front_inserter(C& c) { return front_insert_iterator<C>(c); }

template <class C> class insert_iterator {
protected:
    C* container;
    typename C::iterator iter;
public:
    typedef output_iterator_tag iterator_category;
    typedef void value_type;
    typedef ptrdiff_t difference_type;
    typedef void pointer;
    typedef void reference;
    typedef C container_type;
    insert_iterator(C& c, typename C::iterator i) : container(&c), iter(i) {}
    insert_iterator& operator=(const typename C::value_type& v) {
        iter = container->insert(iter, v);
        ++iter;
        return *this;
    }
    insert_iterator& operator=(typename C::value_type&& v) {
        iter = container->insert(iter, std::move(v));
        ++iter;
        return *this;
    }
    insert_iterator& operator*() { return *this; }
    insert_iterator& operator++() { return *this; }
    insert_iterator& operator++(int) { return *this; }
};
template <class C> insert_iterator<C> inserter(C& c, typename C::iterator i) { return insert_iterator<C>(c, i); }

template <class It> class move_iterator {
    It _M_current;
public:
    typedef It iterator_type;
    typedef typename iterator_traits<It>::iterator_category iterator_category;
    typedef typename iterator_traits<It>::value_type value_type;
    typedef typename iterator_traits<It>::difference_type difference_type;
    typedef It pointer;
    typedef value_type&& reference;
    constexpr move_iterator() : _M_current() {}
    constexpr explicit move_iterator(It i) : _M_current(i) {}
    constexpr It base() const { return _M_current; }
    constexpr reference operator*() const { return static_cast<reference>(*_M_current); }
    constexpr It operator->() const { return _M_current; }
    constexpr move_iterator& operator++() {
        ++_M_current;
        return *this;
    }
    constexpr move_iterator operator++(int) {
        move_iterator t = *this;
        ++_M_current;
        return t;
    }
    constexpr move_iterator& operator--() {
        --_M_current;
        return *this;
    }
    constexpr move_iterator operator--(int) {
        move_iterator t = *this;
        --_M_current;
        return t;
    }
    constexpr move_iterator operator+(difference_type n) const { return move_iterator(_M_current + n); }
    constexpr move_iterator operator-(difference_type n) const { return move_iterator(_M_current - n); }
    constexpr move_iterator& operator+=(difference_type n) {
        _M_current += n;
        return *this;
    }
    constexpr move_iterator& operator-=(difference_type n) {
        _M_current -= n;
        return *this;
    }
    constexpr reference operator[](difference_type n) const { return std::move(_M_current[n]); }
};
template <class A, class B> constexpr bool operator==(const move_iterator<A>& a, const move_iterator<B>& b) { return a.base() == b.base(); }
template <class A, class B> constexpr bool operator!=(const move_iterator<A>& a, const move_iterator<B>& b) { return a.base() != b.base(); }
template <class A, class B> constexpr bool operator<(const move_iterator<A>& a, const move_iterator<B>& b) { return a.base() < b.base(); }
template <class A, class B> constexpr auto operator-(const move_iterator<A>& a, const move_iterator<B>& b) -> decltype(a.base() - b.base()) { return a.base() - b.base(); }
template <class It> constexpr move_iterator<It> make_move_iterator(It i) { return move_iterator<It>(i); }
}
