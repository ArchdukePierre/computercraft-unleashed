-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

--[[- Python's inspect module, written in Python.

> [!DANGER]
> This is an internal module and SHOULD NOT be used in your own code. It may
> be removed or changed at any time.

@local

@tparam table py The Python runtime, which this module adds to.
]]

return function(py)
    return py.python_source_module("inspect", [==[
import types

__all__ = ['isclass', 'isfunction', 'ismethod', 'ismodule', 'isgenerator', 'isgeneratorfunction', 'isbuiltin',
           'isroutine', 'getdoc', 'cleandoc', 'getmembers', 'signature', 'Parameter', 'Signature', 'isabstract',
           'getmro', 'getsource', 'getfile']


def isclass(object):
    return isinstance(object, type)


def ismethod(object):
    return isinstance(object, types.MethodType)


def isfunction(object):
    return isinstance(object, types.FunctionType)


def ismodule(object):
    return isinstance(object, types.ModuleType)


def isgenerator(object):
    return isinstance(object, types.GeneratorType)


def isgeneratorfunction(object):
    return False


def iscoroutinefunction(object):
    return False


def isbuiltin(object):
    return isinstance(object, types.BuiltinFunctionType)


def isroutine(object):
    return isbuiltin(object) or isfunction(object) or ismethod(object)


def isabstract(object):
    return bool(getattr(object, '__abstractmethods__', False))


def getmro(cls):
    return cls.__mro__


def getmembers(object, predicate=None):
    results = []
    for key in dir(object):
        try:
            value = getattr(object, key)
        except AttributeError:
            continue
        if not predicate or predicate(value):
            results.append((key, value))
    results.sort(key=lambda pair: pair[0])
    return results


def cleandoc(doc):
    try:
        lines = doc.expandtabs().split('\n')
    except UnicodeError:
        return None
    else:
        margin = None
        for line in lines[1:]:
            content = len(line.lstrip())
            if content:
                indent = len(line) - content
                margin = indent if margin is None else min(margin, indent)
        if lines:
            lines[0] = lines[0].lstrip()
        if margin is not None:
            for i in range(1, len(lines)):
                lines[i] = lines[i][margin:]
        while lines and not lines[-1]:
            lines.pop()
        while lines and not lines[0]:
            lines.pop(0)
        return '\n'.join(lines)


def getdoc(object):
    doc = getattr(object, '__doc__', None)
    if not isinstance(doc, str):
        return None
    return cleandoc(doc)


def getfile(object):
    if ismodule(object):
        return getattr(object, '__file__', None)
    if isclass(object):
        import sys
        module = sys.modules.get(object.__module__)
        if module is not None:
            return getattr(module, '__file__', None)
    raise TypeError('module, class, method, function, traceback, frame, or code object was expected, got {}'.format(
        type(object).__name__))


def getsource(object):
    raise OSError('could not get source code')


class _empty:
    pass


class Parameter:
    POSITIONAL_ONLY = 0
    POSITIONAL_OR_KEYWORD = 1
    VAR_POSITIONAL = 2
    KEYWORD_ONLY = 3
    VAR_KEYWORD = 4
    empty = _empty

    def __init__(self, name, kind, *, default=_empty, annotation=_empty):
        self.name = name
        self.kind = kind
        self.default = default
        self.annotation = annotation

    def __str__(self):
        s = self.name
        if self.annotation is not _empty:
            s += ': ' + (self.annotation.__name__ if isinstance(self.annotation, type) else repr(self.annotation))
        if self.default is not _empty:
            s += (' = ' if self.annotation is not _empty else '=') + repr(self.default)
        if self.kind == Parameter.VAR_POSITIONAL:
            s = '*' + s
        elif self.kind == Parameter.VAR_KEYWORD:
            s = '**' + s
        return s

    def __repr__(self):
        return '<Parameter "%s">' % self


class Signature:
    empty = _empty

    def __init__(self, parameters=None, *, return_annotation=_empty):
        self.parameters = dict((p.name, p) for p in (parameters or []))
        self.return_annotation = return_annotation

    def __str__(self):
        parts = []
        seen_kwonly = False
        for p in self.parameters.values():
            if p.kind == Parameter.KEYWORD_ONLY and not seen_kwonly:
                parts.append('*')
                seen_kwonly = True
            if p.kind == Parameter.VAR_POSITIONAL:
                seen_kwonly = True
            parts.append(str(p))
        s = '(' + ', '.join(parts) + ')'
        if self.return_annotation is not _empty:
            r = self.return_annotation
            s += ' -> ' + (r.__name__ if isinstance(r, type) else repr(r))
        return s

    def __repr__(self):
        return '<Signature %s>' % self


def signature(obj):
    import _pyinspect
    return _pyinspect.signature(obj, Signature, Parameter, _empty)
]==])
end
