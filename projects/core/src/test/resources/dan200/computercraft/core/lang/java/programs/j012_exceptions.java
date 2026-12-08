public class Main {
    static int divide(int a, int b) {
        return a / b;
    }

    static class InsufficientFundsException extends Exception {
        private final double amount;

        InsufficientFundsException(String message, double amount) {
            super(message);
            this.amount = amount;
        }

        double getAmount() { return amount; }
    }

    static void withdraw(double balance, double amount) throws InsufficientFundsException {
        if (amount > balance) throw new InsufficientFundsException("Not enough money", amount - balance);
        System.out.println("Withdrew " + amount);
    }

    public static void main(String[] args) {
        try {
            System.out.println(divide(10, 2));
            System.out.println(divide(1, 0));
            System.out.println("not reached");
        } catch (ArithmeticException e) {
            System.out.println("Caught: " + e.getMessage());
            System.out.println(e);
        } finally {
            System.out.println("finally");
        }
        try {
            withdraw(100, 50);
            withdraw(100, 150);
        } catch (InsufficientFundsException e) {
            System.out.println(e.getMessage() + " short by " + e.getAmount());
        }
        try {
            int[] arr = new int[3];
            arr[5] = 1;
        } catch (ArrayIndexOutOfBoundsException e) {
            System.out.println(e.getMessage());
        }
        try {
            String s = null;
            s.length();
        } catch (NullPointerException e) {
            System.out.println("NPE caught");
        }
        try {
            Object o = "string";
            Integer i = (Integer) o;
        } catch (ClassCastException e) {
            System.out.println("CCE caught");
        }
        try {
            Integer.parseInt("abc");
        } catch (NumberFormatException e) {
            System.out.println(e.getMessage());
        }
        try {
            throw new IllegalStateException("bad state");
        } catch (IllegalArgumentException | IllegalStateException e) {
            System.out.println("multi: " + e.getMessage());
        }
        System.out.println(test());
        try {
            try {
                throw new RuntimeException("inner");
            } finally {
                System.out.println("inner finally");
            }
        } catch (RuntimeException e) {
            System.out.println("outer caught " + e.getMessage());
        }
        RuntimeException wrapped = new RuntimeException("wrapper", new IllegalArgumentException("cause"));
        System.out.println(wrapped.getCause().getMessage());
    }

    static int test() {
        try {
            return 1;
        } finally {
            System.out.println("finally before return");
        }
    }
}
