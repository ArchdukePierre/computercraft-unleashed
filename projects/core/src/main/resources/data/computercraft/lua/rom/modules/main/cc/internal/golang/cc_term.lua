-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/term package: the computer's terminal.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"

local M = {}

function M.Write(text) term.write(R.display(text)) end
function M.Blit(text, fg, bg) term.blit(R.display(text), fg, bg) end
function M.Clear() term.clear() end
function M.ClearLine() term.clearLine() end
function M.GetCursorPos() return term.getCursorPos() end
function M.SetCursorPos(x, y) term.setCursorPos(x, y) end
function M.GetCursorBlink() return term.getCursorBlink() end
function M.SetCursorBlink(blink) term.setCursorBlink(blink) end
function M.GetSize() return term.getSize() end
function M.Scroll(n) term.scroll(n) end
function M.IsColor() return term.isColor() end
function M.GetTextColor() return term.getTextColor() end
function M.SetTextColor(c) term.setTextColor(c) end
function M.GetBackgroundColor() return term.getBackgroundColor() end
function M.SetBackgroundColor(c) term.setBackgroundColor(c) end
function M.GetPaletteColor(c) return term.getPaletteColor(c) end
function M.SetPaletteColor(c, r, g, b) term.setPaletteColor(c, r, g, b) end
function M.NativePaletteColor(c) return term.nativePaletteColor(c) end

return M
