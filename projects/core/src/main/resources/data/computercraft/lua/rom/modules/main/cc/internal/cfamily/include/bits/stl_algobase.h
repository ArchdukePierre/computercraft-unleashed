// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
// SPDX-License-Identifier: MPL-2.0
// std::min and std::max, which (as in libstdc++) every container header makes available.
#pragma once
namespace std {
template <class T> constexpr const T& min(const T& a, const T& b) { return b < a ? b : a; }
template <class T, class C> constexpr const T& min(const T& a, const T& b, C comp) { return comp(b, a) ? b : a; }
template <class T> constexpr const T& max(const T& a, const T& b) { return a < b ? b : a; }
template <class T, class C> constexpr const T& max(const T& a, const T& b, C comp) { return comp(a, b) ? b : a; }
}
