public class Main {
    static String day(int d) {
        String name;
        switch (d) {
            case 1:
            case 7:
                name = "weekend";
                break;
            case 2: case 3: case 4: case 5: case 6:
                name = "weekday";
                break;
            default:
                name = "invalid";
        }
        return name;
    }

    static int fall(int x) {
        int r = 0;
        switch (x) {
            case 1: r += 1;
            case 2: r += 10;
            case 3: r += 100; break;
            case 4: r += 1000;
            default: r += 5;
        }
        return r;
    }

    public static void main(String[] args) {
        for (int d = 0; d <= 8; d += 2) System.out.print(day(d) + " ");
        System.out.println();
        for (int x = 0; x <= 5; x++) System.out.print(fall(x) + " ");
        System.out.println();
        String cmd = "stop";
        switch (cmd) {
            case "go" -> System.out.println("going");
            case "stop", "halt" -> System.out.println("stopping");
            default -> System.out.println("unknown");
        }
        char grade = 'B';
        switch (grade) {
            case 'A':
                System.out.println("excellent");
                break;
            case 'B':
            case 'C':
                System.out.println("good");
                break;
            default:
                System.out.println("?");
        }
        int v = 3;
        int res = switch (v) {
            case 1, 2 -> 10;
            case 3 -> {
                int t = v * 7;
                yield t + 1;
            }
            default -> throw new IllegalStateException();
        };
        System.out.println(res);
        String size = switch (v) {
            case 1:
                yield "small";
            case 3:
                yield "medium";
            default:
                yield "large";
        };
        System.out.println(size);
        Integer boxed = 2;
        switch (boxed) {
            case 1 -> System.out.println("one");
            case 2 -> System.out.println("two");
            default -> System.out.println("many");
        }
        String s = null;
        try {
            switch (s) {
                case "a" -> System.out.println("a");
                default -> System.out.println("default");
            }
        } catch (NullPointerException e) {
            System.out.println("NPE");
        }
        switch (v) {
        }
        long big = 5;
        System.out.println(switch ((int) big) { case 5 -> "five"; default -> "?"; });
    }
}
