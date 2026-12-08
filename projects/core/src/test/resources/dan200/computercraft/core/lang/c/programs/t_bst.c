#include <stdio.h>
#include <stdlib.h>
typedef struct Tree { int key; struct Tree *left, *right; } Tree;
static Tree *insert(Tree *t, int key) {
    if (!t) {
        t = calloc(1, sizeof(Tree));
        t->key = key;
    } else if (key < t->key) {
        t->left = insert(t->left, key);
    } else if (key > t->key) {
        t->right = insert(t->right, key);
    }
    return t;
}
static Tree *min_node(Tree *t) { while (t->left) t = t->left; return t; }
static Tree *delete(Tree *t, int key) {
    if (!t) return NULL;
    if (key < t->key) t->left = delete(t->left, key);
    else if (key > t->key) t->right = delete(t->right, key);
    else {
        if (!t->left || !t->right) {
            Tree *child = t->left ? t->left : t->right;
            free(t);
            return child;
        }
        Tree *m = min_node(t->right);
        t->key = m->key;
        t->right = delete(t->right, m->key);
    }
    return t;
}
static int height(const Tree *t) {
    if (!t) return 0;
    int l = height(t->left), r = height(t->right);
    return 1 + (l > r ? l : r);
}
static void inorder(const Tree *t) {
    if (!t) return;
    inorder(t->left);
    printf(" %d", t->key);
    inorder(t->right);
}
static void destroy(Tree *t) {
    if (!t) return;
    destroy(t->left);
    destroy(t->right);
    free(t);
}
int main(void) {
    int keys[] = { 50, 30, 70, 20, 40, 60, 80, 35, 45, 65 };
    Tree *root = NULL;
    for (size_t i = 0; i < sizeof keys / sizeof keys[0]; i++) root = insert(root, keys[i]);
    printf("inorder:");
    inorder(root);
    printf("\nheight %d\n", height(root));
    root = delete(root, 30);
    root = delete(root, 50);
    root = delete(root, 99);
    printf("after:");
    inorder(root);
    printf("\nroot %d height %d\n", root->key, height(root));
    destroy(root);
    return 0;
}
