// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
// SPDX-License-Identifier: MPL-2.0
#pragma once
#include <stddef.h>
#include <string.h>
#include <type_traits>
namespace std {
inline size_t __hash_bytes(const void* ptr, size_t len, size_t seed) {
    const size_t mul = (((size_t)0xc6a4a793UL) << 32UL) + (size_t)0x5bd1e995UL;
    const unsigned char* buf = (const unsigned char*)ptr;
    const size_t len_aligned = len & ~(size_t)0x7;
    size_t hash = seed ^ (len * mul);
    for (size_t i = 0; i < len_aligned; i += 8) {
        size_t data = 0;
        for (int k = 7; k >= 0; k--) data = (data << 8) + buf[i + k];
        data *= mul;
        data ^= data >> 47;
        data *= mul;
        hash ^= data;
        hash *= mul;
    }
    if ((len & 0x7) != 0) {
        size_t data = 0;
        for (long k = (long)(len & 0x7) - 1; k >= 0; k--) data = (data << 8) + buf[len_aligned + k];
        hash ^= data;
        hash *= mul;
    }
    hash ^= hash >> 47;
    hash *= mul;
    hash ^= hash >> 47;
    return hash;
}
template <class T> struct hash {
    size_t operator()(T v) const noexcept { return (size_t)v; }
};
#define __CXX_HASH_INT(T) \
    template <> struct hash<T> { size_t operator()(T v) const noexcept { return (size_t)v; } };
__CXX_HASH_INT(bool)
__CXX_HASH_INT(char)
__CXX_HASH_INT(signed char)
__CXX_HASH_INT(unsigned char)
__CXX_HASH_INT(wchar_t)
__CXX_HASH_INT(char16_t)
__CXX_HASH_INT(char32_t)
__CXX_HASH_INT(short)
__CXX_HASH_INT(unsigned short)
__CXX_HASH_INT(int)
__CXX_HASH_INT(unsigned int)
__CXX_HASH_INT(long)
__CXX_HASH_INT(unsigned long)
__CXX_HASH_INT(long long)
__CXX_HASH_INT(unsigned long long)
#undef __CXX_HASH_INT
template <> struct hash<float> {
    size_t operator()(float v) const noexcept { return v != 0.0f ? __hash_bytes(&v, sizeof v, 0xc70f6907UL) : 0; }
};
template <> struct hash<double> {
    size_t operator()(double v) const noexcept { return v != 0.0 ? __hash_bytes(&v, sizeof v, 0xc70f6907UL) : 0; }
};
template <> struct hash<long double> {
    size_t operator()(long double v) const noexcept {
        double d = (double)v;
        return d != 0.0 ? __hash_bytes(&d, sizeof d, 0xc70f6907UL) : 0;
    }
};
template <class T> struct hash<T*> {
    size_t operator()(T* p) const noexcept { return (size_t)p; }
};
template <> struct hash<decltype(nullptr)> {
    size_t operator()(decltype(nullptr)) const noexcept { return 0; }
};
}
