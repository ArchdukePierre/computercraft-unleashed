public class Main {
    static class Account {
        private static int nextId = 1000;
        protected final int id;
        protected double balance;
        Account(double initial) { id = nextId++; balance = initial; }
        void deposit(double amt) {
            if (amt <= 0) throw new IllegalArgumentException("amount must be positive");
            balance += amt;
        }
        boolean withdraw(double amt) {
            if (amt > balance) return false;
            balance -= amt;
            return true;
        }
        double monthlyInterest() { return 0; }
        @Override public String toString() { return getClass().getSimpleName() + "[" + id + ", " + String.format("%.2f", balance) + "]"; }
    }

    static class Savings extends Account {
        private final double rate;
        Savings(double initial, double rate) { super(initial); this.rate = rate; }
        @Override double monthlyInterest() { return balance * rate / 12; }
    }

    static class Checking extends Account {
        private final double overdraft;
        Checking(double initial, double overdraft) { super(initial); this.overdraft = overdraft; }
        @Override boolean withdraw(double amt) {
            if (amt > balance + overdraft) return false;
            balance -= amt;
            return true;
        }
        @Override public String toString() { return super.toString() + " overdraft=" + overdraft; }
    }

    public static void main(String[] args) {
        Account[] accounts = {new Savings(1000, 0.06), new Checking(100, 50), new Account(10)};
        for (Account a : accounts) {
            System.out.println(a + " withdraw 120: " + a.withdraw(120) + " -> " + a);
        }
        for (Account a : accounts) {
            a.deposit(25.5);
            System.out.printf("%s interest %.4f%n", a, a.monthlyInterest());
        }
        try {
            accounts[0].deposit(-5);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
        Account x = accounts[1];
        if (x instanceof Checking ch) System.out.println("checking " + ch.overdraft);
        System.out.println(accounts[0] instanceof Account);
        Object o = accounts[2];
        System.out.println(o.getClass() == Account.class);
    }
}
