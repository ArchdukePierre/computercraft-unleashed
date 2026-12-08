// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
// SPDX-License-Identifier: MPL-2.0
#pragma once
#include <stddef.h>
#include <utility>
#include <initializer_list>
#include <functional>
#include <bits/hash.h>
#include <bits/iterator_base.h>
#include <stdexcept>
#include <string>
namespace std {
inline constexpr unsigned long __prime_list[257] = {
    2ul, 3ul, 5ul, 7ul, 11ul, 13ul, 17ul, 19ul, 23ul, 29ul, 31ul,
    37ul, 41ul, 43ul, 47ul, 53ul, 59ul, 61ul, 67ul, 71ul, 73ul, 79ul,
    83ul, 89ul, 97ul, 103ul, 109ul, 113ul, 127ul, 137ul, 139ul, 149ul,
    157ul, 167ul, 179ul, 193ul, 199ul, 211ul, 227ul, 241ul, 257ul,
    277ul, 293ul, 313ul, 337ul, 359ul, 383ul, 409ul, 439ul, 467ul,
    503ul, 541ul, 577ul, 619ul, 661ul, 709ul, 761ul, 823ul, 887ul,
    953ul, 1031ul, 1109ul, 1193ul, 1289ul, 1381ul, 1493ul, 1613ul,
    1741ul, 1879ul, 2029ul, 2179ul, 2357ul, 2549ul, 2753ul, 2971ul,
    3209ul, 3469ul, 3739ul, 4027ul, 4349ul, 4703ul, 5087ul, 5503ul,
    5953ul, 6427ul, 6949ul, 7517ul, 8123ul, 8783ul, 9497ul, 10273ul,
    11113ul, 12011ul, 12983ul, 14033ul, 15173ul, 16411ul, 17749ul,
    19183ul, 20753ul, 22447ul, 24281ul, 26267ul, 28411ul, 30727ul,
    33223ul, 35933ul, 38873ul, 42043ul, 45481ul, 49201ul, 53201ul,
    57557ul, 62233ul, 67307ul, 72817ul, 78779ul, 85229ul, 92203ul,
    99733ul, 107897ul, 116731ul, 126271ul, 136607ul, 147793ul,
    159871ul, 172933ul, 187091ul, 202409ul, 218971ul, 236897ul,
    256279ul, 277261ul, 299951ul, 324503ul, 351061ul, 379787ul,
    410857ul, 444487ul, 480881ul, 520241ul, 562841ul, 608903ul,
    658753ul, 712697ul, 771049ul, 834181ul, 902483ul, 976369ul,
    1056323ul, 1142821ul, 1236397ul, 1337629ul, 1447153ul, 1565659ul,
    1693859ul, 1832561ul, 1982627ul, 2144977ul, 2320627ul, 2510653ul,
    2716249ul, 2938679ul, 3179303ul, 3439651ul, 3721303ul, 4026031ul,
    4355707ul, 4712381ul, 5098259ul, 5515729ul, 5967347ul, 6456007ul,
    6984629ul, 7556579ul, 8175383ul, 8844859ul, 9569143ul, 10352717ul,
    11200489ul, 12117689ul, 13109983ul, 14183539ul, 15345007ul,
    16601593ul, 17961079ul, 19431899ul, 21023161ul, 22744717ul,
    24607243ul, 26622317ul, 28802401ul, 31160981ul, 33712729ul,
    36473443ul, 39460231ul, 42691603ul, 46187573ul, 49969847ul,
    54061849ul, 58488943ul, 63278561ul, 68460391ul, 74066549ul,
    80131819ul, 86693767ul, 93793069ul, 101473717ul, 109783337ul,
    118773397ul, 128499677ul, 139022417ul, 150406843ul, 162723577ul,
    176048909ul, 190465427ul, 206062531ul, 222936881ul, 241193053ul,
    260944219ul, 282312799ul, 305431229ul, 330442829ul, 357502601ul,
    386778277ul, 418451333ul, 452718089ul, 489790921ul, 529899637ul,
    573292817ul, 620239453ul, 671030513ul, 725980837ul, 785430967ul,
    849749479ul, 919334987ul, 994618837ul, 1076067617ul, 1164186217ul,
    1259520799ul, 1362662261ul, 1474249943ul, 1594975441ul, 1725587117ul,
    1866894511ul, 2019773507ul, 2185171673ul, 2364114217ul, 2557710269ul,
    2767159799ul, 2993761039ul, 3238918481ul, 3504151727ul, 3791104843ul,
    4101556399ul, 4294967291ul, 4294967291ul
};
inline constexpr size_t __n_primes = 256;

inline size_t __hash_floor(double d) { return (size_t)d; }
inline size_t __hash_ceil(double d) {
    size_t c = (size_t)d;
    return (double)c < d ? c + 1 : c;
}

struct _Prime_rehash_policy {
    float _M_max_load_factor;
    mutable size_t _M_next_resize;
    _Prime_rehash_policy(float z = 1.0f) noexcept : _M_max_load_factor(z), _M_next_resize(0) {}
    float max_load_factor() const noexcept { return _M_max_load_factor; }
    size_t _M_bkt_for_elements(size_t n) const { return __hash_ceil(n / (double)_M_max_load_factor); }
    size_t _M_state() const { return _M_next_resize; }
    void _M_reset(size_t s) { _M_next_resize = s; }
    size_t _M_next_bkt(size_t n) const {
        static const unsigned char fast[14] = {2, 2, 2, 3, 5, 5, 7, 7, 11, 11, 11, 11, 13, 13};
        if (n < 14) {
            if (n == 0) return 1;
            _M_next_resize = __hash_floor(fast[n] * (double)_M_max_load_factor);
            return fast[n];
        }
        const unsigned long* lo = __prime_list + 6;
        const unsigned long* last = __prime_list + __n_primes - 1;
        size_t len = last - lo;
        while (len > 0) {
            size_t half = len >> 1;
            const unsigned long* mid = lo + half;
            if (*mid < n) {
                lo = mid + 1;
                len = len - half - 1;
            } else {
                len = half;
            }
        }
        if (lo == last) {
            _M_next_resize = (size_t)-1;
        } else {
            _M_next_resize = __hash_floor(*lo * (double)_M_max_load_factor);
        }
        return *lo;
    }
    pair<bool, size_t> _M_need_rehash(size_t n_bkt, size_t n_elt, size_t n_ins) const {
        if (n_elt + n_ins > _M_next_resize) {
            size_t want = n_elt + n_ins;
            size_t floor = _M_next_resize ? 0 : 11;
            double min_bkts = (want > floor ? want : floor) / (double)_M_max_load_factor;
            if (min_bkts >= n_bkt) {
                size_t a = __hash_floor(min_bkts) + 1;
                size_t b = n_bkt * 2;
                return pair<bool, size_t>(true, _M_next_bkt(a > b ? a : b));
            }
            _M_next_resize = __hash_floor(n_bkt * (double)_M_max_load_factor);
            return pair<bool, size_t>(false, 0);
        }
        return pair<bool, size_t>(false, 0);
    }
};

template <class H> struct __is_fast_hash : true_type {};
template <> struct __is_fast_hash<hash<string>> : false_type {};
template <> struct __is_fast_hash<hash<string_view>> : false_type {};
template <> struct __is_fast_hash<hash<long double>> : false_type {};

struct _Hash_node_base {
    _Hash_node_base* _M_nxt;
    _Hash_node_base() noexcept : _M_nxt(nullptr) {}
};
template <class V> struct _Hash_node : _Hash_node_base {
    V _M_v;
    size_t _M_hash;
    template <class... A> _Hash_node(A&&... a) : _M_v(std::forward<A>(a)...) {}
    _Hash_node* _M_next() const noexcept { return static_cast<_Hash_node*>(_M_nxt); }
};

template <class V> struct _Hash_iterator {
    typedef forward_iterator_tag iterator_category;
    typedef V value_type;
    typedef ptrdiff_t difference_type;
    typedef V* pointer;
    typedef V& reference;
    _Hash_node<V>* _M_cur;
    _Hash_iterator() noexcept : _M_cur(nullptr) {}
    explicit _Hash_iterator(_Hash_node<V>* p) noexcept : _M_cur(p) {}
    V& operator*() const noexcept { return _M_cur->_M_v; }
    V* operator->() const noexcept { return &_M_cur->_M_v; }
    _Hash_iterator& operator++() noexcept {
        _M_cur = _M_cur->_M_next();
        return *this;
    }
    _Hash_iterator operator++(int) noexcept {
        _Hash_iterator t = *this;
        _M_cur = _M_cur->_M_next();
        return t;
    }
    friend bool operator==(const _Hash_iterator& a, const _Hash_iterator& b) noexcept { return a._M_cur == b._M_cur; }
    friend bool operator!=(const _Hash_iterator& a, const _Hash_iterator& b) noexcept { return a._M_cur != b._M_cur; }
};
template <class V> struct _Hash_const_iterator {
    typedef forward_iterator_tag iterator_category;
    typedef V value_type;
    typedef ptrdiff_t difference_type;
    typedef const V* pointer;
    typedef const V& reference;
    _Hash_node<V>* _M_cur;
    _Hash_const_iterator() noexcept : _M_cur(nullptr) {}
    explicit _Hash_const_iterator(_Hash_node<V>* p) noexcept : _M_cur(p) {}
    _Hash_const_iterator(const _Hash_iterator<V>& o) noexcept : _M_cur(o._M_cur) {}
    const V& operator*() const noexcept { return _M_cur->_M_v; }
    const V* operator->() const noexcept { return &_M_cur->_M_v; }
    _Hash_const_iterator& operator++() noexcept {
        _M_cur = _M_cur->_M_next();
        return *this;
    }
    _Hash_const_iterator operator++(int) noexcept {
        _Hash_const_iterator t = *this;
        _M_cur = _M_cur->_M_next();
        return t;
    }
    friend bool operator==(const _Hash_const_iterator& a, const _Hash_const_iterator& b) noexcept { return a._M_cur == b._M_cur; }
    friend bool operator!=(const _Hash_const_iterator& a, const _Hash_const_iterator& b) noexcept { return a._M_cur != b._M_cur; }
};

template <class K, class V, class Ex, class H, class Eq, bool Unique> class _Hashtable {
public:
    typedef _Hash_node<V> _Node;
    typedef _Hash_iterator<V> iterator;
    typedef _Hash_const_iterator<V> const_iterator;
    _Hash_node_base** _M_buckets;
    size_t _M_bucket_count;
    _Hash_node_base _M_before_begin;
    size_t _M_element_count;
    _Prime_rehash_policy _M_rehash_policy;
    _Hash_node_base* _M_single_bucket;
    H _M_h;
    Eq _M_eq;

    static size_t _S_small() { return __is_fast_hash<H>::value ? 0 : 20; }
    _Hash_node_base** _M_alloc_buckets(size_t n) {
        if (n == 1) {
            _M_single_bucket = nullptr;
            return &_M_single_bucket;
        }
        _Hash_node_base** b = new _Hash_node_base*[n];
        for (size_t i = 0; i < n; i++) b[i] = nullptr;
        return b;
    }
    void _M_free_buckets(_Hash_node_base** b) {
        if (b != &_M_single_bucket) delete[] b;
    }
    _Node* _M_begin() const noexcept { return static_cast<_Node*>(_M_before_begin._M_nxt); }
    size_t _M_bkt(size_t code) const noexcept { return code % _M_bucket_count; }
    size_t _M_bkt_of(const _Node* n) const noexcept { return n->_M_hash % _M_bucket_count; }
    const K& _M_key(const _Node* n) const noexcept { return Ex()(n->_M_v); }
    size_t _M_code(const K& k) const { return _M_h(k); }
    bool _M_equals(const K& k, size_t code, const _Node* n) const { return n->_M_hash == code && _M_eq(k, _M_key(n)); }

    _Hashtable() : _M_buckets(&_M_single_bucket), _M_bucket_count(1), _M_element_count(0), _M_single_bucket(nullptr), _M_h(), _M_eq() {}
    explicit _Hashtable(size_t hint, const H& h = H(), const Eq& eq = Eq()) : _M_buckets(&_M_single_bucket), _M_bucket_count(1), _M_element_count(0), _M_single_bucket(nullptr), _M_h(h), _M_eq(eq) {
        size_t n = _M_rehash_policy._M_next_bkt(hint);
        if (n > _M_bucket_count) {
            _M_buckets = _M_alloc_buckets(n);
            _M_bucket_count = n;
        }
    }
    _Hashtable(const _Hashtable& o) : _M_buckets(&_M_single_bucket), _M_bucket_count(1), _M_element_count(0), _M_rehash_policy(o._M_rehash_policy), _M_single_bucket(nullptr), _M_h(o._M_h), _M_eq(o._M_eq) { _M_assign(o); }
    _Hashtable(_Hashtable&& o) noexcept : _M_buckets(o._M_buckets), _M_bucket_count(o._M_bucket_count), _M_element_count(o._M_element_count), _M_rehash_policy(o._M_rehash_policy), _M_single_bucket(o._M_single_bucket), _M_h(o._M_h), _M_eq(o._M_eq) {
        _M_before_begin._M_nxt = o._M_before_begin._M_nxt;
        if (o._M_buckets == &o._M_single_bucket) _M_buckets = &_M_single_bucket;
        if (_M_before_begin._M_nxt) _M_buckets[_M_bkt_of(_M_begin())] = &_M_before_begin;
        o._M_reset();
    }
    ~_Hashtable() {
        clear();
        _M_free_buckets(_M_buckets);
    }
    _Hashtable& operator=(const _Hashtable& o) {
        if (this == &o) return *this;
        clear();
        _M_free_buckets(_M_buckets);
        _M_buckets = &_M_single_bucket;
        _M_bucket_count = 1;
        _M_rehash_policy = o._M_rehash_policy;
        _M_h = o._M_h;
        _M_eq = o._M_eq;
        _M_assign(o);
        return *this;
    }
    _Hashtable& operator=(_Hashtable&& o) noexcept {
        if (this == &o) return *this;
        clear();
        _M_free_buckets(_M_buckets);
        _M_rehash_policy = o._M_rehash_policy;
        _M_h = o._M_h;
        _M_eq = o._M_eq;
        _M_buckets = o._M_buckets == &o._M_single_bucket ? &_M_single_bucket : o._M_buckets;
        _M_single_bucket = o._M_single_bucket;
        _M_bucket_count = o._M_bucket_count;
        _M_element_count = o._M_element_count;
        _M_before_begin._M_nxt = o._M_before_begin._M_nxt;
        if (_M_before_begin._M_nxt) _M_buckets[_M_bkt_of(_M_begin())] = &_M_before_begin;
        o._M_reset();
        return *this;
    }
    void _M_reset() noexcept {
        _M_rehash_policy._M_reset(0);
        _M_bucket_count = 1;
        _M_single_bucket = nullptr;
        _M_buckets = &_M_single_bucket;
        _M_before_begin._M_nxt = nullptr;
        _M_element_count = 0;
    }
    void _M_assign(const _Hashtable& o) {
        if (_M_bucket_count != o._M_bucket_count) {
            _M_free_buckets(_M_buckets);
            _M_buckets = _M_alloc_buckets(o._M_bucket_count);
            _M_bucket_count = o._M_bucket_count;
        }
        _Node* src = o._M_begin();
        if (!src) return;
        _Node* n = new _Node(src->_M_v);
        n->_M_hash = src->_M_hash;
        _M_before_begin._M_nxt = n;
        _M_buckets[_M_bkt_of(n)] = &_M_before_begin;
        _Node* prev = n;
        for (src = src->_M_next(); src; src = src->_M_next()) {
            n = new _Node(src->_M_v);
            n->_M_hash = src->_M_hash;
            prev->_M_nxt = n;
            size_t b = _M_bkt_of(n);
            if (!_M_buckets[b]) _M_buckets[b] = prev;
            prev = n;
        }
        _M_element_count = o._M_element_count;
    }

    iterator begin() noexcept { return iterator(_M_begin()); }
    const_iterator begin() const noexcept { return const_iterator(_M_begin()); }
    iterator end() noexcept { return iterator(nullptr); }
    const_iterator end() const noexcept { return const_iterator(nullptr); }
    size_t size() const noexcept { return _M_element_count; }
    bool empty() const noexcept { return _M_element_count == 0; }

    _Hash_node_base* _M_find_before_node(size_t bkt, const K& k, size_t code) const {
        _Hash_node_base* prev = _M_buckets[bkt];
        if (!prev) return nullptr;
        for (_Node* p = static_cast<_Node*>(prev->_M_nxt);; p = p->_M_next()) {
            if (_M_equals(k, code, p)) return prev;
            if (!p->_M_nxt || _M_bkt_of(p->_M_next()) != bkt) break;
            prev = p;
        }
        return nullptr;
    }
    _Node* _M_find_node(size_t bkt, const K& k, size_t code) const {
        _Hash_node_base* b = _M_find_before_node(bkt, k, code);
        return b ? static_cast<_Node*>(b->_M_nxt) : nullptr;
    }
    _Node* _M_find(const K& k) const {
        if (size() <= _S_small()) {
            for (_Node* p = _M_begin(); p; p = p->_M_next())
                if (_M_eq(k, _M_key(p))) return p;
            return nullptr;
        }
        size_t code = _M_code(k);
        return _M_find_node(_M_bkt(code), k, code);
    }
    iterator find(const K& k) { return iterator(_M_find(k)); }
    const_iterator find(const K& k) const { return const_iterator(_M_find(k)); }
    size_t count(const K& k) const {
        _Node* p = _M_find(k);
        if (!p) return 0;
        size_t n = 1;
        for (p = p->_M_next(); p && _M_eq(k, _M_key(p)); p = p->_M_next()) n++;
        return n;
    }
    pair<iterator, iterator> equal_range(const K& k) {
        _Node* p = _M_find(k);
        if (!p) return pair<iterator, iterator>(end(), end());
        _Node* q = p->_M_next();
        while (q && _M_eq(k, _M_key(q))) q = q->_M_next();
        return pair<iterator, iterator>(iterator(p), iterator(q));
    }
    pair<const_iterator, const_iterator> equal_range(const K& k) const {
        _Node* p = _M_find(k);
        if (!p) return pair<const_iterator, const_iterator>(end(), end());
        _Node* q = p->_M_next();
        while (q && _M_eq(k, _M_key(q))) q = q->_M_next();
        return pair<const_iterator, const_iterator>(const_iterator(p), const_iterator(q));
    }

    void _M_insert_bucket_begin(size_t bkt, _Node* node) {
        if (_M_buckets[bkt]) {
            node->_M_nxt = _M_buckets[bkt]->_M_nxt;
            _M_buckets[bkt]->_M_nxt = node;
        } else {
            node->_M_nxt = _M_before_begin._M_nxt;
            _M_before_begin._M_nxt = node;
            if (node->_M_nxt) _M_buckets[_M_bkt_of(node->_M_next())] = node;
            _M_buckets[bkt] = &_M_before_begin;
        }
    }
    iterator _M_insert_unique_node(size_t bkt, size_t code, _Node* node, size_t n_elt = 1) {
        pair<bool, size_t> r = _M_rehash_policy._M_need_rehash(_M_bucket_count, _M_element_count, n_elt);
        if (r.first) {
            _M_rehash(r.second);
            bkt = _M_bkt(code);
        }
        node->_M_hash = code;
        _M_insert_bucket_begin(bkt, node);
        ++_M_element_count;
        return iterator(node);
    }
    iterator _M_insert_multi_node(_Node* hint, size_t code, _Node* node) {
        pair<bool, size_t> r = _M_rehash_policy._M_need_rehash(_M_bucket_count, _M_element_count, 1);
        if (r.first) _M_rehash(r.second);
        node->_M_hash = code;
        const K& k = _M_key(node);
        size_t bkt = _M_bkt(code);
        _Hash_node_base* prev = hint && _M_equals(k, code, hint) ? hint : _M_find_before_node(bkt, k, code);
        if (prev) {
            node->_M_nxt = prev->_M_nxt;
            prev->_M_nxt = node;
            if (prev == hint && node->_M_nxt && !_M_equals(k, code, node->_M_next())) {
                size_t nb = _M_bkt_of(node->_M_next());
                if (nb != bkt) _M_buckets[nb] = node;
            }
        } else {
            _M_insert_bucket_begin(bkt, node);
        }
        ++_M_element_count;
        return iterator(node);
    }
    _Node* _M_small_hint(const K& k) const {
        if (size() > _S_small()) return nullptr;
        for (_Node* p = _M_begin(); p; p = p->_M_next())
            if (_M_eq(k, _M_key(p))) return p;
        return nullptr;
    }

    template <class Arg> pair<iterator, bool> _M_insert(Arg&& v) {
        if constexpr (Unique) {
            const K& k = Ex()(v);
            if (size() <= _S_small()) {
                for (_Node* p = _M_begin(); p; p = p->_M_next())
                    if (_M_eq(k, _M_key(p))) return pair<iterator, bool>(iterator(p), false);
            }
            size_t code = _M_code(k);
            size_t bkt = _M_bkt(code);
            if (size() > _S_small()) {
                if (_Node* p = _M_find_node(bkt, k, code)) return pair<iterator, bool>(iterator(p), false);
            }
            _Node* n = new _Node(std::forward<Arg>(v));
            return pair<iterator, bool>(_M_insert_unique_node(bkt, code, n), true);
        } else {
            _Node* n = new _Node(std::forward<Arg>(v));
            const K& k = _M_key(n);
            _Node* hint = _M_small_hint(k);
            size_t code = hint ? hint->_M_hash : _M_code(k);
            return pair<iterator, bool>(_M_insert_multi_node(hint, code, n), true);
        }
    }
    template <class... A> pair<iterator, bool> _M_emplace(A&&... a) {
        _Node* n = new _Node(std::forward<A>(a)...);
        const K& k = _M_key(n);
        if constexpr (Unique) {
            if (size() <= _S_small()) {
                for (_Node* p = _M_begin(); p; p = p->_M_next()) {
                    if (_M_eq(k, _M_key(p))) {
                        delete n;
                        return pair<iterator, bool>(iterator(p), false);
                    }
                }
            }
            size_t code = _M_code(k);
            size_t bkt = _M_bkt(code);
            if (size() > _S_small()) {
                if (_Node* p = _M_find_node(bkt, k, code)) {
                    delete n;
                    return pair<iterator, bool>(iterator(p), false);
                }
            }
            return pair<iterator, bool>(_M_insert_unique_node(bkt, code, n), true);
        } else {
            _Node* hint = _M_small_hint(k);
            size_t code = hint ? hint->_M_hash : _M_code(k);
            return pair<iterator, bool>(_M_insert_multi_node(hint, code, n), true);
        }
    }
    template <class KK, class... A> pair<iterator, bool> _M_try_emplace(KK&& k, A&&... a) {
        size_t code = _M_code(k);
        size_t bkt = _M_bkt(code);
        if (_Node* p = _M_find_node(bkt, k, code)) return pair<iterator, bool>(iterator(p), false);
        _Node* n = new _Node(__pair_key_t(), __pair_key_t(), std::forward<KK>(k), std::forward<A>(a)...);
        return pair<iterator, bool>(_M_insert_unique_node(bkt, code, n), true);
    }
    template <class It> void _M_insert_range(It first, It last) {
        if constexpr (Unique) {
            for (; first != last; ++first) _M_insert(*first);
        } else {
            size_t n = 0;
            if constexpr (is_base_of_v<forward_iterator_tag, typename iterator_traits<It>::iterator_category>) n = std::distance(first, last);
            if (n == 0) {
                for (; first != last; ++first) _M_insert(*first);
                return;
            }
            pair<bool, size_t> r = _M_rehash_policy._M_need_rehash(_M_bucket_count, _M_element_count, n);
            if (r.first) _M_rehash(r.second);
            for (; first != last; ++first) _M_insert(*first);
        }
    }

    void _M_rehash(size_t n) {
        _Hash_node_base** nb = _M_alloc_buckets(n);
        _Node* p = _M_begin();
        _M_before_begin._M_nxt = nullptr;
        size_t bbegin = 0;
        if constexpr (Unique) {
            while (p) {
                _Node* next = p->_M_next();
                size_t b = p->_M_hash % n;
                if (!nb[b]) {
                    p->_M_nxt = _M_before_begin._M_nxt;
                    _M_before_begin._M_nxt = p;
                    nb[b] = &_M_before_begin;
                    if (p->_M_nxt) nb[bbegin] = p;
                    bbegin = b;
                } else {
                    p->_M_nxt = nb[b]->_M_nxt;
                    nb[b]->_M_nxt = p;
                }
                p = next;
            }
        } else {
            size_t prevb = 0;
            _Node* prevp = nullptr;
            bool check = false;
            while (p) {
                _Node* next = p->_M_next();
                size_t b = p->_M_hash % n;
                if (prevp && prevb == b) {
                    p->_M_nxt = prevp->_M_nxt;
                    prevp->_M_nxt = p;
                    check = true;
                } else {
                    if (check) {
                        if (prevp->_M_nxt) {
                            size_t nx = prevp->_M_next()->_M_hash % n;
                            if (nx != prevb) nb[nx] = prevp;
                        }
                        check = false;
                    }
                    if (!nb[b]) {
                        p->_M_nxt = _M_before_begin._M_nxt;
                        _M_before_begin._M_nxt = p;
                        nb[b] = &_M_before_begin;
                        if (p->_M_nxt) nb[bbegin] = p;
                        bbegin = b;
                    } else {
                        p->_M_nxt = nb[b]->_M_nxt;
                        nb[b]->_M_nxt = p;
                    }
                }
                prevp = p;
                prevb = b;
                p = next;
            }
            if (check && prevp->_M_nxt) {
                size_t nx = prevp->_M_next()->_M_hash % n;
                if (nx != prevb) nb[nx] = prevp;
            }
        }
        _M_free_buckets(_M_buckets);
        _M_bucket_count = n;
        _M_buckets = nb;
    }
    void rehash(size_t n) {
        size_t saved = _M_rehash_policy._M_state();
        size_t want = _M_rehash_policy._M_bkt_for_elements(_M_element_count + 1);
        if (n > want) want = n;
        want = _M_rehash_policy._M_next_bkt(want);
        if (want != _M_bucket_count) _M_rehash(want);
        else _M_rehash_policy._M_reset(saved);
    }

    void _M_remove_bucket_begin(size_t bkt, _Node* next, size_t next_bkt) {
        if (!next || next_bkt != bkt) {
            if (next) _M_buckets[next_bkt] = _M_buckets[bkt];
            if (&_M_before_begin == _M_buckets[bkt]) _M_before_begin._M_nxt = next;
            _M_buckets[bkt] = nullptr;
        }
    }
    iterator _M_erase(size_t bkt, _Hash_node_base* prev, _Node* n) {
        if (prev == _M_buckets[bkt]) {
            _M_remove_bucket_begin(bkt, n->_M_next(), n->_M_nxt ? _M_bkt_of(n->_M_next()) : 0);
        } else if (n->_M_nxt) {
            size_t nb = _M_bkt_of(n->_M_next());
            if (nb != bkt) _M_buckets[nb] = prev;
        }
        prev->_M_nxt = n->_M_nxt;
        iterator result(n->_M_next());
        delete n;
        --_M_element_count;
        return result;
    }
    iterator erase(const_iterator it) {
        _Node* n = it._M_cur;
        size_t bkt = _M_bkt_of(n);
        _Hash_node_base* prev = _M_buckets[bkt];
        while (prev->_M_nxt != n) prev = prev->_M_nxt;
        return _M_erase(bkt, prev, n);
    }
    iterator erase(const_iterator first, const_iterator last) {
        while (first != last) first = erase(first);
        return iterator(last._M_cur);
    }
    size_t erase_key(const K& k) {
        size_t code = _M_code(k);
        size_t bkt = _M_bkt(code);
        _Hash_node_base* prev = _M_find_before_node(bkt, k, code);
        if (!prev) return 0;
        size_t n = 0;
        while (prev->_M_nxt && _M_eq(k, _M_key(static_cast<_Node*>(prev->_M_nxt)))) {
            _M_erase(bkt, prev, static_cast<_Node*>(prev->_M_nxt));
            n++;
            if (Unique) break;
            if (_M_buckets[bkt] == nullptr) break;
        }
        return n;
    }
    void clear() noexcept {
        _Node* p = _M_begin();
        while (p) {
            _Node* next = p->_M_next();
            delete p;
            p = next;
        }
        for (size_t i = 0; i < _M_bucket_count; i++) _M_buckets[i] = nullptr;
        _M_element_count = 0;
        _M_before_begin._M_nxt = nullptr;
    }
    void swap(_Hashtable& o) noexcept {
        _Hashtable t(std::move(o));
        o = std::move(*this);
        *this = std::move(t);
    }
    size_t bucket_count() const noexcept { return _M_bucket_count; }
    size_t bucket(const K& k) const { return _M_bkt(_M_code(k)); }
    size_t bucket_size(size_t b) const {
        _Hash_node_base* prev = _M_buckets[b];
        if (!prev) return 0;
        size_t n = 0;
        for (_Node* p = static_cast<_Node*>(prev->_M_nxt); p && _M_bkt_of(p) == b; p = p->_M_next()) n++;
        return n;
    }
    float load_factor() const noexcept { return (float)size() / (float)bucket_count(); }
    float max_load_factor() const noexcept { return _M_rehash_policy.max_load_factor(); }
    void max_load_factor(float z) { _M_rehash_policy = _Prime_rehash_policy(z); }
    void reserve(size_t n) { rehash(_M_rehash_policy._M_bkt_for_elements(n)); }
};
}
