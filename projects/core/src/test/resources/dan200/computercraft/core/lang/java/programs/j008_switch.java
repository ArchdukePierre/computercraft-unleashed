public class Main {
    enum Day { MON, TUE, WED, THU, FRI, SAT, SUN }

    static String kind(Day d) {
        return switch (d) {
            case SAT, SUN -> "weekend";
            default -> "weekday";
        };
    }

    public static void main(String[] args) {
        for (int i = 0; i < 6; i++) {
            switch (i) {
                case 0:
                    System.out.println("zero");
                    break;
                case 1:
                case 2:
                    System.out.println("one or two");
                    break;
                case 3:
                    System.out.println("three, falls");
                case 4:
                    System.out.println("four");
                    break;
                default:
                    System.out.println("other " + i);
            }
        }
        String cmd = "stop";
        switch (cmd) {
            case "go" -> System.out.println("going");
            case "stop" -> System.out.println("stopping");
            default -> System.out.println("?");
        }
        for (Day d : Day.values()) System.out.println(d + " " + kind(d) + " " + d.ordinal());
        int code = 3;
        String name = switch (code) {
            case 1 -> "one";
            case 2 -> "two";
            default -> {
                String t = "many";
                yield t + "(" + code + ")";
            }
        };
        System.out.println(name);
        char grade = 'B';
        switch (grade) {
            case 'A' -> System.out.println("great");
            case 'B', 'C' -> System.out.println("good");
            default -> System.out.println("hmm");
        }
    }
}
