struct NoCopy {
    NoCopy() {}
    NoCopy(const NoCopy&) = delete;
};
int main() {
    NoCopy a;
    NoCopy b = a;
    return 0;
}
