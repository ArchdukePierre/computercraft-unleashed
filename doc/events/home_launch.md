---
module: [kind=event] home_launch
since: 1.122.0
---

<!--
SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers

SPDX-License-Identifier: MPL-2.0
-->

The [`home_launch`] event is queued when a player opens an app from the computer's home screen.

The shell listens for it while it waits at its prompt, and runs the command as if the player had typed it. Programs
which are running at the time receive it like any other event, and can ignore it. With [`multishell`], only the tab
being looked at receives it.

## Return values
1. [`string`]: The event name.
2. [`string`]: The command line to run, for instance `edit "/startup.lua"`.

## Example
Print the command of each app opened from the home screen, instead of running it.

```lua
while true do
  local _, command = os.pullEvent("home_launch")
  print("The home screen asked to run: " .. command)
end
```
