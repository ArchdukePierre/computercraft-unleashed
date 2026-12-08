public class Main {
    static class ValidationException extends RuntimeException {
        ValidationException(String msg) {
            super(msg);
        }
    }

    static void validate(int age) {
        if (age < 0) {
            throw new ValidationException("age must be >= 0, got " + age);
        }
        System.out.println("valid " + age);
    }

    public static void main(String[] args) {
        validate(5);
        validate(-2);
    }
}
