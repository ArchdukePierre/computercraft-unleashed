-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's platform module, written in Python.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    return py.python_source_module("platform", [==[
import sys


def system():
    return "CraftOS"


def node():
    return "computer"


def release():
    return "1.20.1"


def version():
    return "CC: Tweaked"


def machine():
    return "computer"


def processor():
    return ""


def architecture(executable=None, bits='', linkage=''):
    return ('64bit', '')


def python_version():
    return "%d.%d.%d" % sys.version_info[:3]


def python_version_tuple():
    return tuple(str(x) for x in sys.version_info[:3])


def python_implementation():
    return "CPython"


def python_compiler():
    return "cc-python"


def platform(aliased=False, terse=False):
    return "CraftOS-1.20.1"


def uname():
    return (system(), node(), release(), version(), machine(), processor())
]==])
end
