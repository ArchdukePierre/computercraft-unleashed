-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

-- Compiles and runs a C++ program: cpp <file.cpp> [arguments]. See "help cpp".
local ok = require("cc.internal.cfamily.runner").run("cpp", "cpp", { ... })
if not ok then error("", 0) end
