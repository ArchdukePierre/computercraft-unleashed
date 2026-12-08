#include <iostream>
#include <vector>
#include <iomanip>
#include <stdexcept>
class Matrix {
public:
    Matrix(int r, int c, double fill = 0) : rows_(r), cols_(c), data_(static_cast<size_t>(r * c), fill) {}
    static Matrix identity(int n) {
        Matrix m(n, n);
        for (int i = 0; i < n; i++) m(i, i) = 1;
        return m;
    }
    double& operator()(int r, int c) { return data_[static_cast<size_t>(r * cols_ + c)]; }
    double operator()(int r, int c) const { return data_[static_cast<size_t>(r * cols_ + c)]; }
    Matrix operator*(const Matrix& o) const {
        if (cols_ != o.rows_) throw std::domain_error("dimension mismatch");
        Matrix out(rows_, o.cols_);
        for (int i = 0; i < rows_; i++)
            for (int j = 0; j < o.cols_; j++)
                for (int k = 0; k < cols_; k++) out(i, j) += (*this)(i, k) * o(k, j);
        return out;
    }
    Matrix pow(int e) const {
        Matrix result = identity(rows_), base = *this;
        while (e > 0) {
            if (e & 1) result = result * base;
            base = base * base;
            e >>= 1;
        }
        return result;
    }
    friend std::ostream& operator<<(std::ostream& os, const Matrix& m) {
        for (int i = 0; i < m.rows_; i++) {
            for (int j = 0; j < m.cols_; j++) os << std::setw(8) << m(i, j);
            os << '\n';
        }
        return os;
    }
private:
    int rows_, cols_;
    std::vector<double> data_;
};
int main() {
    Matrix fib(2, 2);
    fib(0, 0) = fib(0, 1) = fib(1, 0) = 1;
    std::cout << fib.pow(10);
    Matrix a(2, 3), b(3, 2);
    for (int i = 0; i < 2; i++)
        for (int j = 0; j < 3; j++) {
            a(i, j) = i + j;
            b(j, i) = i * j + 1;
        }
    std::cout << a * b;
    try {
        std::cout << a * a;
    } catch (const std::domain_error& e) {
        std::cout << "caught: " << e.what() << '\n';
    }
}
