public class Main {
    static class Resource implements AutoCloseable {
        private final String name;

        Resource(String name) {
            this.name = name;
            System.out.println("open " + name);
        }

        void use(boolean fail) {
            System.out.println("use " + name);
            if (fail) throw new IllegalStateException("failed using " + name);
        }

        @Override
        public void close() {
            System.out.println("close " + name);
        }
    }

    static class BadClose implements AutoCloseable {
        public void close() throws Exception {
            throw new Exception("close failed");
        }
    }

    public static void main(String[] args) throws Exception {
        try (Resource a = new Resource("A"); Resource b = new Resource("B")) {
            a.use(false);
            b.use(false);
        }
        try (Resource c = new Resource("C")) {
            c.use(true);
        } catch (IllegalStateException e) {
            System.out.println("caught " + e.getMessage());
        } finally {
            System.out.println("finally");
        }
        try (BadClose bc = new BadClose()) {
            throw new RuntimeException("body failed");
        } catch (Exception e) {
            System.out.println(e.getMessage() + " suppressed=" + e.getSuppressed().length + " " + e.getSuppressed()[0].getMessage());
        }
        Resource r = new Resource("D");
        try (r) {
            r.use(false);
        }
    }
}
