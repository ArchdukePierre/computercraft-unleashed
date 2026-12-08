import java.util.*;

public class Main {
    static class InsufficientFundsException extends Exception {
        private final double shortfall;

        InsufficientFundsException(String message, double shortfall) {
            super(message);
            this.shortfall = shortfall;
        }

        double getShortfall() { return shortfall; }
    }

    static abstract class Account {
        private static int nextId = 1000;
        protected final int id;
        protected double balance;
        private final List<String> log = new ArrayList<>();

        Account(double opening) {
            id = nextId++;
            balance = opening;
            record("open " + fmt(opening));
        }

        static String fmt(double v) { return String.format("%.2f", v); }

        void record(String s) { log.add(s); }

        void deposit(double amt) {
            if (amt <= 0) throw new IllegalArgumentException("Deposit must be positive");
            balance += amt;
            record("deposit " + fmt(amt));
        }

        void withdraw(double amt) throws InsufficientFundsException {
            if (amt > available()) throw new InsufficientFundsException("Insufficient funds in " + id, amt - available());
            balance -= amt;
            record("withdraw " + fmt(amt));
        }

        double available() { return balance; }

        abstract void monthEnd();

        List<String> history() { return Collections.unmodifiableList(log); }

        @Override
        public String toString() { return getClass().getSimpleName() + "#" + id + "[" + fmt(balance) + "]"; }
    }

    static class Savings extends Account {
        private final double rate;

        Savings(double opening, double rate) {
            super(opening);
            this.rate = rate;
        }

        void monthEnd() {
            double interest = balance * rate / 12;
            balance += interest;
            record("interest " + fmt(interest));
        }
    }

    static class Checking extends Account {
        private final double overdraft;

        Checking(double opening, double overdraft) {
            super(opening);
            this.overdraft = overdraft;
        }

        @Override
        double available() { return balance + overdraft; }

        void monthEnd() {
            if (balance < 0) {
                balance -= 25;
                record("fee 25.00");
            }
        }
    }

    public static void main(String[] args) {
        List<Account> accounts = List.of(new Savings(1000, 0.05), new Checking(200, 300), new Savings(50, 0.02));
        double[] withdrawals = {150, 450, 100};
        for (int i = 0; i < accounts.size(); i++) {
            Account a = accounts.get(i);
            try {
                a.withdraw(withdrawals[i]);
                System.out.println("ok " + a);
            } catch (InsufficientFundsException e) {
                System.out.println(e.getMessage() + " short by " + Account.fmt(e.getShortfall()));
            }
        }
        try {
            accounts.get(0).deposit(-5);
        } catch (IllegalArgumentException e) {
            System.out.println("error: " + e.getMessage());
        }
        for (Account a : accounts) a.monthEnd();
        accounts.forEach(System.out::println);
        System.out.println(accounts.get(1).history());
        double total = accounts.stream().mapToDouble(a -> a.balance).sum();
        System.out.printf("total %.2f%n", total);
        try {
            accounts.get(0).history().add("hack");
        } catch (UnsupportedOperationException e) {
            System.out.println("history is read-only");
        }
    }
}
