-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

-- Compiles and runs a C program: c <file.c> [arguments]. See "help c".
local ok = require("cc.internal.cfamily.runner").run("c", "c", { ... })
if not ok then error("", 0) end
