import java.util.*;

public class Main {
    enum Tok { NUM, PLUS, MINUS, TIMES, DIV, LPAREN, RPAREN }

    record Token(Tok kind, double value) {
        public String toString() { return kind == Tok.NUM ? String.valueOf(value) : kind.name(); }
    }

    static List<Token> lex(String s) {
        List<Token> out = new ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) { i++; continue; }
            if (Character.isDigit(c) || c == '.') {
                int j = i;
                while (j < s.length() && (Character.isDigit(s.charAt(j)) || s.charAt(j) == '.')) j++;
                out.add(new Token(Tok.NUM, Double.parseDouble(s.substring(i, j))));
                i = j;
                continue;
            }
            Tok k = switch (c) {
                case '+' -> Tok.PLUS;
                case '-' -> Tok.MINUS;
                case '*' -> Tok.TIMES;
                case '/' -> Tok.DIV;
                case '(' -> Tok.LPAREN;
                case ')' -> Tok.RPAREN;
                default -> throw new IllegalArgumentException("bad char " + c + " at " + i);
            };
            out.add(new Token(k, 0));
            i++;
        }
        return out;
    }

    static int pos;
    static List<Token> toks;

    static double expr() {
        double v = term();
        while (pos < toks.size() && (toks.get(pos).kind() == Tok.PLUS || toks.get(pos).kind() == Tok.MINUS)) {
            Tok op = toks.get(pos++).kind();
            double r = term();
            v = op == Tok.PLUS ? v + r : v - r;
        }
        return v;
    }

    static double term() {
        double v = factor();
        while (pos < toks.size() && (toks.get(pos).kind() == Tok.TIMES || toks.get(pos).kind() == Tok.DIV)) {
            Tok op = toks.get(pos++).kind();
            double r = factor();
            v = op == Tok.TIMES ? v * r : v / r;
        }
        return v;
    }

    static double factor() {
        Token t = toks.get(pos++);
        switch (t.kind()) {
            case NUM: return t.value();
            case MINUS: return -factor();
            case LPAREN: {
                double v = expr();
                pos++;
                return v;
            }
            default: throw new IllegalStateException("unexpected " + t);
        }
    }

    static double calc(String s) {
        toks = lex(s);
        pos = 0;
        return expr();
    }

    public static void main(String[] args) {
        System.out.println(lex("12 + 3.5*(2-1)"));
        for (String e : new String[]{"1 + 2 * 3", "(1 + 2) * 3", "10 / 4", "-(3 - 5) * 2.5", "2 * (3 + (4 - 1)) / 3", "1 / 0"}) {
            System.out.println(e + " = " + calc(e));
        }
        try {
            calc("2 $ 3");
        } catch (IllegalArgumentException ex) {
            System.out.println(ex.getMessage());
        }
        String cmd = "stop";
        switch (cmd) {
            case "go", "start" -> System.out.println("starting");
            case "stop" -> System.out.println("stopping");
            default -> System.out.println("unknown");
        }
        int day = 3;
        String name;
        switch (day) {
            case 1: name = "Mon"; break;
            case 2: name = "Tue"; break;
            case 3: name = "Wed"; break;
            default: name = "?";
        }
        System.out.println(name);
    }
}
