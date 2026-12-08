// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

abstract class Node {
    final int line;

    Node(int line) {
        this.line = line;
    }

    enum LitKind { NIL, TRUE, FALSE, SELF, FILE, ENCODING, REDO, RETRY, DIR }

    static final class Lit extends Node {
        final LitKind kind;

        Lit(int line, LitKind kind) {
            super(line);
            this.kind = kind;
        }
    }

    static final class Num extends Node {
        final double value;
        final boolean isFloat;
        @Nullable String bigText;

        Num(int line, double value, boolean isFloat) {
            super(line);
            this.value = value;
            this.isFloat = isFloat;
        }
    }

    static final class Str extends Node {
        final String value;

        Str(int line, String value) {
            super(line);
            this.value = value;
        }
    }

    static final class DStr extends Node {
        final List<Node> parts;

        DStr(int line, List<Node> parts) {
            super(line);
            this.parts = parts;
        }
    }

    static final class XStr extends Node {
        final List<Node> parts;

        XStr(int line, List<Node> parts) {
            super(line);
            this.parts = parts;
        }
    }

    static final class Sym extends Node {
        final String name;

        Sym(int line, String name) {
            super(line);
            this.name = name;
        }
    }

    static final class DSym extends Node {
        final List<Node> parts;

        DSym(int line, List<Node> parts) {
            super(line);
            this.parts = parts;
        }
    }

    static final class Regex extends Node {
        final List<Node> parts;
        final String flags;

        Regex(int line, List<Node> parts, String flags) {
            super(line);
            this.parts = parts;
            this.flags = flags;
        }
    }

    static final class ArrayLit extends Node {
        final List<Node> elems;

        ArrayLit(int line, List<Node> elems) {
            super(line);
            this.elems = elems;
        }
    }

    static final class HashLit extends Node {
        final List<Node> items;
        final boolean braces;

        HashLit(int line, List<Node> items, boolean braces) {
            super(line);
            this.items = items;
            this.braces = braces;
        }
    }

    static final class Pair extends Node {
        final Node key;
        final Node value;

        Pair(int line, Node key, Node value) {
            super(line);
            this.key = key;
            this.value = value;
        }
    }

    static final class Splat extends Node {
        final @Nullable Node value;

        Splat(int line, @Nullable Node value) {
            super(line);
            this.value = value;
        }
    }

    static final class DSplat extends Node {
        final @Nullable Node value;

        DSplat(int line, @Nullable Node value) {
            super(line);
            this.value = value;
        }
    }

    static final class BlockPass extends Node {
        final @Nullable Node value;

        BlockPass(int line, @Nullable Node value) {
            super(line);
            this.value = value;
        }
    }

    static final class Forward extends Node {
        Forward(int line) {
            super(line);
        }
    }

    static final class RangeLit extends Node {
        final @Nullable Node lo;
        final @Nullable Node hi;
        final boolean exclusive;

        RangeLit(int line, @Nullable Node lo, @Nullable Node hi, boolean exclusive) {
            super(line);
            this.lo = lo;
            this.hi = hi;
            this.exclusive = exclusive;
        }
    }

    enum VarKind { LOCAL, IVAR, GVAR, CVAR }

    static final class Var extends Node {
        final VarKind kind;
        final String name;
        final @Nullable LocalVar local;

        Var(int line, VarKind kind, String name, @Nullable LocalVar local) {
            super(line);
            this.kind = kind;
            this.name = name;
            this.local = local;
        }
    }

    static final class VarAsgn extends Node {
        final VarKind kind;
        final String name;
        final @Nullable LocalVar local;
        @Nullable Node value;

        VarAsgn(int line, VarKind kind, String name, @Nullable LocalVar local, @Nullable Node value) {
            super(line);
            this.kind = kind;
            this.name = name;
            this.local = local;
            this.value = value;
        }
    }

    static final class NthRef extends Node {
        final int n;

        NthRef(int line, int n) {
            super(line);
            this.n = n;
        }
    }

    static final class BackRef extends Node {
        final char kind;

        BackRef(int line, char kind) {
            super(line);
            this.kind = kind;
        }
    }

    static final class Const extends Node {
        final @Nullable Node scope;
        final String name;
        final boolean top;

        Const(int line, @Nullable Node scope, String name, boolean top) {
            super(line);
            this.scope = scope;
            this.name = name;
            this.top = top;
        }
    }

    static final class ConstAsgn extends Node {
        final Const target;
        @Nullable Node value;

        ConstAsgn(int line, Const target, @Nullable Node value) {
            super(line);
            this.target = target;
            this.value = value;
        }
    }

    static final int SAFE_NAV = 1;
    static final int VCALL = 2;
    static final int PARENS = 4;
    static final int SELF_RECV = 8;
    static final int ATTR_ASGN = 16;
    static final int COMMAND = 32;

    static final class Call extends Node {
        @Nullable Node recv;
        final String name;
        final List<Node> args;
        @Nullable Node blockArg;
        @Nullable Block block;
        int flags;
        int nameStart = -1;
        int nameEnd = -1;

        Call(int line, @Nullable Node recv, String name, List<Node> args, int flags) {
            super(line);
            this.recv = recv;
            this.name = name;
            this.args = args;
            this.flags = flags;
        }

        boolean has(int flag) {
            return (flags & flag) != 0;
        }
    }

    static final class Block extends Node {
        final Params params;
        final Node body;
        final Scope scope;
        final int endLine;
        final boolean lambda;

        Block(int line, Params params, Node body, Scope scope, int endLine, boolean lambda) {
            super(line);
            this.params = params;
            this.body = body;
            this.scope = scope;
            this.endLine = endLine;
            this.lambda = lambda;
        }
    }

    static final class Super extends Node {
        final @Nullable List<Node> args;
        @Nullable Node blockArg;
        @Nullable Block block;

        Super(int line, @Nullable List<Node> args) {
            super(line);
            this.args = args;
        }
    }

    static final class Yield extends Node {
        final List<Node> args;

        Yield(int line, List<Node> args) {
            super(line);
            this.args = args;
        }
    }

    static final class Not extends Node {
        final Node value;

        Not(int line, Node value) {
            super(line);
            this.value = value;
        }
    }

    static final class And extends Node {
        final Node left;
        final Node right;

        And(int line, Node left, Node right) {
            super(line);
            this.left = left;
            this.right = right;
        }
    }

    static final class Or extends Node {
        final Node left;
        final Node right;

        Or(int line, Node left, Node right) {
            super(line);
            this.left = left;
            this.right = right;
        }
    }

    static final class Defined extends Node {
        final Node value;

        Defined(int line, Node value) {
            super(line);
            this.value = value;
        }
    }

    static final class OpAsgn extends Node {
        final Node target;
        final String op;
        final Node value;

        OpAsgn(int line, Node target, String op, Node value) {
            super(line);
            this.target = target;
            this.op = op;
            this.value = value;
        }
    }

    static final class MAsgn extends Node {
        final Mlhs targets;
        final Node value;

        MAsgn(int line, Mlhs targets, Node value) {
            super(line);
            this.targets = targets;
            this.value = value;
        }
    }

    static final class Mlhs extends Node {
        final List<Node> targets = new ArrayList<>();

        Mlhs(int line) {
            super(line);
        }
    }

    static final class If extends Node {
        final Node cond;
        final @Nullable Node then;
        final @Nullable Node otherwise;

        If(int line, Node cond, @Nullable Node then, @Nullable Node otherwise) {
            super(line);
            this.cond = cond;
            this.then = then;
            this.otherwise = otherwise;
        }
    }

    static final class While extends Node {
        final Node cond;
        final @Nullable Node body;
        final boolean until;
        final boolean doWhile;

        While(int line, Node cond, @Nullable Node body, boolean until, boolean doWhile) {
            super(line);
            this.cond = cond;
            this.body = body;
            this.until = until;
            this.doWhile = doWhile;
        }
    }

    static final class For extends Node {
        final Node target;
        final Node iter;
        final @Nullable Node body;

        For(int line, Node target, Node iter, @Nullable Node body) {
            super(line);
            this.target = target;
            this.iter = iter;
            this.body = body;
        }
    }

    static final class Case extends Node {
        final @Nullable Node subject;
        final List<When> whens;
        final @Nullable Node otherwise;

        Case(int line, @Nullable Node subject, List<When> whens, @Nullable Node otherwise) {
            super(line);
            this.subject = subject;
            this.whens = whens;
            this.otherwise = otherwise;
        }
    }

    static final class When extends Node {
        final List<Node> values;
        final @Nullable Node body;

        When(int line, List<Node> values, @Nullable Node body) {
            super(line);
            this.values = values;
            this.body = body;
        }
    }

    static final class CaseIn extends Node {
        final Node subject;
        final List<InClause> clauses;
        final @Nullable Node otherwise;
        final boolean hasElse;

        CaseIn(int line, Node subject, List<InClause> clauses, @Nullable Node otherwise, boolean hasElse) {
            super(line);
            this.subject = subject;
            this.clauses = clauses;
            this.otherwise = otherwise;
            this.hasElse = hasElse;
        }
    }

    static final class InClause extends Node {
        final Node pattern;
        final @Nullable Node guard;
        final boolean unless;
        final @Nullable Node body;

        InClause(int line, Node pattern, @Nullable Node guard, boolean unless, @Nullable Node body) {
            super(line);
            this.pattern = pattern;
            this.guard = guard;
            this.unless = unless;
            this.body = body;
        }
    }

    static final class MatchPattern extends Node {
        final Node value;
        final Node pattern;
        final boolean raise;

        MatchPattern(int line, Node value, Node pattern, boolean raise) {
            super(line);
            this.value = value;
            this.pattern = pattern;
            this.raise = raise;
        }
    }

    static final class Body extends Node {
        final Node body;
        final List<Rescue> rescues;
        final @Nullable Node otherwise;
        final @Nullable Node ensure;

        Body(int line, Node body, List<Rescue> rescues, @Nullable Node otherwise, @Nullable Node ensure) {
            super(line);
            this.body = body;
            this.rescues = rescues;
            this.otherwise = otherwise;
            this.ensure = ensure;
        }
    }

    static final class Rescue extends Node {
        final List<Node> classes;
        final @Nullable Node target;
        final @Nullable Node body;

        Rescue(int line, List<Node> classes, @Nullable Node target, @Nullable Node body) {
            super(line);
            this.classes = classes;
            this.target = target;
            this.body = body;
        }
    }

    static final class BeginBlock extends Node {
        final Node body;

        BeginBlock(int line, Node body) {
            super(line);
            this.body = body;
        }
    }

    static final class Seq extends Node {
        final List<Node> stmts;

        Seq(int line, List<Node> stmts) {
            super(line);
            this.stmts = stmts;
        }
    }

    enum JumpKind { RETURN, BREAK, NEXT }

    static final class Jump extends Node {
        final JumpKind kind;
        final @Nullable Node value;

        Jump(int line, JumpKind kind, @Nullable Node value) {
            super(line);
            this.kind = kind;
            this.value = value;
        }
    }

    static final class Def extends Node {
        final @Nullable Node singleton;
        final String name;
        final Params params;
        final Node body;
        final Scope scope;
        final int endLine;

        Def(int line, @Nullable Node singleton, String name, Params params, Node body, Scope scope, int endLine) {
            super(line);
            this.singleton = singleton;
            this.name = name;
            this.params = params;
            this.body = body;
            this.scope = scope;
            this.endLine = endLine;
        }
    }

    enum ClassKind { CLASS, MODULE, SCLASS }

    static final class ClassDef extends Node {
        final ClassKind kind;
        final @Nullable Const path;
        final @Nullable Node superclass;
        final Node body;
        final Scope scope;
        final int endLine;

        ClassDef(int line, ClassKind kind, @Nullable Const path, @Nullable Node superclass, Node body, Scope scope, int endLine) {
            super(line);
            this.kind = kind;
            this.path = path;
            this.superclass = superclass;
            this.body = body;
            this.scope = scope;
            this.endLine = endLine;
        }
    }

    static final class Alias extends Node {
        final String newName;
        final String oldName;
        final boolean global;

        Alias(int line, String newName, String oldName, boolean global) {
            super(line);
            this.newName = newName;
            this.oldName = oldName;
            this.global = global;
        }
    }

    static final class Undef extends Node {
        final List<String> names;

        Undef(int line, List<String> names) {
            super(line);
            this.names = names;
        }
    }

    static final class PrePost extends Node {
        final boolean post;
        final Node body;
        final @Nullable Block block;

        PrePost(int line, boolean post, Node body, @Nullable Block block) {
            super(line);
            this.post = post;
            this.body = body;
            this.block = block;
        }
    }

    static final class PValue extends Node {
        final Node value;

        PValue(int line, Node value) {
            super(line);
            this.value = value;
        }
    }

    static final class PPin extends Node {
        final Node value;

        PPin(int line, Node value) {
            super(line);
            this.value = value;
        }
    }

    static final class PBind extends Node {
        final String name;
        final @Nullable LocalVar local;

        PBind(int line, String name, @Nullable LocalVar local) {
            super(line);
            this.name = name;
            this.local = local;
        }
    }

    static final class PRest extends Node {
        final @Nullable LocalVar local;

        PRest(int line, @Nullable LocalVar local) {
            super(line);
            this.local = local;
        }
    }

    static final class PArray extends Node {
        final @Nullable Node constant;
        final List<Node> pre;
        final @Nullable PRest rest;
        final List<Node> post;

        PArray(int line, @Nullable Node constant, List<Node> pre, @Nullable PRest rest, List<Node> post) {
            super(line);
            this.constant = constant;
            this.pre = pre;
            this.rest = rest;
            this.post = post;
        }
    }

    static final class PFind extends Node {
        final @Nullable Node constant;
        final PRest before;
        final List<Node> middle;
        final PRest after;

        PFind(int line, @Nullable Node constant, PRest before, List<Node> middle, PRest after) {
            super(line);
            this.constant = constant;
            this.before = before;
            this.middle = middle;
            this.after = after;
        }
    }

    static final class PHash extends Node {
        final @Nullable Node constant;
        final List<String> keys;
        final List<Node> values;
        final @Nullable LocalVar rest;
        final boolean hasRest;
        final boolean restNil;

        PHash(int line, @Nullable Node constant, List<String> keys, List<Node> values, @Nullable LocalVar rest, boolean hasRest, boolean restNil) {
            super(line);
            this.constant = constant;
            this.keys = keys;
            this.values = values;
            this.rest = rest;
            this.hasRest = hasRest;
            this.restNil = restNil;
        }
    }

    static final class PAlt extends Node {
        final List<Node> alts;

        PAlt(int line, List<Node> alts) {
            super(line);
            this.alts = alts;
        }
    }

    static final class PAs extends Node {
        final Node pattern;
        final LocalVar local;

        PAs(int line, Node pattern, LocalVar local) {
            super(line);
            this.pattern = pattern;
            this.local = local;
        }
    }
}
