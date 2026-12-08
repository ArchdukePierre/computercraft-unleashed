-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- The runtime for Ruby programs compiled to Lua (see `rom/programs/ruby.lua`).

This loads the parts of the runtime in order and returns the shared table of
helpers which compiled programs use.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = {}
require("cc.internal.ruby.core")(R)
require("cc.internal.ruby.object")(R)
require("cc.internal.ruby.numeric")(R)
require("cc.internal.ruby.string")(R)
require("cc.internal.ruby.array")(R)
require("cc.internal.ruby.hash")(R)
require("cc.internal.ruby.bigint")(R)
require("cc.internal.ruby.enum")(R)
require("cc.internal.ruby.regexp")(R)
require("cc.internal.ruby.format")(R)
require("cc.internal.ruby.extra")(R)
require("cc.internal.ruby.bridge")(R)
require("cc.internal.ruby.devices")(R)
R.finish()
return R
