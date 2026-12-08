public class Main {
    enum Color { RED, GREEN, BLUE }

    public static void main(String[] args) {
        Color c = Color.RED;
        String name = switch (c) {
            case RED -> "red";
            case GREEN -> "green";
        };
        System.out.println(name);
    }
}
