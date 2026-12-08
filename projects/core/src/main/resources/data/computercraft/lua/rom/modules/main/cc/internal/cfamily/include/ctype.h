/* SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
 * SPDX-License-Identifier: MPL-2.0 */
#ifndef _CTYPE_H
#define _CTYPE_H
#ifdef __cplusplus
extern "C" {
#endif
int isalpha(int c);
int isdigit(int c);
int isalnum(int c);
int isupper(int c);
int islower(int c);
int isspace(int c);
int isblank(int c);
int isxdigit(int c);
int ispunct(int c);
int isprint(int c);
int isgraph(int c);
int iscntrl(int c);
int isascii(int c);
int toupper(int c);
int tolower(int c);
int toascii(int c);
#ifdef __cplusplus
}
#endif
#endif
