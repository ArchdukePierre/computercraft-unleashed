/* SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
 * SPDX-License-Identifier: MPL-2.0 */
#ifndef _STDDEF_H
#define _STDDEF_H
typedef unsigned long size_t;
typedef long ptrdiff_t;
#ifndef __cplusplus
typedef int wchar_t;
#endif
typedef struct { long long __ll; long double __ld; } max_align_t;
#ifdef __cplusplus
#define NULL __null
typedef decltype(nullptr) nullptr_t;
#else
#define NULL ((void *)0)
#endif
#define offsetof(type, member) __builtin_offsetof(type, member)
#endif
