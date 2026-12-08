// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
// SPDX-License-Identifier: MPL-2.0
#pragma once
#include <stdlib.h>
#include <math.h>
namespace std {
using ::abs;
using ::div;
inline long abs(long x) { return ::labs(x); }
inline long long abs(long long x) { return ::llabs(x); }
inline float abs(float x) { return ::fabsf(x); }
inline double abs(double x) { return ::fabs(x); }
inline long double abs(long double x) { return ::fabs((double)x); }
inline ldiv_t div(long a, long b) { return ::ldiv(a, b); }
inline lldiv_t div(long long a, long long b) { return ::lldiv(a, b); }
}
