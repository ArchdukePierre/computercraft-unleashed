// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
// SPDX-License-Identifier: MPL-2.0
#pragma once
#include <type_traits>
#include <limits.h>
namespace std {
inline void __mul_128(unsigned long a, unsigned long b, unsigned long& hi, unsigned long& lo) {
    unsigned long a0 = a & 0xffffffffUL, a1 = a >> 32, b0 = b & 0xffffffffUL, b1 = b >> 32;
    unsigned long p00 = a0 * b0, p01 = a0 * b1, p10 = a1 * b0, p11 = a1 * b1;
    unsigned long mid = (p00 >> 32) + (p01 & 0xffffffffUL) + (p10 & 0xffffffffUL);
    lo = (p00 & 0xffffffffUL) | (mid << 32);
    hi = p11 + (p01 >> 32) + (p10 >> 32) + (mid >> 32);
}

template <class I = int> class uniform_int_distribution {
public:
    typedef I result_type;
    struct param_type {
        typedef uniform_int_distribution distribution_type;
        I _M_a, _M_b;
        param_type() : _M_a(0), _M_b(numeric_max()) {}
        explicit param_type(I a, I b = numeric_max()) : _M_a(a), _M_b(b) {}
        I a() const { return _M_a; }
        I b() const { return _M_b; }
        static I numeric_max() {
            if constexpr (sizeof(I) == 1) return is_signed_v<I> ? (I)127 : (I)255;
            else if constexpr (sizeof(I) == 2) return is_signed_v<I> ? (I)32767 : (I)65535;
            else if constexpr (sizeof(I) == 4) return is_signed_v<I> ? (I)2147483647 : (I)4294967295U;
            else return is_signed_v<I> ? (I)9223372036854775807L : (I)18446744073709551615UL;
        }
        friend bool operator==(const param_type& x, const param_type& y) { return x._M_a == y._M_a && x._M_b == y._M_b; }
    };
private:
    param_type _M_param;
public:
    uniform_int_distribution() : _M_param() {}
    explicit uniform_int_distribution(I a, I b = param_type::numeric_max()) : _M_param(a, b) {}
    explicit uniform_int_distribution(const param_type& p) : _M_param(p) {}
    void reset() {}
    I a() const { return _M_param.a(); }
    I b() const { return _M_param.b(); }
    param_type param() const { return _M_param; }
    void param(const param_type& p) { _M_param = p; }
    I min() const { return a(); }
    I max() const { return b(); }
    template <class G> I operator()(G& g) { return (*this)(g, _M_param); }
    template <class G> I operator()(G& g, const param_type& p) {
        typedef unsigned long uctype;
        const uctype urngmin = (uctype)g.min();
        const uctype urngmax = (uctype)g.max();
        const uctype urngrange = urngmax - urngmin;
        const uctype urange = (uctype)p.b() - (uctype)p.a();
        uctype ret;
        if (urngrange > urange) {
            const uctype uerange = urange + 1;
            if (urngrange == 0xffffffffffffffffUL) {
                unsigned long hi, lo;
                __mul_128((uctype)g(), uerange, hi, lo);
                if (lo < uerange) {
                    const uctype threshold = (0UL - uerange) % uerange;
                    while (lo < threshold) __mul_128((uctype)g(), uerange, hi, lo);
                }
                ret = hi;
            } else if (urngrange == 0xffffffffUL) {
                const unsigned int uerange32 = (unsigned int)uerange;
                unsigned long product = (unsigned long)(unsigned int)g() * (unsigned long)uerange32;
                unsigned int low = (unsigned int)product;
                if (low < uerange32) {
                    const unsigned int threshold = (0U - uerange32) % uerange32;
                    while (low < threshold) {
                        product = (unsigned long)(unsigned int)g() * (unsigned long)uerange32;
                        low = (unsigned int)product;
                    }
                }
                ret = product >> 32;
            } else {
                const uctype scaling = urngrange / uerange;
                const uctype past = uerange * scaling;
                do {
                    ret = (uctype)g() - urngmin;
                } while (ret >= past);
                ret /= scaling;
            }
        } else if (urngrange < urange) {
            uctype tmp;
            do {
                const uctype uerngrange = urngrange + 1;
                tmp = uerngrange * (*this)(g, param_type(0, (I)(urange / uerngrange)));
                ret = tmp + ((uctype)g() - urngmin);
            } while (ret > urange || ret < tmp);
        } else {
            ret = (uctype)g() - urngmin;
        }
        return (I)(ret + (uctype)p.a());
    }
    friend bool operator==(const uniform_int_distribution& x, const uniform_int_distribution& y) { return x._M_param == y._M_param; }
};
}
