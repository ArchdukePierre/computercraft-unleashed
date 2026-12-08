/* SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
 * SPDX-License-Identifier: MPL-2.0 */
#undef assert
#ifdef NDEBUG
#define assert(expr) ((void)0)
#else
#ifndef __ASSERT_FAIL_DECLARED
#define __ASSERT_FAIL_DECLARED
#ifdef __cplusplus
extern "C"
#endif
_Noreturn void __assert_fail(const char *assertion, const char *file, unsigned int line, const char *function);
#endif
#ifdef __cplusplus
#define assert(expr) (static_cast<bool>(expr) ? void(0) : __assert_fail(#expr, __FILE__, __LINE__, __PRETTY_FUNCTION__))
#else
#define assert(expr) ((expr) ? (void)0 : __assert_fail(#expr, __FILE__, __LINE__, __func__))
#endif
#endif
#ifndef __cplusplus
#define static_assert _Static_assert
#endif
