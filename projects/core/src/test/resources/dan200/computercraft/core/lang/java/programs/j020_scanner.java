import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);
        System.out.print("Name? ");
        String name = sc.nextLine();
        System.out.print("Age? ");
        int age = sc.nextInt();
        double h = sc.nextDouble();
        sc.nextLine();
        String rest = sc.nextLine();
        System.out.println("Hello " + name + ", age " + age + ", height " + h + ", rest=" + rest);
        int sum = 0;
        while (sc.hasNextInt()) sum += sc.nextInt();
        System.out.println("sum " + sum);
        System.out.println(sc.hasNext() ? sc.next() : "none");
        System.out.println(sc.hasNextLine());
    }
}
