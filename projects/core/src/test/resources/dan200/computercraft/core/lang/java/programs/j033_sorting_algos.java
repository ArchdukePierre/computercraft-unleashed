import java.util.Arrays;

public class Main {
    static void bubble(int[] a) {
        for (int i = 0; i < a.length - 1; i++)
            for (int j = 0; j < a.length - 1 - i; j++)
                if (a[j] > a[j + 1]) {
                    int t = a[j];
                    a[j] = a[j + 1];
                    a[j + 1] = t;
                }
    }

    static void quick(int[] a, int lo, int hi) {
        if (lo >= hi) return;
        int p = a[(lo + hi) / 2], i = lo, j = hi;
        while (i <= j) {
            while (a[i] < p) i++;
            while (a[j] > p) j--;
            if (i <= j) {
                int t = a[i];
                a[i++] = a[j];
                a[j--] = t;
            }
        }
        quick(a, lo, j);
        quick(a, i, hi);
    }

    static int[] mergeSort(int[] a) {
        if (a.length < 2) return a;
        int mid = a.length / 2;
        int[] l = mergeSort(Arrays.copyOfRange(a, 0, mid));
        int[] r = mergeSort(Arrays.copyOfRange(a, mid, a.length));
        int[] out = new int[a.length];
        int i = 0, j = 0, k = 0;
        while (i < l.length && j < r.length) out[k++] = l[i] <= r[j] ? l[i++] : r[j++];
        while (i < l.length) out[k++] = l[i++];
        while (j < r.length) out[k++] = r[j++];
        return out;
    }

    static int binarySearch(int[] a, int key) {
        int lo = 0, hi = a.length - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (a[mid] < key) lo = mid + 1;
            else if (a[mid] > key) hi = mid - 1;
            else return mid;
        }
        return -(lo + 1);
    }

    public static void main(String[] args) {
        int[] data = {38, 27, 43, 3, 9, 82, 10, 3, -5, 0};
        int[] a = data.clone();
        bubble(a);
        System.out.println(Arrays.toString(a));
        int[] b = Arrays.copyOf(data, data.length);
        quick(b, 0, b.length - 1);
        System.out.println(Arrays.toString(b));
        System.out.println(Arrays.toString(mergeSort(data)));
        System.out.println(binarySearch(a, 43) + " " + binarySearch(a, 44));
        System.out.println(Arrays.toString(data));
        int[][] m1 = {{1, 2}, {3, 4}}, m2 = {{5, 6}, {7, 8}};
        int[][] prod = new int[2][2];
        for (int i = 0; i < 2; i++)
            for (int j = 0; j < 2; j++)
                for (int k = 0; k < 2; k++)
                    prod[i][j] += m1[i][k] * m2[k][j];
        System.out.println(Arrays.deepToString(prod));
        boolean[] sieve = new boolean[50];
        Arrays.fill(sieve, true);
        sieve[0] = sieve[1] = false;
        for (int i = 2; i * i < 50; i++)
            if (sieve[i])
                for (int j = i * i; j < 50; j += i) sieve[j] = false;
        StringBuilder primes = new StringBuilder();
        for (int i = 0; i < 50; i++) if (sieve[i]) primes.append(i).append(' ');
        System.out.println(primes.toString().trim());
    }
}
