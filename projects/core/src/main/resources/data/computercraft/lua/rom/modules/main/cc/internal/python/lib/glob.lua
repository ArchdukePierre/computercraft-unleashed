-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's glob module, written in Python.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    return py.python_source_module("glob", [==[
import os
import fnmatch

__all__ = ["glob", "iglob", "escape"]


def glob(pathname, *, root_dir=None, dir_fd=None, recursive=False):
    return list(iglob(pathname, root_dir=root_dir, recursive=recursive))


def _has_magic(s):
    return any(c in s for c in '*?[')


def iglob(pathname, *, root_dir=None, dir_fd=None, recursive=False):
    absolute = pathname.startswith('/')
    parts = [p for p in pathname.split('/') if p]
    base = root_dir or ('/' if absolute else '')
    results = ['']
    for i, part in enumerate(parts):
        nxt = []
        for prefix in results:
            here = os.path.join(base, prefix) if (base or prefix) else '.'
            if recursive and part == '**':
                nxt.append(prefix)
                for dirpath, dirnames, filenames in os.walk(here):
                    rel = os.path.relpath(dirpath, here)
                    for name in dirnames + filenames:
                        full = name if rel == '.' else os.path.join(rel, name)
                        nxt.append(os.path.join(prefix, full) if prefix else full)
            elif _has_magic(part):
                try:
                    names = os.listdir(here)
                except OSError:
                    continue
                if not part.startswith('.'):
                    names = [n for n in names if not n.startswith('.')]
                for name in sorted(fnmatch.filter(names, part)):
                    nxt.append(os.path.join(prefix, name) if prefix else name)
            else:
                cand = os.path.join(prefix, part) if prefix else part
                if os.path.exists(os.path.join(base, cand) if base else cand):
                    nxt.append(cand)
        results = nxt
    for r in results:
        if r == '':
            continue
        yield ('/' + r) if absolute and not root_dir else r


def escape(pathname):
    out = []
    for c in pathname:
        out.append('[' + c + ']' if c in '*?[' else c)
    return ''.join(out)
]==])
end
