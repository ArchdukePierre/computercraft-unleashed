-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

-- A failed program ends with an empty error, so shell.run returns false without printing anything more.
if not require "cc.internal.lang_run".run("rust", "rust", ...) then error("", 0) end
