// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
// SPDX-License-Identifier: MPL-2.0
#pragma once
#include <bits/stl_algobase.h>
#include <stddef.h>
#include <stdlib.h>
#include <utility>
#include <initializer_list>
#include <functional>
#include <bits/iterator_base.h>
#include <stdexcept>
namespace std {
struct _Rb_tree_node_base {
    bool _M_black;
    _Rb_tree_node_base* _M_parent;
    _Rb_tree_node_base* _M_left;
    _Rb_tree_node_base* _M_right;
};
inline _Rb_tree_node_base* _Rb_tree_increment(_Rb_tree_node_base* x) {
    if (x->_M_right != nullptr) {
        x = x->_M_right;
        while (x->_M_left != nullptr) x = x->_M_left;
    } else {
        _Rb_tree_node_base* y = x->_M_parent;
        while (x == y->_M_right) {
            x = y;
            y = y->_M_parent;
        }
        if (x->_M_right != y) x = y;
    }
    return x;
}
inline _Rb_tree_node_base* _Rb_tree_decrement(_Rb_tree_node_base* x) {
    if (!x->_M_black && x->_M_parent->_M_parent == x) {
        x = x->_M_right;
    } else if (x->_M_left != nullptr) {
        _Rb_tree_node_base* y = x->_M_left;
        while (y->_M_right != nullptr) y = y->_M_right;
        x = y;
    } else {
        _Rb_tree_node_base* y = x->_M_parent;
        while (x == y->_M_left) {
            x = y;
            y = y->_M_parent;
        }
        x = y;
    }
    return x;
}
inline void _Rb_tree_rotate_left(_Rb_tree_node_base* x, _Rb_tree_node_base*& root) {
    _Rb_tree_node_base* y = x->_M_right;
    x->_M_right = y->_M_left;
    if (y->_M_left != nullptr) y->_M_left->_M_parent = x;
    y->_M_parent = x->_M_parent;
    if (x == root) root = y;
    else if (x == x->_M_parent->_M_left) x->_M_parent->_M_left = y;
    else x->_M_parent->_M_right = y;
    y->_M_left = x;
    x->_M_parent = y;
}
inline void _Rb_tree_rotate_right(_Rb_tree_node_base* x, _Rb_tree_node_base*& root) {
    _Rb_tree_node_base* y = x->_M_left;
    x->_M_left = y->_M_right;
    if (y->_M_right != nullptr) y->_M_right->_M_parent = x;
    y->_M_parent = x->_M_parent;
    if (x == root) root = y;
    else if (x == x->_M_parent->_M_right) x->_M_parent->_M_right = y;
    else x->_M_parent->_M_left = y;
    y->_M_right = x;
    x->_M_parent = y;
}
inline void _Rb_tree_insert_and_rebalance(bool insert_left, _Rb_tree_node_base* x, _Rb_tree_node_base* p, _Rb_tree_node_base& header) {
    _Rb_tree_node_base*& root = header._M_parent;
    x->_M_parent = p;
    x->_M_left = nullptr;
    x->_M_right = nullptr;
    x->_M_black = false;
    if (insert_left) {
        p->_M_left = x;
        if (p == &header) {
            header._M_parent = x;
            header._M_right = x;
        } else if (p == header._M_left) {
            header._M_left = x;
        }
    } else {
        p->_M_right = x;
        if (p == header._M_right) header._M_right = x;
    }
    while (x != root && !x->_M_parent->_M_black) {
        _Rb_tree_node_base* const xpp = x->_M_parent->_M_parent;
        if (x->_M_parent == xpp->_M_left) {
            _Rb_tree_node_base* const y = xpp->_M_right;
            if (y && !y->_M_black) {
                x->_M_parent->_M_black = true;
                y->_M_black = true;
                xpp->_M_black = false;
                x = xpp;
            } else {
                if (x == x->_M_parent->_M_right) {
                    x = x->_M_parent;
                    _Rb_tree_rotate_left(x, root);
                }
                x->_M_parent->_M_black = true;
                xpp->_M_black = false;
                _Rb_tree_rotate_right(xpp, root);
            }
        } else {
            _Rb_tree_node_base* const y = xpp->_M_left;
            if (y && !y->_M_black) {
                x->_M_parent->_M_black = true;
                y->_M_black = true;
                xpp->_M_black = false;
                x = xpp;
            } else {
                if (x == x->_M_parent->_M_left) {
                    x = x->_M_parent;
                    _Rb_tree_rotate_right(x, root);
                }
                x->_M_parent->_M_black = true;
                xpp->_M_black = false;
                _Rb_tree_rotate_left(xpp, root);
            }
        }
    }
    root->_M_black = true;
}
inline _Rb_tree_node_base* _Rb_tree_rebalance_for_erase(_Rb_tree_node_base* z, _Rb_tree_node_base& header) {
    _Rb_tree_node_base*& root = header._M_parent;
    _Rb_tree_node_base*& leftmost = header._M_left;
    _Rb_tree_node_base*& rightmost = header._M_right;
    _Rb_tree_node_base* y = z;
    _Rb_tree_node_base* x = nullptr;
    _Rb_tree_node_base* x_parent = nullptr;
    if (y->_M_left == nullptr) {
        x = y->_M_right;
    } else if (y->_M_right == nullptr) {
        x = y->_M_left;
    } else {
        y = y->_M_right;
        while (y->_M_left != nullptr) y = y->_M_left;
        x = y->_M_right;
    }
    if (y != z) {
        z->_M_left->_M_parent = y;
        y->_M_left = z->_M_left;
        if (y != z->_M_right) {
            x_parent = y->_M_parent;
            if (x) x->_M_parent = y->_M_parent;
            y->_M_parent->_M_left = x;
            y->_M_right = z->_M_right;
            z->_M_right->_M_parent = y;
        } else {
            x_parent = y;
        }
        if (root == z) root = y;
        else if (z->_M_parent->_M_left == z) z->_M_parent->_M_left = y;
        else z->_M_parent->_M_right = y;
        y->_M_parent = z->_M_parent;
        bool c = y->_M_black;
        y->_M_black = z->_M_black;
        z->_M_black = c;
        y = z;
    } else {
        x_parent = y->_M_parent;
        if (x) x->_M_parent = y->_M_parent;
        if (root == z) root = x;
        else if (z->_M_parent->_M_left == z) z->_M_parent->_M_left = x;
        else z->_M_parent->_M_right = x;
        if (leftmost == z) {
            if (z->_M_right == nullptr) {
                leftmost = z->_M_parent;
            } else {
                _Rb_tree_node_base* m = x;
                while (m->_M_left != nullptr) m = m->_M_left;
                leftmost = m;
            }
        }
        if (rightmost == z) {
            if (z->_M_left == nullptr) {
                rightmost = z->_M_parent;
            } else {
                _Rb_tree_node_base* m = x;
                while (m->_M_right != nullptr) m = m->_M_right;
                rightmost = m;
            }
        }
    }
    if (y->_M_black) {
        while (x != root && (x == nullptr || x->_M_black)) {
            if (x == x_parent->_M_left) {
                _Rb_tree_node_base* w = x_parent->_M_right;
                if (!w->_M_black) {
                    w->_M_black = true;
                    x_parent->_M_black = false;
                    _Rb_tree_rotate_left(x_parent, root);
                    w = x_parent->_M_right;
                }
                if ((w->_M_left == nullptr || w->_M_left->_M_black) && (w->_M_right == nullptr || w->_M_right->_M_black)) {
                    w->_M_black = false;
                    x = x_parent;
                    x_parent = x_parent->_M_parent;
                } else {
                    if (w->_M_right == nullptr || w->_M_right->_M_black) {
                        w->_M_left->_M_black = true;
                        w->_M_black = false;
                        _Rb_tree_rotate_right(w, root);
                        w = x_parent->_M_right;
                    }
                    w->_M_black = x_parent->_M_black;
                    x_parent->_M_black = true;
                    if (w->_M_right) w->_M_right->_M_black = true;
                    _Rb_tree_rotate_left(x_parent, root);
                    break;
                }
            } else {
                _Rb_tree_node_base* w = x_parent->_M_left;
                if (!w->_M_black) {
                    w->_M_black = true;
                    x_parent->_M_black = false;
                    _Rb_tree_rotate_right(x_parent, root);
                    w = x_parent->_M_left;
                }
                if ((w->_M_right == nullptr || w->_M_right->_M_black) && (w->_M_left == nullptr || w->_M_left->_M_black)) {
                    w->_M_black = false;
                    x = x_parent;
                    x_parent = x_parent->_M_parent;
                } else {
                    if (w->_M_left == nullptr || w->_M_left->_M_black) {
                        w->_M_right->_M_black = true;
                        w->_M_black = false;
                        _Rb_tree_rotate_left(w, root);
                        w = x_parent->_M_left;
                    }
                    w->_M_black = x_parent->_M_black;
                    x_parent->_M_black = true;
                    if (w->_M_left) w->_M_left->_M_black = true;
                    _Rb_tree_rotate_right(x_parent, root);
                    break;
                }
            }
        }
        if (x) x->_M_black = true;
    }
    return y;
}

struct _Identity {
    template <class T> const T& operator()(const T& v) const { return v; }
};
struct _Select1st {
    template <class P> const typename P::first_type& operator()(const P& p) const { return p.first; }
};

template <class Val> struct _Rb_tree_node : _Rb_tree_node_base {
    Val _M_value;
};

template <class Val> struct _Rb_tree_iterator {
    typedef Val value_type;
    typedef Val& reference;
    typedef Val* pointer;
    typedef bidirectional_iterator_tag iterator_category;
    typedef ptrdiff_t difference_type;
    _Rb_tree_node_base* _M_node;
    _Rb_tree_iterator() : _M_node(nullptr) {}
    explicit _Rb_tree_iterator(_Rb_tree_node_base* n) : _M_node(n) {}
    Val& operator*() const { return static_cast<_Rb_tree_node<Val>*>(_M_node)->_M_value; }
    Val* operator->() const { return &static_cast<_Rb_tree_node<Val>*>(_M_node)->_M_value; }
    _Rb_tree_iterator& operator++() {
        _M_node = _Rb_tree_increment(_M_node);
        return *this;
    }
    _Rb_tree_iterator operator++(int) {
        _Rb_tree_iterator t = *this;
        _M_node = _Rb_tree_increment(_M_node);
        return t;
    }
    _Rb_tree_iterator& operator--() {
        _M_node = _Rb_tree_decrement(_M_node);
        return *this;
    }
    _Rb_tree_iterator operator--(int) {
        _Rb_tree_iterator t = *this;
        _M_node = _Rb_tree_decrement(_M_node);
        return t;
    }
    friend bool operator==(const _Rb_tree_iterator& a, const _Rb_tree_iterator& b) { return a._M_node == b._M_node; }
    friend bool operator!=(const _Rb_tree_iterator& a, const _Rb_tree_iterator& b) { return a._M_node != b._M_node; }
};
template <class Val> struct _Rb_tree_const_iterator {
    typedef Val value_type;
    typedef const Val& reference;
    typedef const Val* pointer;
    typedef bidirectional_iterator_tag iterator_category;
    typedef ptrdiff_t difference_type;
    _Rb_tree_node_base* _M_node;
    _Rb_tree_const_iterator() : _M_node(nullptr) {}
    explicit _Rb_tree_const_iterator(_Rb_tree_node_base* n) : _M_node(n) {}
    _Rb_tree_const_iterator(const _Rb_tree_iterator<Val>& it) : _M_node(it._M_node) {}
    const Val& operator*() const { return static_cast<_Rb_tree_node<Val>*>(_M_node)->_M_value; }
    const Val* operator->() const { return &static_cast<_Rb_tree_node<Val>*>(_M_node)->_M_value; }
    _Rb_tree_const_iterator& operator++() {
        _M_node = _Rb_tree_increment(_M_node);
        return *this;
    }
    _Rb_tree_const_iterator operator++(int) {
        _Rb_tree_const_iterator t = *this;
        _M_node = _Rb_tree_increment(_M_node);
        return t;
    }
    _Rb_tree_const_iterator& operator--() {
        _M_node = _Rb_tree_decrement(_M_node);
        return *this;
    }
    _Rb_tree_const_iterator operator--(int) {
        _Rb_tree_const_iterator t = *this;
        _M_node = _Rb_tree_decrement(_M_node);
        return t;
    }
    _Rb_tree_iterator<Val> _M_const_cast() const { return _Rb_tree_iterator<Val>(_M_node); }
    friend bool operator==(const _Rb_tree_const_iterator& a, const _Rb_tree_const_iterator& b) { return a._M_node == b._M_node; }
    friend bool operator!=(const _Rb_tree_const_iterator& a, const _Rb_tree_const_iterator& b) { return a._M_node != b._M_node; }
};

template <class Key, class Val, class KeyOfValue, class Compare> class _Rb_tree {
    typedef _Rb_tree_node<Val> _Node;
public:
    typedef _Rb_tree_iterator<Val> iterator;
    typedef _Rb_tree_const_iterator<Val> const_iterator;
    _Rb_tree_node_base _M_header;
    size_t _M_count;
    Compare _M_cmp;

    void _M_reset() {
        _M_header._M_black = false;
        _M_header._M_parent = nullptr;
        _M_header._M_left = &_M_header;
        _M_header._M_right = &_M_header;
        _M_count = 0;
    }
    static const Key& _S_key(_Rb_tree_node_base* n) { return KeyOfValue()(static_cast<_Node*>(n)->_M_value); }
    template <class... A> static _Node* _M_create(A&&... a) {
        _Node* n = (_Node*)malloc(sizeof(_Node));
        ::new ((void*)&n->_M_value) Val(std::forward<A>(a)...);
        return n;
    }
    static void _M_drop(_Rb_tree_node_base* n) {
        static_cast<_Node*>(n)->_M_value.~Val();
        free(n);
    }
    void _M_erase_subtree(_Rb_tree_node_base* x) {
        while (x != nullptr) {
            _M_erase_subtree(x->_M_right);
            _Rb_tree_node_base* y = x->_M_left;
            _M_drop(x);
            x = y;
        }
    }
    _Rb_tree_node_base* _M_copy(_Rb_tree_node_base* x, _Rb_tree_node_base* p) {
        _Node* top = _M_create(static_cast<_Node*>(x)->_M_value);
        top->_M_black = x->_M_black;
        top->_M_left = nullptr;
        top->_M_right = nullptr;
        top->_M_parent = p;
        if (x->_M_right) top->_M_right = _M_copy(x->_M_right, top);
        p = top;
        x = x->_M_left;
        while (x != nullptr) {
            _Node* y = _M_create(static_cast<_Node*>(x)->_M_value);
            y->_M_black = x->_M_black;
            y->_M_left = nullptr;
            y->_M_right = nullptr;
            p->_M_left = y;
            y->_M_parent = p;
            if (x->_M_right) y->_M_right = _M_copy(x->_M_right, y);
            p = y;
            x = x->_M_left;
        }
        return top;
    }
    void _M_copy_from(const _Rb_tree& o) {
        if (o._M_header._M_parent != nullptr) {
            _M_header._M_parent = _M_copy(o._M_header._M_parent, &_M_header);
            _Rb_tree_node_base* l = _M_header._M_parent;
            while (l->_M_left) l = l->_M_left;
            _Rb_tree_node_base* r = _M_header._M_parent;
            while (r->_M_right) r = r->_M_right;
            _M_header._M_left = l;
            _M_header._M_right = r;
            _M_count = o._M_count;
        }
    }
    void _M_move_from(_Rb_tree& o) {
        if (o._M_header._M_parent != nullptr) {
            _M_header._M_parent = o._M_header._M_parent;
            _M_header._M_left = o._M_header._M_left;
            _M_header._M_right = o._M_header._M_right;
            _M_header._M_parent->_M_parent = &_M_header;
            _M_count = o._M_count;
            o._M_reset();
        }
    }

    _Rb_tree() : _M_cmp() { _M_reset(); }
    explicit _Rb_tree(const Compare& c) : _M_cmp(c) { _M_reset(); }
    _Rb_tree(const _Rb_tree& o) : _M_cmp(o._M_cmp) {
        _M_reset();
        _M_copy_from(o);
    }
    _Rb_tree(_Rb_tree&& o) noexcept : _M_cmp(o._M_cmp) {
        _M_reset();
        _M_move_from(o);
    }
    ~_Rb_tree() { _M_erase_subtree(_M_header._M_parent); }
    _Rb_tree& operator=(const _Rb_tree& o) {
        if (this != &o) {
            clear();
            _M_cmp = o._M_cmp;
            _M_copy_from(o);
        }
        return *this;
    }
    _Rb_tree& operator=(_Rb_tree&& o) noexcept {
        if (this != &o) {
            clear();
            _M_cmp = o._M_cmp;
            _M_move_from(o);
        }
        return *this;
    }
    void clear() {
        _M_erase_subtree(_M_header._M_parent);
        _M_reset();
    }
    size_t size() const { return _M_count; }
    bool empty() const { return _M_count == 0; }
    iterator begin() { return iterator(_M_header._M_left); }
    const_iterator begin() const { return const_iterator(_M_header._M_left); }
    iterator end() { return iterator(&_M_header); }
    const_iterator end() const { return const_iterator(const_cast<_Rb_tree_node_base*>(&_M_header)); }
    void swap(_Rb_tree& o) {
        _Rb_tree tmp(static_cast<_Rb_tree&&>(o));
        o = static_cast<_Rb_tree&&>(*this);
        *this = static_cast<_Rb_tree&&>(tmp);
    }

    _Rb_tree_node_base* _M_lower_bound(const Key& k) const {
        _Rb_tree_node_base* x = _M_header._M_parent;
        _Rb_tree_node_base* y = const_cast<_Rb_tree_node_base*>(&_M_header);
        while (x != nullptr) {
            if (!_M_cmp(_S_key(x), k)) {
                y = x;
                x = x->_M_left;
            } else {
                x = x->_M_right;
            }
        }
        return y;
    }
    _Rb_tree_node_base* _M_upper_bound(const Key& k) const {
        _Rb_tree_node_base* x = _M_header._M_parent;
        _Rb_tree_node_base* y = const_cast<_Rb_tree_node_base*>(&_M_header);
        while (x != nullptr) {
            if (_M_cmp(k, _S_key(x))) {
                y = x;
                x = x->_M_left;
            } else {
                x = x->_M_right;
            }
        }
        return y;
    }
    iterator lower_bound(const Key& k) { return iterator(_M_lower_bound(k)); }
    const_iterator lower_bound(const Key& k) const { return const_iterator(_M_lower_bound(k)); }
    iterator upper_bound(const Key& k) { return iterator(_M_upper_bound(k)); }
    const_iterator upper_bound(const Key& k) const { return const_iterator(_M_upper_bound(k)); }
    iterator find(const Key& k) {
        _Rb_tree_node_base* j = _M_lower_bound(k);
        return (j == &_M_header || _M_cmp(k, _S_key(j))) ? end() : iterator(j);
    }
    const_iterator find(const Key& k) const {
        _Rb_tree_node_base* j = _M_lower_bound(k);
        return (j == &_M_header || _M_cmp(k, _S_key(j))) ? end() : const_iterator(j);
    }
    size_t count(const Key& k) const {
        size_t n = 0;
        for (_Rb_tree_node_base* i = _M_lower_bound(k); i != &_M_header && !_M_cmp(k, _S_key(i)); i = _Rb_tree_increment(i)) n++;
        return n;
    }
    pair<_Rb_tree_node_base*, _Rb_tree_node_base*> _M_get_insert_unique_pos(const Key& k) {
        _Rb_tree_node_base* x = _M_header._M_parent;
        _Rb_tree_node_base* y = &_M_header;
        bool comp = true;
        while (x != nullptr) {
            y = x;
            comp = _M_cmp(k, _S_key(x));
            x = comp ? x->_M_left : x->_M_right;
        }
        _Rb_tree_node_base* j = y;
        if (comp) {
            if (j == _M_header._M_left) return pair<_Rb_tree_node_base*, _Rb_tree_node_base*>(nullptr, y);
            j = _Rb_tree_decrement(j);
        }
        if (_M_cmp(_S_key(j), k)) return pair<_Rb_tree_node_base*, _Rb_tree_node_base*>(nullptr, y);
        return pair<_Rb_tree_node_base*, _Rb_tree_node_base*>(j, nullptr);
    }
    iterator _M_insert_node(_Rb_tree_node_base* p, _Rb_tree_node_base* z) {
        bool left = p == &_M_header || _M_cmp(_S_key(z), _S_key(p));
        _Rb_tree_insert_and_rebalance(left, z, p, _M_header);
        ++_M_count;
        return iterator(z);
    }
    template <class... A> pair<iterator, bool> _M_emplace_unique(A&&... a) {
        _Node* z = _M_create(std::forward<A>(a)...);
        auto pos = _M_get_insert_unique_pos(_S_key(z));
        if (pos.second) return pair<iterator, bool>(_M_insert_node(pos.second, z), true);
        _M_drop(z);
        return pair<iterator, bool>(iterator(pos.first), false);
    }
    template <class V> pair<iterator, bool> _M_insert_unique(V&& v) {
        auto pos = _M_get_insert_unique_pos(KeyOfValue()(v));
        if (pos.second) return pair<iterator, bool>(_M_insert_node(pos.second, _M_create(std::forward<V>(v))), true);
        return pair<iterator, bool>(iterator(pos.first), false);
    }
    template <class... A> iterator _M_emplace_equal(A&&... a) {
        _Node* z = _M_create(std::forward<A>(a)...);
        _Rb_tree_node_base* x = _M_header._M_parent;
        _Rb_tree_node_base* y = &_M_header;
        while (x != nullptr) {
            y = x;
            x = _M_cmp(_S_key(z), _S_key(x)) ? x->_M_left : x->_M_right;
        }
        return _M_insert_node(y, z);
    }
    void _M_erase_node(_Rb_tree_node_base* n) {
        _Rb_tree_node_base* y = _Rb_tree_rebalance_for_erase(n, _M_header);
        _M_drop(y);
        --_M_count;
    }
    iterator erase(const_iterator pos) {
        _Rb_tree_node_base* next = _Rb_tree_increment(pos._M_node);
        _M_erase_node(pos._M_node);
        return iterator(next);
    }
    iterator erase(const_iterator first, const_iterator last) {
        if (first == begin() && last == end()) {
            clear();
            return end();
        }
        while (first != last) first = erase(first);
        return iterator(last._M_node);
    }
    size_t erase_key(const Key& k) {
        size_t n = 0;
        _Rb_tree_node_base* i = _M_lower_bound(k);
        while (i != &_M_header && !_M_cmp(k, _S_key(i))) {
            _Rb_tree_node_base* next = _Rb_tree_increment(i);
            _M_erase_node(i);
            i = next;
            n++;
        }
        return n;
    }
};
}
