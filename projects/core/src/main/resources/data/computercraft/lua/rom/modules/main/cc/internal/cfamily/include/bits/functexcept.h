// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
// SPDX-License-Identifier: MPL-2.0
#pragma once
namespace std {
[[noreturn]] void __throw_out_of_range(const char* m);
[[noreturn]] void __throw_length_error(const char* m);
[[noreturn]] void __throw_invalid_argument(const char* m);
[[noreturn]] void __throw_logic_error(const char* m);
[[noreturn]] void __throw_runtime_error(const char* m);
}
