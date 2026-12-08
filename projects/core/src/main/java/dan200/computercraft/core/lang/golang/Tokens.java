// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Tokens {
    static final int BUDGET = 36;

    private Tokens() {
    }

    private record Func(int parent, Map<Integer, Integer> counts) {
    }

    static final class Plan {
        final int[] totals;
        final BitSet indirectAnywhere;
        final List<BitSet> indirect = new ArrayList<>();

        Plan(int names) {
            totals = new int[names];
            indirectAnywhere = new BitSet(names);
        }
    }

    private interface Visitor {
        void functionStart();

        void blockEnd(boolean function);

        void token(int id, int start, int end);
    }

    private static final int FUNCTION = 1;
    private static final int BLOCK = 0;

    private static void scan(String code, Visitor v) {
        var blocks = new ArrayDeque<Integer>();
        var n = code.length();
        var i = 0;
        while (i < n) {
            var c = code.charAt(i);
            if (c == Gen.TOK) {
                var j = code.indexOf(Gen.TOK, i + 1);
                v.token(Integer.parseInt(code, i + 1, j, 10), i, j + 1);
                i = j + 1;
            } else if (c == '"' || c == '\'') {
                i++;
                while (i < n && code.charAt(i) != c) {
                    if (code.charAt(i) == '\\') i++;
                    i++;
                }
                i++;
            } else if (c == '-' && i + 1 < n && code.charAt(i + 1) == '-') {
                var level = longBracket(code, i + 2);
                if (level >= 0) {
                    i = skipLong(code, i + 2, level);
                } else {
                    while (i < n && code.charAt(i) != '\n') i++;
                }
            } else if (c == '[' && longBracket(code, i) >= 0) {
                i = skipLong(code, i, longBracket(code, i));
            } else if (Character.isDigit(c)) {
                i++;
                while (i < n) {
                    var d = code.charAt(i);
                    if (Character.isLetterOrDigit(d) || d == '_' || (d == '.' && (i + 1 >= n || code.charAt(i + 1) != '.'))) {
                        i++;
                    } else {
                        break;
                    }
                }
            } else if (Character.isLetter(c) || c == '_') {
                var start = i;
                while (i < n && (Character.isLetterOrDigit(code.charAt(i)) || code.charAt(i) == '_')) i++;
                switch (code.substring(start, i)) {
                    case "function" -> {
                        blocks.push(FUNCTION);
                        v.functionStart();
                    }
                    case "if", "do", "repeat" -> blocks.push(BLOCK);
                    case "end", "until" -> {
                        if (!blocks.isEmpty()) v.blockEnd(blocks.pop() == FUNCTION);
                    }
                    default -> {
                    }
                }
            } else {
                i++;
            }
        }
    }

    private static int longBracket(String code, int i) {
        if (i >= code.length() || code.charAt(i) != '[') return -1;
        var j = i + 1;
        while (j < code.length() && code.charAt(j) == '=') j++;
        return j < code.length() && code.charAt(j) == '[' ? j - i - 1 : -1;
    }

    private static int skipLong(String code, int i, int level) {
        var close = "]" + "=".repeat(level) + "]";
        var end = code.indexOf(close, i);
        return end < 0 ? code.length() : end + close.length();
    }

    static Plan plan(String code, int names) {
        var funcs = new ArrayList<Func>();
        var plan = new Plan(names);
        scan(code, new Visitor() {
            private final ArrayDeque<Integer> stack = new ArrayDeque<>();

            @Override
            public void functionStart() {
                var parent = stack.peek();
                funcs.add(new Func(parent == null ? -1 : parent, new HashMap<>()));
                stack.push(funcs.size() - 1);
            }

            @Override
            public void blockEnd(boolean function) {
                if (!function || stack.isEmpty()) return;
                var done = funcs.get(stack.pop());
                if (done.parent >= 0) {
                    var parent = funcs.get(done.parent).counts;
                    for (var e : done.counts.entrySet()) parent.merge(e.getKey(), e.getValue(), Integer::sum);
                }
            }

            @Override
            public void token(int id, int start, int end) {
                plan.totals[id]++;
                var top = stack.peek();
                if (top != null) funcs.get(top).counts.merge(id, 1, Integer::sum);
            }
        });
        for (var f : funcs) {
            var indirect = new BitSet(names);
            if (f.parent >= 0) indirect.or(plan.indirect.get(f.parent));
            var direct = new ArrayList<Map.Entry<Integer, Integer>>();
            for (var e : f.counts.entrySet()) {
                if (!indirect.get(e.getKey())) direct.add(e);
            }
            if (direct.size() > BUDGET) {
                direct.sort((a, b) -> !a.getValue().equals(b.getValue()) ? b.getValue() - a.getValue() : a.getKey() - b.getKey());
                for (var k = BUDGET; k < direct.size(); k++) indirect.set(direct.get(k).getKey());
            }
            plan.indirect.add(indirect);
            plan.indirectAnywhere.or(indirect);
        }
        return plan;
    }

    static String resolve(String code, Plan plan, String[] direct, String[] indirect) {
        var resolver = new Resolver(code, plan, direct, indirect);
        scan(code, resolver);
        resolver.out.append(code, resolver.copied, code.length());
        return resolver.out.toString();
    }

    private static final class Resolver implements Visitor {
        final StringBuilder out;
        final String code;
        final Plan plan;
        final String[] direct;
        final String[] indirect;
        final ArrayDeque<Integer> stack = new ArrayDeque<>();
        int next;
        int copied;

        Resolver(String code, Plan plan, String[] direct, String[] indirect) {
            this.code = code;
            this.plan = plan;
            this.direct = direct;
            this.indirect = indirect;
            out = new StringBuilder(code.length());
        }

        @Override
        public void functionStart() {
            stack.push(next++);
        }

        @Override
        public void blockEnd(boolean function) {
            if (function && !stack.isEmpty()) stack.pop();
        }

        @Override
        public void token(int id, int start, int end) {
            out.append(code, copied, start);
            var top = stack.peek();
            var useIndirect = top != null && plan.indirect.get(top).get(id);
            out.append(useIndirect ? indirect[id] : direct[id]);
            copied = end;
        }
    }
}
