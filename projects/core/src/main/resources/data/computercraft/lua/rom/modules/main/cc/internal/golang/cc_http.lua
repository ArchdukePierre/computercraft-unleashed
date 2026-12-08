-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Go's cc/http package: web requests.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local
]]

local R = require "cc.internal.golang.rt"

local M = {}

local function headers(m)
    if m == R.NILM then return nil end
    local t = {}
    for k, v in next, m[1] do t[k] = v end
    return t
end

local function response(h)
    local code = h.getResponseCode and h.getResponseCode() or 0
    local body = h.readAll() or ""
    local out = R.makem()
    for k, v in pairs(h.getResponseHeaders and h.getResponseHeaders() or {}) do R.mset(out, tostring(k), tostring(v)) end
    h.close()
    return code, body, out
end

function M.request(method, url, body, hdrs)
    if type(http) ~= "table" then return 0, "", R.NILM, "http is not enabled on this computer" end
    local h, err, failed
    if method == "POST" then
        h, err, failed = http.post(url, body, headers(hdrs))
    else
        h, err, failed = http.get(url, headers(hdrs))
    end
    if h then
        local code, text, out = response(h)
        return code, text, out, ""
    end
    if failed then
        local code, text, out = response(failed)
        return code, text, out, err or "request failed"
    end
    return 0, "", R.NILM, err or "request failed"
end

function M.checkURL(url)
    if type(http) ~= "table" then return "http is not enabled on this computer" end
    local ok, err = http.checkURL(url)
    if ok then return "" end
    return err or "invalid URL"
end

return M
