// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

import dan200.computercraft.core.lang.Diagnostic;
import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.ruby.Node.*;
import dan200.computercraft.core.lang.ruby.Token.Kind;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

final class Parser {
    private static final int MAX_DEPTH = 1000;

    private final int[] lineStarts;
    private final Lexer lexer;
    private Token tok;
    private Token prev;
    private Scope scope;
    private int depth;
    private int noDo;
    private int inDef;
    private int inDefined;
    final List<Diagnostic> warnings = new ArrayList<>();
    final Scope mainScope;
    final boolean irb;
    private final List<Scope> scopes = new ArrayList<>();
    private boolean noInMatch;

    Parser(String src, boolean irb, Collection<String> irbLocals) {
        this.irb = irb;
        this.lineStarts = lineStarts(src);
        mainScope = newScope(Scope.Kind.MAIN, null, null);
        scope = mainScope;
        for (var name : irbLocals) {
            var local = mainScope.declare(name, 0, 0);
            local.read = true;
        }
        lexer = new Lexer(src, this::isLocal);
        tok = lexer.next();
        prev = tok;
    }

    private boolean isLocal(String name) {
        return scope.lookup(name) != null;
    }

    private Scope newScope(Scope.Kind kind, @Nullable Scope parent, @Nullable String method) {
        var created = new Scope(kind, parent, method);
        scopes.add(created);
        return created;
    }

    List<Scope> allScopes() {
        return scopes;
    }

    static int[] lineStarts(String src) {
        int count = 1;
        for (int i = 0; i < src.length(); i++) {
            if (src.charAt(i) == '\n') count++;
        }
        var starts = new int[count];
        int n = 1;
        for (int i = 0; i < src.length(); i++) {
            if (src.charAt(i) == '\n') starts[n++] = i + 1;
        }
        return starts;
    }

    int lineOf(int pos) {
        int lo = 0;
        int hi = lineStarts.length - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (lineStarts[mid] <= pos) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo + 1;
    }

    int columnOf(int pos) {
        return pos - lineStarts[lineOf(pos) - 1] + 1;
    }

    int lastLine() {
        return lineStarts.length;
    }

    boolean frozenLiterals() {
        return lexer.frozenLiterals;
    }

    int dataStart() {
        return lexer.dataStart;
    }

    private void advance() {
        Languages.checkCancelled();
        prev = tok;
        tok = lexer.next();
    }

    private boolean at(Kind kind) {
        Languages.checkCancelled();
        return tok.kind == kind;
    }

    private boolean atAny(Kind... kinds) {
        for (var kind : kinds) {
            if (tok.kind == kind) return true;
        }
        return false;
    }

    private boolean accept(Kind kind) {
        if (tok.kind != kind) return false;
        advance();
        return true;
    }

    private Token expect(Kind kind, String expecting) {
        if (tok.kind != kind) throw unexpected(expecting);
        var token = tok;
        advance();
        return token;
    }

    private int line() {
        return lineOf(tok.start);
    }

    private int line(Token token) {
        return lineOf(token.start);
    }

    CompileError unexpected(@Nullable String expecting) {
        var message = "syntax error, unexpected " + describe(tok) + (expecting == null ? "" : ", expecting " + expecting);
        return new CompileError(tok.start, Math.max(tok.end, tok.start + 1), message);
    }

    private CompileError error(Token token, String message) {
        return new CompileError(token.start, Math.max(token.end, token.start + 1), message);
    }

    static String describe(Token token) {
        return switch (token.kind) {
            case EOF -> "end-of-input";
            case NL -> "'\\n'";
            case SEMI -> "';'";
            case IDENT -> "local variable or method";
            case FID -> "method";
            case CONST -> "constant";
            case IVAR -> "instance variable";
            case GVAR -> "global variable";
            case CVAR -> "class variable";
            case NTH_REF -> "numbered reference";
            case BACK_REF -> "back reference";
            case INT -> "integer literal";
            case FLOAT -> "float literal";
            case CHAR -> "character literal";
            case STR_BEG, STR_CONTENT, STR_END, XSTR_BEG -> "string literal";
            case STR_DBEG -> "'#{'";
            case STR_DEND -> "'}'";
            case REGEXP_BEG, REGEXP_END -> "regexp literal";
            case WORDS_BEG, QWORDS_BEG -> "word list";
            case SYMBOLS_BEG, QSYMBOLS_BEG -> "symbol list";
            case SYMBOL, DSYM_BEG -> "symbol literal";
            case LABEL, LABEL_END -> "label";
            case K_IF_MOD -> "'if' modifier";
            case K_UNLESS_MOD -> "'unless' modifier";
            case K_WHILE_MOD -> "'while' modifier";
            case K_UNTIL_MOD -> "'until' modifier";
            case K_RESCUE_MOD -> "'rescue' modifier";
            case LPAREN, LPAREN_ARG, LPAREN_CALL -> "'('";
            case RPAREN -> "')'";
            case LBRACK, LBRACK_INDEX -> "'['";
            case RBRACK -> "']'";
            case LBRACE -> "'{'";
            case RBRACE -> "'}'";
            case COMMA -> "','";
            case DOT -> "'.'";
            case ANDDOT -> "'&.'";
            case COLON2, COLON3 -> "'::'";
            case COLON -> "':'";
            case QUESTION -> "'?'";
            case ASSIGN -> "'='";
            case ASSOC -> "'=>'";
            case LAMBDA -> "'->'";
            case DOT2, BDOT2 -> "'..'";
            case DOT3, BDOT3 -> "'...'";
            case STAR_SPLAT -> "'*'";
            case DSTAR -> "'**'";
            case AMPER_BLOCK -> "'&'";
            case UMINUS_NUM -> "'-'";
            case OP_ASGN -> "operator-assignment";
            case WORD_SEP -> "' '";
            default -> {
                if (token.kind.name().startsWith("K_")) yield "'" + token.text + "'";
                yield "'" + token.text + "'";
            }
        };
    }

    private void enter() {
        if (++depth > MAX_DEPTH) throw error(tok, "too deeply nested");
    }

    private void leave() {
        depth--;
    }

    private boolean atTerm() {
        return at(Kind.NL) || at(Kind.SEMI);
    }

    private void skipTerms() {
        while (at(Kind.NL) || at(Kind.SEMI)) advance();
    }

    private void skipNewlines() {
        while (at(Kind.NL)) advance();
    }

    Node parseProgram() {
        var body = parseStatements("end-of-input");
        if (!at(Kind.EOF)) throw unexpected("end-of-input");
        var first = new ArrayList<Node>();
        var rest = new ArrayList<Node>();
        for (var stmt : body.stmts) {
            if (stmt instanceof PrePost pp && !pp.post) {
                first.add(stmt);
            } else {
                rest.add(stmt);
            }
        }
        if (first.isEmpty()) return body;
        first.addAll(rest);
        return new Seq(body.line, first);
    }

    private static final Kind[] STOPS = {
        Kind.EOF, Kind.K_END, Kind.K_ELSE, Kind.K_ELSIF, Kind.K_WHEN, Kind.K_IN, Kind.K_RESCUE, Kind.K_ENSURE,
        Kind.RBRACE, Kind.RPAREN, Kind.STR_DEND, Kind.RBRACK,
    };

    private boolean atStop() {
        for (var kind : STOPS) {
            if (tok.kind == kind) return true;
        }
        return false;
    }

    private Seq parseStatements(String expecting) {
        int line = line();
        var stmts = new ArrayList<Node>();
        skipTerms();
        while (!atStop()) {
            stmts.add(parseStatement());
            if (atTerm()) {
                skipTerms();
                continue;
            }
            if (atStop()) break;
            throw unexpected(expecting);
        }
        return new Seq(stmts.isEmpty() ? line : stmts.get(0).line, stmts);
    }

    private Node parseStatement() {
        var node = parseExprStmt();
        while (true) {
            if (at(Kind.K_IF_MOD)) {
                advance();
                var cond = parseExprValue();
                node = new If(node.line, cond, node, null);
            } else if (at(Kind.K_UNLESS_MOD)) {
                advance();
                var cond = parseExprValue();
                node = new If(node.line, cond, null, node);
            } else if (at(Kind.K_WHILE_MOD)) {
                advance();
                var cond = parseExprValue();
                node = new While(node.line, cond, node, false, node instanceof BeginBlock);
            } else if (at(Kind.K_UNTIL_MOD)) {
                advance();
                var cond = parseExprValue();
                node = new While(node.line, cond, node, true, node instanceof BeginBlock);
            } else if (at(Kind.K_RESCUE_MOD)) {
                int line = line();
                advance();
                var handler = parseExprStmt();
                var rescue = new Rescue(line, List.of(), null, handler);
                node = new Body(node.line, node, List.of(rescue), null, null);
            } else {
                return node;
            }
        }
    }

    private Node parseExprValue() {
        return parseExprStmt();
    }

    private Node parseExprStmt() {
        int line = line();
        switch (tok.kind) {
            case K_ALIAS -> {
                return parseAlias();
            }
            case K_UNDEF -> {
                return parseUndef();
            }
            case K_BEGIN_UP, K_END_UP -> {
                boolean post = at(Kind.K_END_UP);
                var start = tok;
                advance();
                if (!at(Kind.LBRACE)) throw unexpected("'{'");
                advance();
                int saved = noDo;
                noDo = 0;
                Block block = null;
                Node body;
                if (post) {
                    var blockScope = newScope(Scope.Kind.BLOCK, scope, scope.method);
                    var outer = scope;
                    scope = blockScope;
                    body = parseStatements("'}'");
                    scope = outer;
                    block = new Block(line, new Params(), body, blockScope, line(), false);
                } else {
                    if (scope != mainScope) throw error(start, "BEGIN is permitted only at toplevel");
                    body = parseStatements("'}'");
                }
                noDo = saved;
                expect(Kind.RBRACE, "'}'");
                return new PrePost(line, post, body, block);
            }
            default -> {
            }
        }
        var left = parseNotExpr();
        while (at(Kind.K_AND) || at(Kind.K_OR)) {
            boolean and = at(Kind.K_AND);
            advance();
            skipNewlines();
            var right = parseNotExpr();
            left = and ? new And(left.line, left, right) : new Or(left.line, left, right);
        }
        return left;
    }

    private Node parseNotExpr() {
        if (at(Kind.K_NOT)) {
            int line = line();
            advance();
            if (at(Kind.LPAREN_CALL)) {
                advance();
                if (accept(Kind.RPAREN)) return new Not(line, new Lit(line, LitKind.NIL));
                var inner = parseStatementsUntil(Kind.RPAREN, "')'");
                expect(Kind.RPAREN, "')'");
                return parsePostfixOn(new Not(line, inner));
            }
            var value = parseNotExpr();
            return new Not(line, value);
        }
        return parseMasgnOrExpr();
    }

    private Node parseStatementsUntil(Kind end, String expecting) {
        int saved = noDo;
        noDo = 0;
        var seq = parseStatements(expecting);
        noDo = saved;
        if (!at(end)) throw unexpected(expecting);
        if (seq.stmts.size() == 1) return seq.stmts.get(0);
        return seq;
    }

    private Node parseMasgnOrExpr() {
        int line = line();
        if (at(Kind.STAR_SPLAT)) {
            var mlhs = new Mlhs(line);
            return parseMasgnRest(mlhs, true);
        }
        var first = parseArg();
        if (first instanceof Mlhs group && (at(Kind.COMMA) || at(Kind.ASSIGN))) {
            var mlhs = new Mlhs(line);
            mlhs.targets.add(group);
            if (at(Kind.ASSIGN)) return finishMasgn(mlhs);
            advance();
            return parseMasgnRest(mlhs, false);
        }
        if (at(Kind.COMMA) && isAssignable(first)) {
            var mlhs = new Mlhs(line);
            mlhs.targets.add(toTarget(first));
            advance();
            return parseMasgnRest(mlhs, false);
        }
        if (first instanceof Mlhs) {
            if (mlhsParen > 0 && at(Kind.RPAREN)) return first;
            throw unexpected("'='");
        }
        if (at(Kind.ASSOC) && !noInMatch) {
            advance();
            var pattern = parsePatternTop();
            return new MatchPattern(first.line, first, pattern, true);
        }
        if (at(Kind.K_IN) && !noInMatch) {
            advance();
            var pattern = parsePatternTop();
            return new MatchPattern(first.line, first, pattern, false);
        }
        return first;
    }

    private int mlhsParen;

    private Node parseMasgnRest(Mlhs mlhs, boolean startsWithSplat) {
        boolean first = startsWithSplat;
        while (true) {
            if (at(Kind.ASSIGN)) break;
            if (at(Kind.STAR_SPLAT) || first && at(Kind.STAR)) {
                int line = line();
                advance();
                if (at(Kind.COMMA) || at(Kind.ASSIGN)) {
                    mlhs.targets.add(new Splat(line, null));
                } else {
                    var target = parsePrimaryForTarget();
                    mlhs.targets.add(new Splat(line, toTarget(target)));
                }
            } else if (at(Kind.LPAREN) || at(Kind.LPAREN_ARG)) {
                mlhs.targets.add(parseMlhsGroup());
            } else {
                var target = parsePrimaryForTarget();
                mlhs.targets.add(toTarget(target));
            }
            first = false;
            if (!accept(Kind.COMMA)) break;
            if (mlhsParen > 0 && at(Kind.RPAREN)) break;
        }
        if (mlhsParen > 0 && at(Kind.RPAREN)) return mlhs;
        return finishMasgn(mlhs);
    }

    private Node finishMasgn(Mlhs mlhs) {
        expect(Kind.ASSIGN, "'='");
        skipNewlines();
        int line = line();
        var values = new ArrayList<Node>();
        boolean list = false;
        do {
            if (at(Kind.STAR_SPLAT)) {
                int l = line();
                advance();
                values.add(new Splat(l, parseArg()));
                list = true;
            } else {
                values.add(parseArg());
            }
            if (at(Kind.COMMA)) {
                list = true;
                advance();
                skipNewlines();
                continue;
            }
            break;
        } while (true);
        Node value = list ? new ArrayLit(line, values) : values.get(0);
        if (!list && at(Kind.K_RESCUE_MOD)) {
            int l = line();
            advance();
            var handler = parseArg();
            value = new Body(value.line, value, List.of(new Rescue(l, List.of(), null, handler)), null, null);
        }
        return new MAsgn(mlhs.line, mlhs, value);
    }

    private Mlhs parseMlhsGroup() {
        int line = line();
        advance();
        var mlhs = new Mlhs(line);
        while (true) {
            if (at(Kind.STAR_SPLAT) || at(Kind.STAR)) {
                int l = line();
                advance();
                if (at(Kind.COMMA) || at(Kind.RPAREN)) {
                    mlhs.targets.add(new Splat(l, null));
                } else {
                    mlhs.targets.add(new Splat(l, toTarget(parsePrimaryForTarget())));
                }
            } else if (at(Kind.LPAREN) || at(Kind.LPAREN_ARG)) {
                mlhs.targets.add(parseMlhsGroup());
            } else {
                mlhs.targets.add(toTarget(parsePrimaryForTarget()));
            }
            if (!accept(Kind.COMMA)) break;
            if (at(Kind.RPAREN)) break;
        }
        expect(Kind.RPAREN, "')'");
        return mlhs;
    }

    private Node parsePrimaryForTarget() {
        enter();
        try {
            var primary = parsePrimary();
            return parsePostfixOn(primary, false);
        } finally {
            leave();
        }
    }

    private boolean isAssignable(Node node) {
        if (node instanceof Var var) return var.kind != VarKind.LOCAL || var.local != null;
        if (node instanceof Const) return true;
        if (node instanceof Call call) {
            if (call.block != null || call.blockArg != null) return false;
            if (call.has(Node.VCALL)) return true;
            if (call.name.equals("[]") && call.recv != null) return true;
            return call.recv != null && call.args.isEmpty() && !call.has(Node.PARENS) && isIdentName(call.name);
        }
        return node instanceof Mlhs;
    }

    private static boolean isIdentName(String name) {
        if (name.isEmpty()) return false;
        char c = name.charAt(0);
        if (!(Character.isLetter(c) || c == '_' || c >= 0x80)) return false;
        char last = name.charAt(name.length() - 1);
        return last != '?' && last != '!' && last != '=';
    }

    private Node toTarget(Node node) {
        if (node instanceof Var var) {
            if (var.kind == VarKind.LOCAL) return new VarAsgn(var.line, VarKind.LOCAL, var.name, var.local, null);
            return new VarAsgn(var.line, var.kind, var.name, null, null);
        }
        if (node instanceof Const c) return new ConstAsgn(c.line, c, null);
        if (node instanceof Call call) {
            if (call.has(Node.VCALL)) {
                var local = declareLocal(call.name, call.nameStart >= 0 ? call.nameStart : prev.start, call.nameStart >= 0 ? call.nameEnd : prev.end);
                return new VarAsgn(call.line, VarKind.LOCAL, call.name, local, null);
            }
            if (call.name.equals("[]")) {
                return new Call(call.line, call.recv, "[]=", new ArrayList<>(call.args), Node.ATTR_ASGN | (call.flags & Node.SAFE_NAV));
            }
            if (call.recv != null && call.args.isEmpty()) {
                int flags = Node.ATTR_ASGN | (call.flags & (Node.SAFE_NAV | Node.SELF_RECV));
                return new Call(call.line, call.recv, call.name + "=", new ArrayList<>(), flags);
            }
        }
        if (node instanceof Mlhs) return node;
        if (node instanceof Lit lit && lit.kind == LitKind.SELF) throw new CompileError(tok.start, tok.end, "Can't change the value of self");
        if (node instanceof Lit lit && (lit.kind == LitKind.NIL || lit.kind == LitKind.TRUE || lit.kind == LitKind.FALSE)) {
            throw new CompileError(tok.start, tok.end, "Can't assign to " + lit.kind.name().toLowerCase(java.util.Locale.ROOT));
        }
        throw unexpected("'='");
    }

    private LocalVar declareLocal(String name, Token at) {
        return declareLocal(name, at.start, at.end);
    }

    private LocalVar declareLocal(String name, int start, int end) {
        var existing = scope.lookup(name);
        if (existing != null) return existing;
        return scope.declare(name, start, end);
    }

    private Node parseAlias() {
        int line = line();
        advance();
        if (at(Kind.GVAR) || at(Kind.BACK_REF) || at(Kind.NTH_REF)) {
            var newName = tok.text;
            advance();
            if (!(at(Kind.GVAR) || at(Kind.BACK_REF) || at(Kind.NTH_REF))) throw unexpected("global variable");
            var oldName = tok.text;
            advance();
            return new Alias(line, newName, oldName, true);
        }
        var newName = parseMethodNameItem();
        lexer.state = Lexer.State.FNAME;
        advance();
        var oldName = parseMethodNameItem();
        advance();
        return new Alias(line, newName, oldName, false);
    }

    private Node parseUndef() {
        int line = line();
        advance();
        var names = new ArrayList<String>();
        names.add(parseMethodNameItem());
        advance();
        while (at(Kind.COMMA)) {
            lexer.state = Lexer.State.FNAME;
            advance();
            names.add(parseMethodNameItem());
            advance();
        }
        return new Undef(line, names);
    }

    private String parseMethodNameItem() {
        return switch (tok.kind) {
            case IDENT, FID, CONST, SYMBOL -> tok.text;
            case DSYM_BEG -> throw error(tok, "dynamic symbols are not supported here");
            default -> {
                if (tok.kind.name().startsWith("K_") || isOperatorToken(tok.kind)) yield tok.text;
                throw unexpected("method name");
            }
        };
    }

    private static boolean isOperatorToken(Kind kind) {
        return switch (kind) {
            case PLUS, MINUS, STAR, POW, DIV, PERCENT, LSHFT, RSHFT, AMPER, PIPE, CARET, TILDE, BANG, UPLUS, UMINUS,
                EQ, EQQ, NEQ, MATCH, NMATCH, CMP, LT, LEQ, GT, GEQ, AREF, ASET, BACKTICK -> true;
            default -> false;
        };
    }

    Node parseArg() {
        enter();
        try {
            return parseTernary();
        } finally {
            leave();
        }
    }

    private Node parseTernary() {
        var cond = parseRange();
        if (at(Kind.QUESTION)) {
            advance();
            skipNewlines();
            var then = parseTernary();
            skipNewlines();
            if (at(Kind.LABEL)) {
                throw unexpected("':'");
            }
            expect(Kind.COLON, "':'");
            skipNewlines();
            var otherwise = parseTernary();
            return new If(cond.line, cond, then, otherwise);
        }
        return cond;
    }

    private boolean canStartExpr() {
        return switch (tok.kind) {
            case INT, FLOAT, UMINUS_NUM, STR_BEG, XSTR_BEG, REGEXP_BEG, WORDS_BEG, QWORDS_BEG, SYMBOLS_BEG, QSYMBOLS_BEG,
                DSYM_BEG, SYMBOL, CHAR, IDENT, FID, CONST, IVAR, GVAR, CVAR, NTH_REF, BACK_REF, K_NIL, K_TRUE, K_FALSE,
                K_SELF, K_FILE, K_LINE, K_ENCODING, K_DEFINED, K_NOT, LAMBDA, UMINUS, UPLUS, BANG, TILDE, LBRACK, LPAREN,
                LPAREN_ARG, COLON3, BDOT2, BDOT3, K_IF, K_UNLESS, K_WHILE, K_UNTIL, K_CASE, K_FOR, K_BEGIN, K_DEF,
                K_CLASS, K_MODULE, K_YIELD, K_SUPER, LBRACE, K_RETURN, K_BREAK, K_NEXT, K_REDO, K_RETRY -> true;
            default -> false;
        };
    }

    private Node parseRange() {
        if (at(Kind.BDOT2) || at(Kind.BDOT3)) {
            int line = line();
            boolean excl = at(Kind.BDOT3);
            advance();
            var hi = parseOrOp();
            return new RangeLit(line, null, hi, excl);
        }
        var lo = parseOrOp();
        if (at(Kind.DOT2) || at(Kind.DOT3)) {
            boolean excl = at(Kind.DOT3);
            advance();
            Node hi = null;
            if (canStartExpr() && !at(Kind.LBRACE) && !at(Kind.K_IF_MOD)) hi = parseOrOp();
            return new RangeLit(lo.line, lo, hi, excl);
        }
        return lo;
    }

    private Node parseOrOp() {
        var left = parseAndOp();
        while (at(Kind.OROP)) {
            advance();
            skipNewlines();
            var right = parseAndOp();
            left = new Or(left.line, left, right);
        }
        return left;
    }

    private Node parseAndOp() {
        var left = parseNotOp();
        while (at(Kind.ANDOP)) {
            advance();
            skipNewlines();
            var right = parseNotOp();
            left = new And(left.line, left, right);
        }
        return left;
    }

    private Node parseNotOp() {
        if (at(Kind.K_NOT)) {
            int line = line();
            advance();
            return new Not(line, parseNotOp());
        }
        return parseEquality();
    }

    private Node parseEquality() {
        var left = parseComparison();
        while (atAny(Kind.EQ, Kind.NEQ, Kind.EQQ, Kind.MATCH, Kind.NMATCH, Kind.CMP)) {
            var op = tok;
            advance();
            skipNewlines();
            var right = parseComparison();
            left = binary(left, op, right);
        }
        return left;
    }

    private Node binary(Node left, Token op, Node right) {
        String name = op.text;
        if (op.kind == Kind.NEQ) {
            var call = new Call(left.line, left, "!=", new ArrayList<>(List.of(right)), 0);
            return call;
        }
        if (op.kind == Kind.NMATCH) {
            return new Call(left.line, left, "!~", new ArrayList<>(List.of(right)), 0);
        }
        return new Call(left.line, left, name, new ArrayList<>(List.of(right)), 0);
    }

    private Node parseComparison() {
        var left = parseBitOr();
        while (atAny(Kind.LT, Kind.LEQ, Kind.GT, Kind.GEQ)) {
            var op = tok;
            advance();
            skipNewlines();
            var right = parseBitOr();
            left = binary(left, op, right);
        }
        return left;
    }

    private boolean noPipe;

    private Node parseBitOr() {
        var left = parseBitAnd();
        while ((at(Kind.PIPE) && !noPipe) || at(Kind.CARET)) {
            var op = tok;
            advance();
            skipNewlines();
            var right = parseBitAnd();
            left = binary(left, op, right);
        }
        return left;
    }

    private Node parseBitAnd() {
        var left = parseShift();
        while (at(Kind.AMPER)) {
            var op = tok;
            advance();
            skipNewlines();
            var right = parseShift();
            left = binary(left, op, right);
        }
        return left;
    }

    private Node parseShift() {
        var left = parseAdditive();
        while (atAny(Kind.LSHFT, Kind.RSHFT)) {
            var op = tok;
            advance();
            skipNewlines();
            var right = parseAdditive();
            left = binary(left, op, right);
        }
        return left;
    }

    private Node parseAdditive() {
        var left = parseMultiplicative();
        while (atAny(Kind.PLUS, Kind.MINUS)) {
            var op = tok;
            advance();
            skipNewlines();
            var right = parseMultiplicative();
            left = binary(left, op, right);
        }
        return left;
    }

    private Node parseMultiplicative() {
        var left = parseUnaryMinus();
        while (atAny(Kind.STAR, Kind.DIV, Kind.PERCENT)) {
            var op = tok;
            advance();
            skipNewlines();
            var right = parseUnaryMinus();
            left = binary(left, op, right);
        }
        return left;
    }

    private Node parseUnaryMinus() {
        enter();
        try {
            if (at(Kind.UMINUS)) {
                int line = line();
                advance();
                var operand = parseUnaryMinus();
                return new Call(line, operand, "-@", new ArrayList<>(), 0);
            }
            if (at(Kind.UMINUS_NUM)) {
                int line = line();
                advance();
                if (!at(Kind.INT) && !at(Kind.FLOAT)) throw unexpected(null);
                var number = tok;
                advance();
                var literal = new Num(line, -number.num, number.kind == Kind.FLOAT);
                if (number.kind == Kind.INT) literal.bigText = bigText(number.text, true);
                if (at(Kind.POW)) {
                    advance();
                    skipNewlines();
                    var exponent = parseUnaryMinus();
                    var positive = new Num(line, number.num, number.kind == Kind.FLOAT);
                    if (number.kind == Kind.INT) positive.bigText = bigText(number.text, false);
                    var pow = new Call(line, positive, "**", new ArrayList<>(List.of(exponent)), 0);
                    return new Call(line, pow, "-@", new ArrayList<>(), 0);
                }
                var postfix = parsePostfixOn(literal);
                return finishPow(postfix);
            }
            return parsePow();
        } finally {
            leave();
        }
    }

    private Node parsePow() {
        var base = parseUnary();
        return finishPow(base);
    }

    private Node finishPow(Node base) {
        if (at(Kind.POW)) {
            advance();
            skipNewlines();
            var exponent = parseUnaryMinus();
            return new Call(base.line, base, "**", new ArrayList<>(List.of(exponent)), 0);
        }
        return base;
    }

    private Node parseUnary() {
        enter();
        try {
            int line = line();
            switch (tok.kind) {
                case BANG -> {
                    advance();
                    var operand = parseUnary();
                    return new Not(line, operand);
                }
                case TILDE -> {
                    advance();
                    return new Call(line, parseUnary(), "~", new ArrayList<>(), 0);
                }
                case UPLUS -> {
                    advance();
                    return new Call(line, parseUnary(), "+@", new ArrayList<>(), 0);
                }
                case UMINUS -> {
                    advance();
                    return new Call(line, parseUnary(), "-@", new ArrayList<>(), 0);
                }
                default -> {
                    var primary = parsePrimary();
                    return parsePostfixOn(primary);
                }
            }
        } finally {
            leave();
        }
    }

    private Node parsePostfixOn(Node node) {
        return parsePostfixOn(node, true);
    }

    private Node parsePostfixOn(Node node, boolean allowAsgn) {
        while (true) {
            switch (tok.kind) {
                case DOT, ANDDOT -> {
                    boolean safe = at(Kind.ANDDOT);
                    advance();
                    skipNewlines();
                    node = parseMethodAfterDot(node, safe);
                }
                case COLON2 -> {
                    advance();
                    if (at(Kind.CONST)) {
                        var name = tok.text;
                        int line = line();
                        advance();
                        if (at(Kind.LPAREN_CALL)) {
                            var call = new Call(line, node, name, new ArrayList<>(), 0);
                            parseParenArgs(call);
                            parseBlockIfAny(call);
                            node = call;
                        } else {
                            node = new Const(line, node, name, false);
                        }
                    } else {
                        node = parseMethodAfterDot(node, false);
                    }
                }
                case LBRACK_INDEX -> {
                    int line = line();
                    advance();
                    int saved = noDo;
                    noDo = 0;
                    skipNewlines();
                    var args = new ArrayList<Node>();
                    if (!at(Kind.RBRACK)) parseArgList(args, Kind.RBRACK);
                    skipNewlines();
                    noDo = saved;
                    expect(Kind.RBRACK, "']'");
                    var call = new Call(line, node, "[]", args, 0);
                    node = call;
                    if (at(Kind.LBRACE)) {
                        return node;
                    }
                }
                default -> {
                    if (allowAsgn && (at(Kind.ASSIGN) || at(Kind.OP_ASGN))) return parseAssignment(node);
                    return node;
                }
            }
        }
    }

    private Node parseMethodAfterDot(Node recv, boolean safe) {
        int line = line();
        String name;
        if (at(Kind.LPAREN_CALL) || at(Kind.LPAREN)) {
            name = "call";
        } else {
            switch (tok.kind) {
                case IDENT, FID, CONST -> name = tok.text;
                default -> {
                    if (tok.kind.name().startsWith("K_") || isOperatorToken(tok.kind)) {
                        name = tok.text;
                    } else {
                        throw unexpected(null);
                    }
                }
            }
            advance();
        }
        int flags = safe ? Node.SAFE_NAV : 0;
        if (recv instanceof Lit lit && lit.kind == LitKind.SELF) flags |= Node.SELF_RECV;
        var call = new Call(line, recv, name, new ArrayList<>(), flags);
        if (at(Kind.LPAREN_CALL)) {
            parseParenArgs(call);
        } else if ((at(Kind.ASSIGN) || at(Kind.OP_ASGN)) && isIdentName(name)) {
            return call;
        } else if (canStartCommandArg()) {
            parseCommandArgs(call);
            return call;
        }
        parseBlockIfAny(call);
        return call;
    }

    private void parseBlockIfAny(Call call) {
        if (at(Kind.LBRACE)) {
            call.block = parseBraceBlock(false);
        } else if (at(Kind.K_DO) && noDo == 0) {
            call.block = parseDoBlock(false);
        }
        if (call.block != null && call.blockArg != null) {
            throw new CompileError(tok.start, tok.end, "both block arg and actual block given");
        }
    }

    private Node parseAssignment(Node target) {
        var op = tok;
        if (!isAssignable(target)) {
            if (target instanceof Lit lit && lit.kind == LitKind.SELF) throw error(op, "Can't change the value of self");
            if (target instanceof Lit lit && lit.kind == LitKind.NIL) throw error(op, "Can't assign to nil");
            if (target instanceof Lit lit && lit.kind == LitKind.TRUE) throw error(op, "Can't assign to true");
            if (target instanceof Lit lit && lit.kind == LitKind.FALSE) throw error(op, "Can't assign to false");
            if (target instanceof NthRef || target instanceof BackRef) throw error(op, "Can't set variable " + "$" + (target instanceof NthRef n ? String.valueOf(n.n) : String.valueOf(((BackRef) target).kind)));
            throw unexpected(null);
        }
        if (target instanceof Mlhs) throw unexpected(null);
        advance();
        skipNewlines();
        if (op.kind == Kind.ASSIGN) {
            var assigned = toTarget(target);
            Node value = parseAsgnValue();
            if (assigned instanceof VarAsgn var) {
                var.value = value;
                return var;
            }
            if (assigned instanceof ConstAsgn c) {
                if (inDef > 0) throw error(op, "dynamic constant assignment");
                c.value = value;
                return c;
            }
            if (assigned instanceof Call call) {
                call.args.add(value);
                return call;
            }
            throw unexpected(null);
        }
        Node t = target;
        if (target instanceof Call call && call.has(Node.VCALL)) {
            var local = declareLocal(call.name, call.nameStart >= 0 ? call.nameStart : prev.start, call.nameStart >= 0 ? call.nameEnd : prev.end);
            t = new Var(call.line, VarKind.LOCAL, call.name, local);
            local.read = true;
        }
        Node value = parseAsgnValue();
        return new OpAsgn(target.line, t, op.text, value);
    }

    private Node parseAsgnValue() {
        int line = line();
        Node value;
        if (at(Kind.STAR_SPLAT)) {
            var values = new ArrayList<Node>();
            int l = line();
            advance();
            values.add(new Splat(l, parseArg()));
            while (accept(Kind.COMMA)) {
                skipNewlines();
                values.add(parseSplatOrArg());
            }
            return new ArrayLit(line, values);
        }
        value = parseArg();
        if (at(Kind.COMMA) && rhsListAllowed()) {
            var values = new ArrayList<Node>();
            values.add(value);
            while (accept(Kind.COMMA)) {
                skipNewlines();
                values.add(parseSplatOrArg());
            }
            return new ArrayLit(line, values);
        }
        if (at(Kind.K_RESCUE_MOD)) {
            int l = line();
            advance();
            var handler = parseArg();
            value = new Body(value.line, value, List.of(new Rescue(l, List.of(), null, handler)), null, null);
        }
        return value;
    }

    private int argDepth;

    private boolean rhsListAllowed() {
        return argDepth == 0;
    }

    private Node parseSplatOrArg() {
        if (at(Kind.STAR_SPLAT)) {
            int line = line();
            advance();
            return new Splat(line, parseArg());
        }
        return parseArg();
    }

    private boolean canStartCommandArg() {
        if (tok.kind == Kind.LBRACE || tok.kind == Kind.K_DO) return false;
        return switch (tok.kind) {
            case INT, FLOAT, UMINUS_NUM, STR_BEG, XSTR_BEG, REGEXP_BEG, WORDS_BEG, QWORDS_BEG, SYMBOLS_BEG, QSYMBOLS_BEG,
                DSYM_BEG, SYMBOL, CHAR, IDENT, FID, CONST, IVAR, GVAR, CVAR, NTH_REF, BACK_REF, LABEL, K_NIL, K_TRUE,
                K_FALSE, K_SELF, K_FILE, K_LINE, K_ENCODING, K_DEFINED, K_NOT, LAMBDA, UMINUS, UPLUS, BANG, TILDE,
                STAR_SPLAT, DSTAR, AMPER_BLOCK, LBRACK, LPAREN_ARG, COLON3, BDOT2, BDOT3, K_SUPER, K_YIELD, K_DEF,
                K_CASE, K_BEGIN, K_IF, K_UNLESS, K_WHILE, K_UNTIL, K_FOR -> tok.spaceBefore || tok.kind == Kind.LPAREN_ARG;
            default -> false;
        };
    }

    private void parseParenArgs(Call call) {
        expect(Kind.LPAREN_CALL, "'('");
        call.flags |= Node.PARENS;
        int saved = noDo;
        noDo = 0;
        argDepth++;
        try {
            skipNewlines();
            if (!at(Kind.RPAREN)) parseArgList(call.args, Kind.RPAREN);
            skipNewlines();
            expect(Kind.RPAREN, "')'");
        } finally {
            argDepth--;
            noDo = saved;
        }
        extractBlockArg(call);
    }

    private void extractBlockArg(Call call) {
        if (!call.args.isEmpty() && call.args.get(call.args.size() - 1) instanceof BlockPass pass) {
            call.args.remove(call.args.size() - 1);
            call.blockArg = pass;
        }
    }

    private void parseCommandArgs(Call call) {
        int saved = noDo;
        noDo++;
        argDepth++;
        call.flags |= Node.COMMAND;
        try {
            parseArgList(call.args, null);
        } finally {
            argDepth--;
            noDo = saved;
        }
        extractBlockArg(call);
        if (call.blockArg == null && noDo == 0 && at(Kind.K_DO)) call.block = parseDoBlock(false);
    }

    private void anonymous(String name, String what) {
        if (scope.lookup(name) == null) throw error(prev, "no anonymous " + what + " parameter");
    }

    private void parseArgList(List<Node> out, @Nullable Kind end) {
        HashLit keywords = null;
        while (true) {
            if (end != null && at(end)) break;
            int line = line();
            if (at(Kind.AMPER_BLOCK)) {
                advance();
                if (at(Kind.RPAREN) || at(Kind.COMMA) || (end == null && !canStartExpr())) {
                    anonymous("&", "block");
                    out.add(new BlockPass(line, null));
                } else {
                    out.add(new BlockPass(line, parseArg()));
                }
                break;
            }
            if (at(Kind.STAR_SPLAT)) {
                advance();
                if (at(Kind.RPAREN) || at(Kind.COMMA) || at(Kind.RBRACK)) {
                    anonymous("*", "rest");
                    out.add(new Splat(line, null));
                } else {
                    out.add(new Splat(line, parseArg()));
                }
            } else if (at(Kind.DSTAR)) {
                advance();
                if (keywords == null) {
                    keywords = new HashLit(line, new ArrayList<>(), false);
                    out.add(keywords);
                }
                if (at(Kind.RPAREN) || at(Kind.COMMA)) {
                    anonymous("**", "keyword rest");
                    keywords.items.add(new DSplat(line, null));
                } else {
                    keywords.items.add(new DSplat(line, parseArg()));
                }
            } else if (at(Kind.DOT3) || at(Kind.BDOT3)) {
                advance();
                out.add(new Forward(line));
            } else if (at(Kind.LABEL)) {
                var label = tok;
                advance();
                skipNewlines();
                if (keywords == null) {
                    keywords = new HashLit(line, new ArrayList<>(), false);
                    out.add(keywords);
                }
                Node value;
                if (at(Kind.COMMA) || (end != null && at(end)) || (end == null && !canStartExpr())) {
                    value = shorthandValue(label);
                } else {
                    value = parseArgNoList();
                }
                keywords.items.add(new Pair(line, new Sym(line, label.text), value));
            } else {
                var value = parseArgNoList();
                if (value instanceof StrLabel label) {
                    if (keywords == null) {
                        keywords = new HashLit(line, new ArrayList<>(), false);
                        out.add(keywords);
                    }
                    skipNewlines();
                    keywords.items.add(new Pair(line, label.key, parseArgNoList()));
                } else if (at(Kind.ASSOC)) {
                    advance();
                    skipNewlines();
                    if (keywords == null) {
                        keywords = new HashLit(line, new ArrayList<>(), false);
                        out.add(keywords);
                    }
                    keywords.items.add(new Pair(line, value, parseArgNoList()));
                } else {
                    if (keywords != null) {
                        keywords = null;
                    }
                    out.add(value);
                }
            }
            if (!at(Kind.COMMA)) break;
            advance();
            skipNewlines();
        }
    }

    private Node parseArgNoList() {
        argDepth++;
        try {
            return parseArg();
        } finally {
            argDepth--;
        }
    }

    private Node shorthandValue(Token label) {
        int line = line(label);
        var name = label.text;
        if (Character.isUpperCase(name.charAt(0))) return new Const(line, null, name, false);
        var local = scope.lookup(name);
        if (local != null) {
            local.read = true;
            return new Var(line, VarKind.LOCAL, name, local);
        }
        return new Call(line, null, name, new ArrayList<>(), Node.VCALL);
    }

    static final class StrLabel extends Node {
        final Node key;

        StrLabel(int line, Node key) {
            super(line);
            this.key = key;
        }
    }

    static @Nullable String bigText(String text, boolean negative) {
        var t = text.replace("_", "").toLowerCase(java.util.Locale.ROOT);
        int radix = 10;
        if (t.startsWith("0x")) {
            radix = 16;
            t = t.substring(2);
        } else if (t.startsWith("0b")) {
            radix = 2;
            t = t.substring(2);
        } else if (t.startsWith("0o")) {
            radix = 8;
            t = t.substring(2);
        } else if (t.startsWith("0d")) {
            t = t.substring(2);
        } else if (t.length() > 1 && t.startsWith("0")) {
            radix = 8;
            t = t.substring(1);
        }
        final int base = radix;
        if (t.isEmpty() || !t.chars().allMatch(c -> Character.digit(c, base) >= 0)) return null;
        java.math.BigInteger value;
        try {
            value = new java.math.BigInteger(t, base);
        } catch (NumberFormatException e) {
            return null;
        }
        if (value.bitLength() <= 53) return null;
        return (negative ? "-" : "") + value;
    }

    private Node parsePrimary() {
        int line = line();
        var start = tok;
        switch (tok.kind) {
            case INT, FLOAT -> {
                advance();
                var num = new Num(line, start.num, start.kind == Kind.FLOAT);
                if (start.kind == Kind.INT) num.bigText = bigText(start.text, false);
                char suffix = start.text.charAt(start.text.length() - 1);
                if (suffix != 'r' && suffix != 'i') return num;
                var args = new ArrayList<Node>();
                if (suffix == 'i') args.add(new Num(line, 0, false));
                args.add(num);
                return new Call(line, null, suffix == 'r' ? "Rational" : "Complex", args, Node.PARENS);
            }
            case STR_BEG -> {
                return parseStringLiteral();
            }
            case XSTR_BEG -> {
                advance();
                var parts = parseStringParts();
                expect(Kind.STR_END, "string end");
                return new XStr(line, parts);
            }
            case CHAR -> {
                advance();
                return new Str(line, start.text);
            }
            case REGEXP_BEG -> {
                advance();
                var parts = parseStringParts();
                if (!at(Kind.REGEXP_END)) throw unexpected("regexp end");
                var flags = tok.text;
                advance();
                return new Regex(line, parts, flags);
            }
            case WORDS_BEG, QWORDS_BEG, SYMBOLS_BEG, QSYMBOLS_BEG -> {
                return parseWords();
            }
            case SYMBOL -> {
                advance();
                return new Sym(line, start.text);
            }
            case DSYM_BEG -> {
                advance();
                var parts = parseStringParts();
                expect(Kind.STR_END, "string end");
                if (parts.isEmpty()) return new Sym(line, "");
                if (parts.size() == 1 && parts.get(0) instanceof Str str) return new Sym(line, str.value);
                return new DSym(line, parts);
            }
            case IVAR -> {
                advance();
                return new Var(line, VarKind.IVAR, start.text, null);
            }
            case GVAR -> {
                advance();
                return new Var(line, VarKind.GVAR, start.text, null);
            }
            case CVAR -> {
                advance();
                return new Var(line, VarKind.CVAR, start.text, null);
            }
            case NTH_REF -> {
                advance();
                return new NthRef(line, (int) start.num);
            }
            case BACK_REF -> {
                advance();
                return new BackRef(line, start.text.charAt(1));
            }
            case K_NIL -> {
                advance();
                return new Lit(line, LitKind.NIL);
            }
            case K_TRUE -> {
                advance();
                return new Lit(line, LitKind.TRUE);
            }
            case K_FALSE -> {
                advance();
                return new Lit(line, LitKind.FALSE);
            }
            case K_SELF -> {
                advance();
                return new Lit(line, LitKind.SELF);
            }
            case K_FILE -> {
                advance();
                return new Lit(line, LitKind.FILE);
            }
            case K_LINE -> {
                advance();
                return new Num(line, line, false);
            }
            case K_ENCODING -> {
                advance();
                return new Lit(line, LitKind.ENCODING);
            }
            case IDENT, FID -> {
                return parseIdentifier();
            }
            case CONST -> {
                advance();
                if (at(Kind.LPAREN_CALL)) {
                    var call = new Call(line, null, start.text, new ArrayList<>(), 0);
                    parseParenArgs(call);
                    parseBlockIfAny(call);
                    return call;
                }
                return new Const(line, null, start.text, false);
            }
            case COLON3 -> {
                advance();
                if (!at(Kind.CONST)) throw unexpected("constant");
                var name = tok.text;
                advance();
                return new Const(line, null, name, true);
            }
            case LPAREN, LPAREN_ARG -> {
                return parseParen();
            }
            case LBRACK -> {
                advance();
                int saved = noDo;
                noDo = 0;
                argDepth++;
                var elems = new ArrayList<Node>();
                try {
                    skipNewlines();
                    if (!at(Kind.RBRACK)) parseArgList(elems, Kind.RBRACK);
                    skipNewlines();
                    expect(Kind.RBRACK, "']'");
                } finally {
                    argDepth--;
                    noDo = saved;
                }
                for (var elem : elems) {
                    if (elem instanceof BlockPass) throw new CompileError(start.start, start.end, "block argument should not be given");
                }
                return new ArrayLit(line, elems);
            }
            case LBRACE -> {
                return parseHash();
            }
            case LAMBDA -> {
                return parseLambda();
            }
            case K_DEFINED -> {
                advance();
                inDefined++;
                try {
                    if (at(Kind.LPAREN_CALL) || at(Kind.LPAREN) || at(Kind.LPAREN_ARG)) {
                        advance();
                        skipNewlines();
                        var value = parseStatementsUntil(Kind.RPAREN, "')'");
                        expect(Kind.RPAREN, "')'");
                        return new Defined(line, value);
                    }
                    return new Defined(line, parseArg());
                } finally {
                    inDefined--;
                }
            }
            case K_NOT -> {
                advance();
                if (at(Kind.LPAREN_CALL) || at(Kind.LPAREN)) {
                    advance();
                    if (accept(Kind.RPAREN)) return new Not(line, new Lit(line, LitKind.NIL));
                    var value = parseStatementsUntil(Kind.RPAREN, "')'");
                    expect(Kind.RPAREN, "')'");
                    return new Not(line, value);
                }
                return new Not(line, parseArg());
            }
            case K_IF, K_UNLESS -> {
                return parseIf();
            }
            case K_WHILE, K_UNTIL -> {
                return parseWhile();
            }
            case K_CASE -> {
                return parseCase();
            }
            case K_FOR -> {
                return parseFor();
            }
            case K_BEGIN -> {
                advance();
                var body = parseBody("'end'");
                expect(Kind.K_END, "'end'");
                return new BeginBlock(line, body);
            }
            case K_DEF -> {
                return parseDef();
            }
            case K_CLASS -> {
                return parseClass();
            }
            case K_MODULE -> {
                return parseModule();
            }
            case K_RETURN, K_BREAK, K_NEXT -> {
                return parseJump();
            }
            case K_REDO -> {
                advance();
                return new Lit(line, LitKind.REDO);
            }
            case K_RETRY -> {
                advance();
                return new Lit(line, LitKind.RETRY);
            }
            case K_YIELD -> {
                if (inDef == 0 && inDefined == 0) throw error(tok, "Invalid yield");
                advance();
                var args = new ArrayList<Node>();
                if (at(Kind.LPAREN_CALL)) {
                    var call = new Call(line, null, "yield", args, 0);
                    parseParenArgs(call);
                    if (call.blockArg != null) throw error(start, "block argument should not be given");
                } else if (canStartCommandArg()) {
                    var call = new Call(line, null, "yield", args, 0);
                    int saved = noDo;
                    noDo++;
                    argDepth++;
                    try {
                        parseArgList(args, null);
                    } finally {
                        argDepth--;
                        noDo = saved;
                    }
                    extractBlockArg(call);
                }
                return new Yield(line, args);
            }
            case K_SUPER -> {
                advance();
                Super node;
                if (at(Kind.LPAREN_CALL)) {
                    var call = new Call(line, null, "super", new ArrayList<>(), 0);
                    parseParenArgs(call);
                    node = new Super(line, call.args);
                    node.blockArg = call.blockArg;
                } else if (canStartCommandArg()) {
                    var call = new Call(line, null, "super", new ArrayList<>(), 0);
                    int saved = noDo;
                    noDo++;
                    argDepth++;
                    try {
                        parseArgList(call.args, null);
                    } finally {
                        argDepth--;
                        noDo = saved;
                    }
                    extractBlockArg(call);
                    node = new Super(line, call.args);
                    node.blockArg = call.blockArg;
                } else {
                    node = new Super(line, null);
                }
                if (at(Kind.LBRACE)) {
                    node.block = parseBraceBlock(false);
                } else if (at(Kind.K_DO) && noDo == 0) {
                    node.block = parseDoBlock(false);
                }
                return node;
            }
            case LABEL -> throw unexpected(null);
            case STAR_SPLAT, STAR -> throw unexpected(null);
            default -> throw unexpected(null);
        }
    }

    private Node parseIdentifier() {
        int line = line();
        var start = tok;
        var name = tok.text;
        boolean fid = tok.kind == Kind.FID;
        advance();
        if (!fid) {
            var local = scope.lookup(name);
            if (local != null && !at(Kind.LPAREN_CALL)) {
                local.read = true;
                return new Var(line, VarKind.LOCAL, name, local);
            }
            if (local == null && scope.isBlock() && !scope.explicitParams && !at(Kind.LPAREN_CALL) && !canStartCommandArg()) {
                if (name.length() == 2 && name.charAt(0) == '_' && name.charAt(1) >= '1' && name.charAt(1) <= '9') {
                    int n = name.charAt(1) - '0';
                    var implicit = implicitParam(name, start);
                    scope.numbered = Math.max(scope.numbered, n);
                    implicit.read = true;
                    return new Var(line, VarKind.LOCAL, name, implicit);
                }
                if (name.equals("it") && !at(Kind.ASSIGN) && !at(Kind.OP_ASGN) && scope.numbered == 0) {
                    var implicit = implicitParam(name, start);
                    scope.usesIt = true;
                    implicit.read = true;
                    return new Var(line, VarKind.LOCAL, name, implicit);
                }
            }
        }
        var call = new Call(line, null, name, new ArrayList<>(), 0);
        if (at(Kind.LPAREN_CALL)) {
            parseParenArgs(call);
            parseBlockIfAny(call);
            return call;
        }
        if (canStartCommandArg()) {
            parseCommandArgs(call);
            return call;
        }
        if (!fid) call.flags |= Node.VCALL;
        call.nameStart = start.start;
        call.nameEnd = start.end;
        if (at(Kind.LBRACE) || (at(Kind.K_DO) && noDo == 0)) {
            call.flags &= ~Node.VCALL;
            parseBlockIfAny(call);
        }
        return call;
    }

    private LocalVar implicitParam(String name, Token at) {
        var local = scope.own(name);
        if (local != null) return local;
        local = scope.declare(name, at.start, at.end);
        local.param = true;
        return local;
    }

    private Node parseParen() {
        int line = line();
        advance();
        int saved = noDo;
        noDo = 0;
        try {
            skipTerms();
            if (at(Kind.RPAREN)) {
                advance();
                return new Lit(line, LitKind.NIL);
            }
            var stmts = new ArrayList<Node>();
            while (true) {
                if (at(Kind.STAR_SPLAT)) {
                    var mlhs = new Mlhs(line);
                    parseMlhsInner(mlhs);
                    expect(Kind.RPAREN, "')'");
                    return mlhs;
                }
                Node stmt;
                if (stmts.isEmpty()) {
                    mlhsParen++;
                    try {
                        stmt = parseStatement();
                    } finally {
                        mlhsParen--;
                    }
                    if (stmt instanceof Mlhs group) {
                        expect(Kind.RPAREN, "')'");
                        return group;
                    }
                } else {
                    stmt = parseStatement();
                }
                if (stmts.isEmpty() && at(Kind.COMMA) && isAssignable(stmt)) {
                    var mlhs = new Mlhs(line);
                    mlhs.targets.add(toTarget(stmt));
                    advance();
                    if (!at(Kind.RPAREN)) parseMlhsInner(mlhs);
                    expect(Kind.RPAREN, "')'");
                    return mlhs;
                }
                stmts.add(stmt);
                if (atTerm()) {
                    skipTerms();
                    if (at(Kind.RPAREN)) break;
                    continue;
                }
                break;
            }
            expect(Kind.RPAREN, "')'");
            if (stmts.size() == 1) {
                var only = stmts.get(0);
                return new Seq(only.line, stmts);
            }
            return new Seq(line, stmts);
        } finally {
            noDo = saved;
        }
    }

    private void parseMlhsInner(Mlhs mlhs) {
        while (true) {
            if (at(Kind.STAR_SPLAT) || at(Kind.STAR)) {
                int l = line();
                advance();
                if (at(Kind.COMMA) || at(Kind.RPAREN)) {
                    mlhs.targets.add(new Splat(l, null));
                } else {
                    mlhs.targets.add(new Splat(l, toTarget(parsePrimaryForTarget())));
                }
            } else if (at(Kind.LPAREN) || at(Kind.LPAREN_ARG)) {
                mlhs.targets.add(parseMlhsGroup());
            } else {
                mlhs.targets.add(toTarget(parsePrimaryForTarget()));
            }
            if (!accept(Kind.COMMA)) break;
            if (at(Kind.RPAREN)) break;
        }
    }

    private Node parseStringLiteral() {
        int line = line();
        Node result = null;
        while (at(Kind.STR_BEG)) {
            advance();
            var parts = parseStringParts();
            boolean label = at(Kind.LABEL_END);
            if (!at(Kind.STR_END) && !label) throw unexpected("string end");
            advance();
            Node node = makeString(line, parts);
            if (label) {
                if (result != null) node = concat(line, result, node);
                Node key = node instanceof Str str ? new Sym(line, str.value) : new DSym(line, ((DStr) node).parts);
                return new StrLabel(line, key);
            }
            result = result == null ? node : concat(line, result, node);
        }
        return result == null ? new Str(line, "") : result;
    }

    private static Node makeString(int line, List<Node> parts) {
        if (parts.isEmpty()) return new Str(line, "");
        if (parts.size() == 1 && parts.get(0) instanceof Str str) return new Str(line, str.value);
        return new DStr(line, parts);
    }

    private static Node concat(int line, Node a, Node b) {
        var parts = new ArrayList<Node>();
        if (a instanceof Str sa) parts.add(sa);
        if (a instanceof DStr da) parts.addAll(da.parts);
        if (b instanceof Str sb) parts.add(sb);
        if (b instanceof DStr db) parts.addAll(db.parts);
        return makeString(line, mergeStrings(parts));
    }

    private static List<Node> mergeStrings(List<Node> parts) {
        var out = new ArrayList<Node>();
        for (var part : parts) {
            if (part instanceof Str str && !out.isEmpty() && out.get(out.size() - 1) instanceof Str last) {
                out.set(out.size() - 1, new Str(last.line, last.value + str.value));
            } else {
                out.add(part);
            }
        }
        return out;
    }

    private List<Node> parseStringParts() {
        var parts = new ArrayList<Node>();
        while (true) {
            int line = line();
            if (at(Kind.STR_CONTENT)) {
                parts.add(new Str(line, tok.text));
                advance();
            } else if (at(Kind.STR_DBEG)) {
                advance();
                int saved = noDo;
                int savedArg = argDepth;
                noDo = 0;
                argDepth = 0;
                enter();
                try {
                    var body = parseStatements("'}'");
                    if (!at(Kind.STR_DEND)) throw unexpected("'}'");
                    advance();
                    parts.add(body.stmts.size() == 1 ? body.stmts.get(0) : body);
                } finally {
                    leave();
                    noDo = saved;
                    argDepth = savedArg;
                }
            } else if (at(Kind.STR_DVAR)) {
                advance();
                var var = tok;
                advance();
                switch (var.kind) {
                    case IVAR -> parts.add(new Var(line, VarKind.IVAR, var.text, null));
                    case CVAR -> parts.add(new Var(line, VarKind.CVAR, var.text, null));
                    case GVAR -> parts.add(new Var(line, VarKind.GVAR, var.text, null));
                    case NTH_REF -> parts.add(new NthRef(line, (int) var.num));
                    case BACK_REF -> parts.add(new BackRef(line, var.text.charAt(1)));
                    default -> throw unexpected(null);
                }
            } else {
                break;
            }
        }
        return mergeStrings(parts);
    }

    private Node parseWords() {
        int line = line();
        var kind = tok.kind;
        boolean symbols = kind == Kind.SYMBOLS_BEG || kind == Kind.QSYMBOLS_BEG;
        advance();
        var elems = new ArrayList<Node>();
        var current = new ArrayList<Node>();
        while (true) {
            if (at(Kind.WORD_SEP)) {
                advance();
                if (!current.isEmpty()) {
                    elems.add(word(line, current, symbols));
                    current = new ArrayList<>();
                }
                continue;
            }
            if (at(Kind.STR_END)) {
                advance();
                break;
            }
            var parts = parseStringParts();
            if (parts.isEmpty() && !at(Kind.WORD_SEP) && !at(Kind.STR_END)) throw unexpected(null);
            current.addAll(parts);
        }
        if (!current.isEmpty()) elems.add(word(line, current, symbols));
        return new ArrayLit(line, elems);
    }

    private static Node word(int line, List<Node> parts, boolean symbol) {
        var merged = mergeStrings(parts);
        if (merged.size() == 1 && merged.get(0) instanceof Str str) return symbol ? new Sym(line, str.value) : str;
        return symbol ? new DSym(line, merged) : new DStr(line, merged);
    }

    private Node parseHash() {
        int line = line();
        advance();
        int saved = noDo;
        noDo = 0;
        argDepth++;
        var items = new ArrayList<Node>();
        try {
            skipNewlines();
            while (!at(Kind.RBRACE)) {
                int l = line();
                if (at(Kind.DSTAR)) {
                    advance();
                    items.add(new DSplat(l, parseArg()));
                } else if (at(Kind.LABEL)) {
                    var label = tok;
                    advance();
                    skipNewlines();
                    Node value;
                    if (at(Kind.COMMA) || at(Kind.RBRACE)) {
                        value = shorthandValue(label);
                    } else {
                        value = parseArg();
                    }
                    items.add(new Pair(l, new Sym(l, label.text), value));
                } else {
                    var key = parseArg();
                    if (key instanceof StrLabel label) {
                        skipNewlines();
                        items.add(new Pair(l, label.key, parseArg()));
                    } else {
                        skipNewlines();
                        expect(Kind.ASSOC, "'=>'");
                        skipNewlines();
                        items.add(new Pair(l, key, parseArg()));
                    }
                }
                skipNewlines();
                if (!accept(Kind.COMMA)) break;
                skipNewlines();
            }
            skipNewlines();
            expect(Kind.RBRACE, "'}'");
        } finally {
            argDepth--;
            noDo = saved;
        }
        return new HashLit(line, items, true);
    }

    private Block parseBraceBlock(boolean lambda) {
        int line = line();
        expect(Kind.LBRACE, "'{'");
        var blockScope = newScope(lambda ? Scope.Kind.LAMBDA : Scope.Kind.BLOCK, scope, scope.method);
        var outer = scope;
        scope = blockScope;
        int saved = noDo;
        int savedArg = argDepth;
        noDo = 0;
        argDepth = 0;
        enter();
        try {
            skipNewlines();
            var params = new Params();
            if (at(Kind.PIPE) || at(Kind.OROP)) parseBlockParams(params);
            var body = parseStatements("'}'");
            int endLine = line();
            expect(Kind.RBRACE, "'}'");
            finishImplicitParams(params, blockScope);
            return new Block(line, params, body, blockScope, endLine, lambda);
        } finally {
            leave();
            noDo = saved;
            argDepth = savedArg;
            scope = outer;
        }
    }

    private Block parseDoBlock(boolean lambda) {
        int line = line();
        expect(Kind.K_DO, "'do'");
        var blockScope = newScope(lambda ? Scope.Kind.LAMBDA : Scope.Kind.BLOCK, scope, scope.method);
        var outer = scope;
        scope = blockScope;
        int saved = noDo;
        int savedArg = argDepth;
        noDo = 0;
        argDepth = 0;
        enter();
        try {
            skipNewlines();
            var params = new Params();
            if (at(Kind.PIPE) || at(Kind.OROP)) parseBlockParams(params);
            var body = parseBody("'end'");
            int endLine = line();
            expect(Kind.K_END, "'end'");
            finishImplicitParams(params, blockScope);
            return new Block(line, params, body, blockScope, endLine, lambda);
        } finally {
            leave();
            noDo = saved;
            argDepth = savedArg;
            scope = outer;
        }
    }

    private void finishImplicitParams(Params params, Scope blockScope) {
        if (params.explicit) return;
        if (blockScope.numbered > 0) {
            for (int i = 1; i <= blockScope.numbered; i++) {
                var name = "_" + i;
                var local = blockScope.own(name);
                if (local == null) {
                    local = blockScope.declare(name, 0, 0);
                    local.param = true;
                    local.read = true;
                }
                params.required.add(local);
            }
            if (blockScope.numbered == 1) params.trailingComma = false;
        } else if (blockScope.usesIt) {
            var local = blockScope.own("it");
            if (local != null) params.required.add(local);
        }
    }

    private void parseBlockParams(Params params) {
        params.explicit = true;
        scope.explicitParams = true;
        if (accept(Kind.OROP)) return;
        expect(Kind.PIPE, "'|'");
        if (!at(Kind.PIPE) && !at(Kind.SEMI)) parseParamList(params, Kind.PIPE, true);
        if (accept(Kind.SEMI)) {
            while (at(Kind.IDENT)) {
                var local = scope.declare(tok.text, tok.start, tok.end);
                local.read = true;
                advance();
                if (!accept(Kind.COMMA)) break;
            }
        }
        expect(Kind.PIPE, "'|'");
    }

    private Node parseLambda() {
        int line = line();
        advance();
        var lambdaScope = newScope(Scope.Kind.LAMBDA, scope, scope.method);
        var outer = scope;
        scope = lambdaScope;
        int saved = noDo;
        int savedArg = argDepth;
        noDo = 0;
        argDepth = 0;
        enter();
        try {
            var params = new Params();
            params.explicit = true;
            lambdaScope.explicitParams = true;
            if (at(Kind.LPAREN_CALL) || at(Kind.LPAREN) || at(Kind.LPAREN_ARG)) {
                advance();
                skipNewlines();
                if (!at(Kind.RPAREN)) parseParamList(params, Kind.RPAREN, false);
                if (accept(Kind.SEMI)) {
                    while (at(Kind.IDENT)) {
                        scope.declare(tok.text, tok.start, tok.end).read = true;
                        advance();
                        if (!accept(Kind.COMMA)) break;
                    }
                }
                skipNewlines();
                expect(Kind.RPAREN, "')'");
            } else if (at(Kind.IDENT) || at(Kind.STAR_SPLAT) || at(Kind.AMPER_BLOCK) || at(Kind.LABEL) || at(Kind.DSTAR)) {
                parseParamList(params, Kind.LBRACE, false);
            }
            if (!params.required.isEmpty() || !params.optional.isEmpty() || params.rest != null) params.explicit = true;
            Node body;
            int endLine;
            if (at(Kind.LBRACE)) {
                advance();
                body = parseStatements("'}'");
                endLine = line();
                expect(Kind.RBRACE, "'}'");
            } else if (at(Kind.K_DO)) {
                advance();
                body = parseBody("'end'");
                endLine = line();
                expect(Kind.K_END, "'end'");
            } else {
                throw unexpected("'{'");
            }
            if (!params.explicit) finishImplicitParams(params, lambdaScope);
            var block = new Block(line, params, body, lambdaScope, endLine, true);
            return block;
        } finally {
            leave();
            noDo = saved;
            argDepth = savedArg;
            scope = outer;
        }
    }

    private void parseParamList(Params params, Kind end, boolean block) {
        boolean seenRest = false;
        boolean seenOptional = false;
        while (true) {
            if (at(end)) break;
            var start = tok;
            switch (tok.kind) {
                case IDENT -> {
                    var name = tok.text;
                    advance();
                    var local = declareParam(name, start);
                    if (at(Kind.ASSIGN)) {
                        advance();
                        skipNewlines();
                        var value = parseArgNoBar(block);
                        params.optional.add(local);
                        params.optionalDefaults.add(value);
                        seenOptional = true;
                    } else if (seenRest || seenOptional) {
                        params.post.add(local);
                    } else {
                        params.required.add(local);
                    }
                }
                case LABEL -> {
                    var name = tok.text;
                    advance();
                    var local = declareParam(name, start);
                    params.keywords.add(name);
                    params.keywordLocals.add(local);
                    if (at(Kind.COMMA) || at(end) || at(Kind.NL) || at(Kind.SEMI)) {
                        params.keywordDefaults.add(null);
                    } else {
                        params.keywordDefaults.add(parseArgNoBar(block));
                    }
                }
                case STAR_SPLAT, STAR -> {
                    advance();
                    if (at(Kind.IDENT)) {
                        params.rest = declareParam(tok.text, tok);
                        advance();
                    } else {
                        var hidden = declareParam("*", start);
                        hidden.hidden = true;
                        params.rest = hidden;
                    }
                    seenRest = true;
                }
                case DSTAR, POW -> {
                    advance();
                    if (at(Kind.K_NIL)) {
                        advance();
                        params.noKeywords = true;
                    } else if (at(Kind.IDENT)) {
                        params.kwrest = declareParam(tok.text, tok);
                        advance();
                    } else {
                        var hidden = declareParam("**", start);
                        hidden.hidden = true;
                        params.kwrest = hidden;
                    }
                }
                case AMPER_BLOCK, AMPER -> {
                    advance();
                    if (at(Kind.IDENT)) {
                        params.block = declareParam(tok.text, tok);
                        advance();
                    } else {
                        var hidden = declareParam("&", start);
                        hidden.hidden = true;
                        params.block = hidden;
                    }
                }
                case DOT3, BDOT3 -> {
                    advance();
                    params.forward = true;
                    var rest = declareParam("*", start);
                    rest.hidden = true;
                    params.rest = rest;
                    var kwrest = declareParam("**", start);
                    kwrest.hidden = true;
                    params.kwrest = kwrest;
                    var blk = declareParam("&", start);
                    blk.hidden = true;
                    params.block = blk;
                }
                case LPAREN, LPAREN_ARG, LPAREN_CALL -> {
                    var mlhs = parseParamGroup();
                    if (seenRest || seenOptional) {
                        params.post.add(mlhs);
                    } else {
                        params.required.add(mlhs);
                    }
                }
                case CONST, IVAR, GVAR, CVAR -> {
                    var what = switch (tok.kind) {
                        case CONST -> "a constant";
                        case IVAR -> "an instance variable";
                        case GVAR -> "a global variable";
                        default -> "a class variable";
                    };
                    throw error(tok, "formal argument cannot be " + what);
                }
                default -> throw unexpected(null);
            }
            if (at(Kind.COMMA)) {
                advance();
                skipNewlines();
                if (block && at(end)) {
                    params.trailingComma = true;
                    break;
                }
                continue;
            }
            break;
        }
    }

    private Node parseArgNoBar(boolean block) {
        boolean saved = noPipe;
        noPipe = block;
        try {
            return parseTernary();
        } finally {
            noPipe = saved;
        }
    }

    private LocalVar declareParam(String name, Token at) {
        var existing = scope.own(name);
        if (existing != null && !name.equals("_") && !name.startsWith("_") && !existing.hidden) {
            throw error(at, "duplicated argument name");
        }
        var local = scope.declare(name, at.start, at.end);
        local.param = true;
        return local;
    }

    private Mlhs parseParamGroup() {
        int line = line();
        advance();
        var mlhs = new Mlhs(line);
        enter();
        try {
            while (true) {
                if (at(Kind.STAR_SPLAT) || at(Kind.STAR)) {
                    int l = line();
                    advance();
                    if (at(Kind.IDENT)) {
                        var local = declareParam(tok.text, tok);
                        advance();
                        mlhs.targets.add(new Splat(l, new VarAsgn(l, VarKind.LOCAL, local.name, local, null)));
                    } else {
                        mlhs.targets.add(new Splat(l, null));
                    }
                } else if (at(Kind.LPAREN) || at(Kind.LPAREN_ARG) || at(Kind.LPAREN_CALL)) {
                    mlhs.targets.add(parseParamGroup());
                } else if (at(Kind.IDENT)) {
                    var local = declareParam(tok.text, tok);
                    int l = line();
                    advance();
                    mlhs.targets.add(new VarAsgn(l, VarKind.LOCAL, local.name, local, null));
                } else {
                    throw unexpected(null);
                }
                if (!accept(Kind.COMMA)) break;
            }
            expect(Kind.RPAREN, "')'");
            return mlhs;
        } finally {
            leave();
        }
    }

    private Node parseIf() {
        int line = line();
        boolean unless = at(Kind.K_UNLESS);
        advance();
        var cond = parseExprValue();
        parseThen();
        var body = parseStatements("'end'");
        Node otherwise = null;
        if (!unless && at(Kind.K_ELSIF)) {
            otherwise = parseElsif();
        } else if (accept(Kind.K_ELSE)) {
            otherwise = parseStatements("'end'");
        }
        expect(Kind.K_END, "'end'");
        return unless ? new If(line, cond, otherwise, body) : new If(line, cond, body, otherwise);
    }

    private Node parseElsif() {
        int line = line();
        advance();
        var cond = parseExprValue();
        parseThen();
        var body = parseStatements("'end'");
        Node otherwise = null;
        if (at(Kind.K_ELSIF)) {
            otherwise = parseElsif();
        } else if (accept(Kind.K_ELSE)) {
            otherwise = parseStatements("'end'");
        }
        return new If(line, cond, body, otherwise);
    }

    private void parseThen() {
        if (accept(Kind.K_THEN)) return;
        if (atTerm()) {
            skipTerms();
            accept(Kind.K_THEN);
            return;
        }
        throw unexpected("'then' or ';' or '\\n'");
    }

    private Node parseWhile() {
        int line = line();
        boolean until = at(Kind.K_UNTIL);
        advance();
        noDo++;
        Node cond;
        try {
            cond = parseExprValue();
        } finally {
            noDo--;
        }
        if (!accept(Kind.K_DO)) {
            if (!atTerm()) throw unexpected("'do' or ';' or '\\n'");
            skipTerms();
        }
        int saved = noDo;
        noDo = 0;
        var body = parseStatements("'end'");
        noDo = saved;
        expect(Kind.K_END, "'end'");
        return new While(line, cond, body, until, false);
    }

    private Node parseFor() {
        int line = line();
        advance();
        Node target;
        var first = parseForTarget();
        if (at(Kind.COMMA)) {
            var mlhs = new Mlhs(line);
            mlhs.targets.add(first);
            while (accept(Kind.COMMA)) mlhs.targets.add(parseForTarget());
            target = mlhs;
        } else {
            target = first;
        }
        expect(Kind.K_IN, "'in'");
        noDo++;
        Node iter;
        try {
            iter = parseExprValue();
        } finally {
            noDo--;
        }
        if (!accept(Kind.K_DO)) {
            if (!atTerm()) throw unexpected("'do' or ';' or '\\n'");
            skipTerms();
        }
        int saved = noDo;
        noDo = 0;
        var body = parseStatements("'end'");
        noDo = saved;
        expect(Kind.K_END, "'end'");
        return new For(line, target, iter, body);
    }

    private Node parseForTarget() {
        if (at(Kind.IDENT)) {
            var name = tok.text;
            var start = tok;
            int l = line();
            advance();
            var local = declareLocal(name, start);
            return new VarAsgn(l, VarKind.LOCAL, name, local, null);
        }
        if (at(Kind.LPAREN) || at(Kind.LPAREN_ARG)) return parseMlhsGroup();
        if (at(Kind.STAR_SPLAT)) {
            int l = line();
            advance();
            return new Splat(l, toTarget(parsePrimaryForTarget()));
        }
        return toTarget(parsePrimaryForTarget());
    }

    private Node parseCase() {
        int line = line();
        advance();
        Node subject = null;
        if (!atTerm() && !at(Kind.K_WHEN)) {
            boolean saved = noInMatch;
            noInMatch = true;
            try {
                subject = parseExprValue();
            } finally {
                noInMatch = saved;
            }
        }
        skipTerms();
        if (at(Kind.K_IN)) {
            if (subject == null) throw unexpected(null);
            return parseCaseIn(line, subject);
        }
        var whens = new ArrayList<When>();
        while (at(Kind.K_WHEN)) {
            int l = line();
            advance();
            var values = new ArrayList<Node>();
            argDepth++;
            try {
                while (true) {
                    if (at(Kind.STAR_SPLAT)) {
                        int sl = line();
                        advance();
                        values.add(new Splat(sl, parseArg()));
                    } else {
                        values.add(parseArg());
                    }
                    if (!accept(Kind.COMMA)) break;
                    skipNewlines();
                }
            } finally {
                argDepth--;
            }
            parseThen();
            var body = parseStatements("'end'");
            whens.add(new When(l, values, body));
        }
        if (whens.isEmpty()) throw unexpected("'when'");
        Node otherwise = null;
        if (accept(Kind.K_ELSE)) otherwise = parseStatements("'end'");
        expect(Kind.K_END, "'end'");
        return new Case(line, subject, whens, otherwise);
    }

    private Node parseCaseIn(int line, Node subject) {
        var clauses = new ArrayList<InClause>();
        while (at(Kind.K_IN)) {
            int l = line();
            advance();
            var pattern = parsePatternTop();
            Node guard = null;
            boolean unless = false;
            if (at(Kind.K_IF_MOD) || at(Kind.K_UNLESS_MOD)) {
                unless = at(Kind.K_UNLESS_MOD);
                advance();
                guard = parseExprValue();
            }
            parseThen();
            var body = parseStatements("'end'");
            clauses.add(new InClause(l, pattern, guard, unless, body));
        }
        Node otherwise = null;
        boolean hasElse = false;
        if (accept(Kind.K_ELSE)) {
            otherwise = parseStatements("'end'");
            hasElse = true;
        }
        expect(Kind.K_END, "'end'");
        return new CaseIn(line, subject, clauses, otherwise, hasElse);
    }

    private Node parseJump() {
        int line = line();
        var kind = switch (tok.kind) {
            case K_RETURN -> JumpKind.RETURN;
            case K_BREAK -> JumpKind.BREAK;
            default -> JumpKind.NEXT;
        };
        advance();
        Node value = null;
        if (canStartCommandArg() || (canStartExpr() && !atTerm() && tok.spaceBefore && !at(Kind.LBRACE))) {
            var args = new ArrayList<Node>();
            int saved = noDo;
            noDo++;
            argDepth++;
            try {
                parseArgList(args, null);
            } finally {
                argDepth--;
                noDo = saved;
            }
            if (args.size() == 1 && !(args.get(0) instanceof Splat)) {
                value = args.get(0);
            } else {
                value = new ArrayLit(line, args);
            }
        } else if (at(Kind.LPAREN_CALL)) {
            value = parsePostfixOn(parseParen());
        }
        return new Jump(line, kind, value);
    }

    private Node parseBody(String expecting) {
        int line = line();
        var body = parseStatements(expecting);
        var rescues = new ArrayList<Rescue>();
        while (at(Kind.K_RESCUE)) {
            int l = line();
            advance();
            var classes = new ArrayList<Node>();
            Node target = null;
            if (!atTerm() && !at(Kind.ASSOC) && !at(Kind.K_THEN)) {
                argDepth++;
                try {
                    while (true) {
                        if (at(Kind.STAR_SPLAT)) {
                            int sl = line();
                            advance();
                            classes.add(new Splat(sl, parseArg()));
                        } else {
                            classes.add(parseArg());
                        }
                        if (!accept(Kind.COMMA)) break;
                        skipNewlines();
                    }
                } finally {
                    argDepth--;
                }
            }
            if (accept(Kind.ASSOC)) target = toTarget(parsePrimaryForTarget());
            parseThen();
            var handler = parseStatements(expecting);
            rescues.add(new Rescue(l, classes, target, handler));
        }
        Node otherwise = null;
        if (at(Kind.K_ELSE)) {
            if (rescues.isEmpty()) throw unexpected(null);
            advance();
            otherwise = parseStatements(expecting);
        }
        Node ensure = null;
        if (accept(Kind.K_ENSURE)) ensure = parseStatements(expecting);
        if (rescues.isEmpty() && otherwise == null && ensure == null) return body;
        return new Body(line, body, rescues, otherwise, ensure);
    }

    private Node parseDef() {
        int line = line();
        advance();
        Node singleton = null;
        String name;
        var nameTok = tok;
        name = switch (tok.kind) {
            case IDENT, FID, CONST, IVAR, GVAR, CVAR -> tok.text;
            case K_SELF -> "self";
            default -> {
                if (tok.kind.name().startsWith("K_") || isOperatorToken(tok.kind)) yield tok.text;
                throw unexpected(null);
            }
        };
        advance();
        if (at(Kind.DOT)) {
            Node target;
            switch (nameTok.kind) {
                case K_SELF -> target = new Lit(line(nameTok), LitKind.SELF);
                case IDENT -> {
                    var local = scope.lookup(nameTok.text);
                    target = local != null ? new Var(line(nameTok), VarKind.LOCAL, nameTok.text, local) : new Call(line(nameTok), null, nameTok.text, new ArrayList<>(), Node.VCALL);
                }
                case CONST -> target = new Const(line(nameTok), null, nameTok.text, false);
                case IVAR -> target = new Var(line(nameTok), VarKind.IVAR, nameTok.text, null);
                case GVAR -> target = new Var(line(nameTok), VarKind.GVAR, nameTok.text, null);
                case CVAR -> target = new Var(line(nameTok), VarKind.CVAR, nameTok.text, null);
                default -> throw unexpected(null);
            }
            singleton = target;
            advance();
            switch (tok.kind) {
                case IDENT, FID, CONST -> name = tok.text;
                default -> {
                    if (tok.kind.name().startsWith("K_") || isOperatorToken(tok.kind)) {
                        name = tok.text;
                    } else {
                        throw unexpected(null);
                    }
                }
            }
            advance();
        } else if (nameTok.kind == Kind.IVAR || nameTok.kind == Kind.GVAR || nameTok.kind == Kind.CVAR) {
            throw error(nameTok, "syntax error, unexpected " + describe(nameTok));
        }
        if (name.equals("self") && singleton == null) name = "self";

        var defScope = newScope(Scope.Kind.DEF, scope, name);
        var outer = scope;
        scope = defScope;
        int saved = noDo;
        int savedArg = argDepth;
        noDo = 0;
        argDepth = 0;
        inDef++;
        enter();
        try {
            var params = new Params();
            params.explicit = true;
            if (at(Kind.LPAREN_CALL) || at(Kind.LPAREN) || at(Kind.LPAREN_ARG)) {
                advance();
                skipNewlines();
                if (!at(Kind.RPAREN)) parseParamList(params, Kind.RPAREN, false);
                skipNewlines();
                expect(Kind.RPAREN, "')'");
            } else if (!atTerm() && !at(Kind.ASSIGN)) {
                parseParamList(params, Kind.NL, false);
            }
            Node body;
            int endLine;
            if (at(Kind.ASSIGN)) {
                if (name.endsWith("=") && !name.equals("==") && !name.equals("===") && !name.equals("!=") && !name.equals("<=") && !name.equals(">=")) {
                    throw error(tok, "setter method cannot be defined in an endless method definition");
                }
                advance();
                skipNewlines();
                var value = parseArg();
                if (at(Kind.K_RESCUE_MOD)) {
                    int l = line();
                    advance();
                    var handler = parseArg();
                    value = new Body(value.line, value, List.of(new Rescue(l, List.of(), null, handler)), null, null);
                }
                body = value;
                endLine = prev == null ? line : lineOf(prev.start);
            } else {
                body = parseBody("'end'");
                endLine = line();
                expect(Kind.K_END, "'end'");
            }
            return new Def(line, singleton, name, params, body, defScope, endLine);
        } finally {
            leave();
            inDef--;
            noDo = saved;
            argDepth = savedArg;
            scope = outer;
        }
    }

    private Node parseClass() {
        int line = line();
        var keyword = tok;
        advance();
        if (at(Kind.LSHFT)) {
            advance();
            var target = parseExprValue();
            skipTerms();
            var classScope = newScope(Scope.Kind.CLASS, scope, null);
            return parseClassBody(line, ClassKind.SCLASS, null, target, classScope);
        }
        var path = parseCPath();
        Node superclass = null;
        if (at(Kind.LT)) {
            advance();
            superclass = parseExprValue();
        }
        if (inDef > 0) throw error(keyword, "class definition in method body");
        if (!atTerm()) throw unexpected("';' or '\\n'");
        skipTerms();
        var classScope = newScope(Scope.Kind.CLASS, scope, null);
        return parseClassBody(line, ClassKind.CLASS, path, superclass, classScope);
    }

    private Node parseModule() {
        int line = line();
        var keyword = tok;
        advance();
        var path = parseCPath();
        if (inDef > 0) throw error(keyword, "module definition in method body");
        skipTerms();
        var classScope = newScope(Scope.Kind.CLASS, scope, null);
        return parseClassBody(line, ClassKind.MODULE, path, null, classScope);
    }

    private Node parseClassBody(int line, ClassKind kind, @Nullable Const path, @Nullable Node extra, Scope classScope) {
        var outer = scope;
        scope = classScope;
        int saved = noDo;
        int savedArg = argDepth;
        int savedDef = inDef;
        noDo = 0;
        argDepth = 0;
        inDef = 0;
        enter();
        try {
            var body = parseBody("'end'");
            int endLine = line();
            expect(Kind.K_END, "'end'");
            return new ClassDef(line, kind, path, extra, body, classScope, endLine);
        } finally {
            leave();
            noDo = saved;
            argDepth = savedArg;
            inDef = savedDef;
            scope = outer;
        }
    }

    private Const parseCPath() {
        int line = line();
        Const path;
        if (at(Kind.COLON3)) {
            advance();
            if (!at(Kind.CONST)) throw unexpected("constant");
            path = new Const(line, null, tok.text, true);
            advance();
        } else if (at(Kind.CONST)) {
            path = new Const(line, null, tok.text, false);
            advance();
        } else {
            if (at(Kind.IDENT)) throw error(tok, "class/module name must be CONSTANT");
            throw unexpected("constant");
        }
        while (at(Kind.COLON2)) {
            advance();
            if (!at(Kind.CONST)) throw unexpected("constant");
            path = new Const(line, path, tok.text, false);
            advance();
        }
        return path;
    }

    private Node parsePatternTop() {
        int line = line();
        if (at(Kind.LABEL)) {
            return parseHashPatternBody(line, null, null);
        }
        if (at(Kind.DSTAR)) return parseHashPatternBody(line, null, null);
        var pre = new ArrayList<Node>();
        PRest rest = null;
        var post = new ArrayList<Node>();
        boolean list = false;
        boolean find = false;
        PRest findAfter = null;
        while (true) {
            if (at(Kind.STAR_SPLAT) || at(Kind.STAR)) {
                var r = parsePatternRest();
                if (rest == null) {
                    rest = r;
                } else {
                    find = true;
                    findAfter = r;
                }
                list = true;
            } else {
                var p = parsePattern();
                if (rest == null) {
                    pre.add(p);
                } else {
                    post.add(p);
                }
            }
            if (!at(Kind.COMMA)) break;
            advance();
            list = true;
            if (at(Kind.K_THEN) || atTerm() || at(Kind.K_IF_MOD) || at(Kind.K_UNLESS_MOD)) break;
        }
        if (find && rest != null && findAfter != null) return new PFind(line, null, rest, post, findAfter);
        if (!list) return pre.get(0);
        return new PArray(line, null, pre, rest, post);
    }

    private PRest parsePatternRest() {
        int line = line();
        advance();
        if (at(Kind.IDENT)) {
            var local = declareLocal(tok.text, tok);
            advance();
            return new PRest(line, local);
        }
        return new PRest(line, null);
    }

    private Node parsePattern() {
        enter();
        try {
            int line = line();
            var first = parsePatternPrimary();
            if (at(Kind.PIPE)) {
                var alts = new ArrayList<Node>();
                alts.add(first);
                while (accept(Kind.PIPE)) {
                    skipNewlines();
                    alts.add(parsePatternPrimary());
                }
                first = new PAlt(line, alts);
            }
            while (at(Kind.ASSOC)) {
                advance();
                if (!at(Kind.IDENT)) throw unexpected("local variable or method");
                var local = declareLocal(tok.text, tok);
                advance();
                first = new PAs(line, first, local);
            }
            return first;
        } finally {
            leave();
        }
    }

    private Node parsePatternPrimary() {
        int line = line();
        switch (tok.kind) {
            case LBRACK -> {
                advance();
                skipNewlines();
                var node = parseArrayPatternBody(line, null, Kind.RBRACK);
                skipNewlines();
                expect(Kind.RBRACK, "']'");
                return node;
            }
            case LBRACE -> {
                advance();
                skipNewlines();
                var node = parseHashPatternBody(line, null, Kind.RBRACE);
                skipNewlines();
                expect(Kind.RBRACE, "'}'");
                return node;
            }
            case LPAREN, LPAREN_ARG -> {
                advance();
                skipNewlines();
                var inner = parsePattern();
                skipNewlines();
                expect(Kind.RPAREN, "')'");
                return inner;
            }
            case CARET -> {
                advance();
                switch (tok.kind) {
                    case IDENT -> {
                        var local = scope.lookup(tok.text);
                        if (local == null) throw error(tok, tok.text + ": no such local variable");
                        local.read = true;
                        var node = new Var(line, VarKind.LOCAL, tok.text, local);
                        advance();
                        return new PPin(line, node);
                    }
                    case IVAR, GVAR, CVAR -> {
                        var kind = at(Kind.IVAR) ? VarKind.IVAR : at(Kind.GVAR) ? VarKind.GVAR : VarKind.CVAR;
                        var node = new Var(line, kind, tok.text, null);
                        advance();
                        return new PPin(line, node);
                    }
                    case LPAREN, LPAREN_ARG, LPAREN_CALL -> {
                        advance();
                        var value = parseStatementsUntil(Kind.RPAREN, "')'");
                        expect(Kind.RPAREN, "')'");
                        return new PPin(line, value);
                    }
                    default -> throw unexpected(null);
                }
            }
            case IDENT -> {
                var name = tok.text;
                var start = tok;
                advance();
                if (name.equals("_")) return new PBind(line, name, null);
                var local = declareLocal(name, start);
                return new PBind(line, name, local);
            }
            case CONST, COLON3 -> {
                Node constant = parseConstantPath();
                if (at(Kind.LPAREN_CALL)) {
                    advance();
                    skipNewlines();
                    Node node;
                    if (at(Kind.LABEL) || at(Kind.DSTAR)) {
                        node = parseHashPatternBody(line, constant, Kind.RPAREN);
                    } else {
                        node = parseArrayPatternBody(line, constant, Kind.RPAREN);
                    }
                    skipNewlines();
                    expect(Kind.RPAREN, "')'");
                    return node;
                }
                if (at(Kind.LBRACK_INDEX)) {
                    advance();
                    skipNewlines();
                    var node = parseArrayPatternBody(line, constant, Kind.RBRACK);
                    skipNewlines();
                    expect(Kind.RBRACK, "']'");
                    return node;
                }
                return maybeRangePattern(line, constant);
            }
            default -> {
                var value = parsePatternValue();
                return maybeRangePattern(line, value);
            }
        }
    }

    private Node parseConstantPath() {
        int line = line();
        Node node;
        if (accept(Kind.COLON3)) {
            if (!at(Kind.CONST)) throw unexpected("constant");
            node = new Const(line, null, tok.text, true);
        } else {
            node = new Const(line, null, tok.text, false);
        }
        advance();
        while (at(Kind.COLON2)) {
            advance();
            if (!at(Kind.CONST)) throw unexpected("constant");
            node = new Const(line, node, tok.text, false);
            advance();
        }
        return node;
    }

    private Node maybeRangePattern(int line, Node value) {
        if (at(Kind.DOT2) || at(Kind.DOT3)) {
            boolean excl = at(Kind.DOT3);
            advance();
            Node hi = null;
            if (!(at(Kind.K_THEN) || atTerm() || at(Kind.COMMA) || at(Kind.RBRACK) || at(Kind.RBRACE) || at(Kind.RPAREN) || at(Kind.PIPE) || at(Kind.K_IF_MOD))) {
                hi = parsePatternValue();
            }
            return new PValue(line, new RangeLit(line, value instanceof PValue pv ? pv.value : value, hi, excl));
        }
        if (value instanceof PValue) return value;
        return new PValue(line, value);
    }

    private Node parsePatternValue() {
        int line = line();
        if (at(Kind.BDOT2) || at(Kind.BDOT3)) {
            boolean excl = at(Kind.BDOT3);
            advance();
            var hi = parsePatternValue();
            return new RangeLit(line, null, hi, excl);
        }
        switch (tok.kind) {
            case INT, FLOAT, UMINUS_NUM, STR_BEG, SYMBOL, DSYM_BEG, REGEXP_BEG, K_NIL, K_TRUE, K_FALSE, K_SELF, K_FILE,
                K_LINE, LAMBDA, CHAR, WORDS_BEG, QWORDS_BEG, SYMBOLS_BEG, QSYMBOLS_BEG, XSTR_BEG, K_ENCODING -> {
                return parseShift();
            }
            default -> throw unexpected(null);
        }
    }

    private Node parseArrayPatternBody(int line, @Nullable Node constant, Kind end) {
        var pre = new ArrayList<Node>();
        PRest rest = null;
        PRest after = null;
        var post = new ArrayList<Node>();
        while (!at(end)) {
            if (at(Kind.STAR_SPLAT) || at(Kind.STAR)) {
                var r = parsePatternRest();
                if (rest == null) {
                    rest = r;
                } else {
                    after = r;
                }
            } else {
                var p = parsePattern();
                if (rest == null) {
                    pre.add(p);
                } else {
                    post.add(p);
                }
            }
            skipNewlines();
            if (!accept(Kind.COMMA)) break;
            skipNewlines();
        }
        if (rest != null && after != null) return new PFind(line, constant, rest, post, after);
        return new PArray(line, constant, pre, rest, post);
    }

    private Node parseHashPatternBody(int line, @Nullable Node constant, @Nullable Kind end) {
        var keys = new ArrayList<String>();
        var values = new ArrayList<Node>();
        LocalVar rest = null;
        boolean hasRest = false;
        boolean restNil = false;
        while (end == null || !at(end)) {
            if (at(Kind.DSTAR) || at(Kind.POW)) {
                advance();
                hasRest = true;
                if (at(Kind.K_NIL)) {
                    advance();
                    restNil = true;
                } else if (at(Kind.IDENT)) {
                    rest = declareLocal(tok.text, tok);
                    advance();
                }
            } else if (at(Kind.LABEL)) {
                var key = tok;
                advance();
                keys.add(key.text);
                if (at(Kind.COMMA) || (end != null && at(end)) || atTerm() || at(Kind.K_THEN) || at(Kind.K_IF_MOD) || at(Kind.K_UNLESS_MOD)) {
                    if (Character.isUpperCase(key.text.charAt(0)) || key.text.endsWith("?") || key.text.endsWith("!")) {
                        throw error(key, "key must be valid as local variables");
                    }
                    var local = declareLocal(key.text, key);
                    values.add(new PBind(line(key), key.text, local));
                } else {
                    values.add(parsePattern());
                }
            } else if (at(Kind.STR_BEG)) {
                var key = parseStringLiteral();
                if (!(key instanceof StrLabel label) || !(label.key instanceof Sym sym)) throw unexpected(null);
                keys.add(sym.name);
                values.add(parsePattern());
            } else {
                throw unexpected(null);
            }
            if (end != null) skipNewlines();
            if (!accept(Kind.COMMA)) break;
            if (end != null) skipNewlines();
        }
        return new PHash(line, constant, keys, values, rest, hasRest, restNil);
    }

    static List<Kind> kindsOf(Kind... kinds) {
        return Arrays.asList(kinds);
    }
}
