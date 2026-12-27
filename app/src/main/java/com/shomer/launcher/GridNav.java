package com.shomer.launcher;

/**
 * D-pad movement over app pages, pure and unit-tested. Right walks the first row, then the second, then the
 * third, then the next page; Down does the same by columns. Left and Up walk the same ways backwards, so every
 * app is passed exactly once in either order, also on a short last page. After the very last app comes the first;
 * before the very first there is nothing: Left and Up stay on it (AppsScreen makes a fresh Left there go home).
 */
final class GridNav {
    private GridNav() {}

    static final int UP = 0, DOWN = 1, LEFT = 2, RIGHT = 3;

    static int pages(int count, int perPage) {
        return Math.max(1, (count + perPage - 1) / perPage);
    }

    static int onPage(int count, int perPage, int page) {
        return Math.max(0, Math.min(perPage, count - page * perPage));
    }

    /** The new index after `dir` from `index`, or `index` if nothing moves (count 0 gives -1). */
    static int move(int index, int count, int cols, int perPage, int dir) {
        if (count <= 0) return -1;
        if (index < 0 || index >= count) return 0;
        // The apps lie in rows, so walking by rows is walking the list itself.
        if (dir == RIGHT) return (index + 1) % count;
        if (dir == LEFT) return Math.max(0, index - 1);
        if (dir != DOWN && dir != UP) return index;
        int pages = pages(count, perPage);
        int page = index / perPage, slot = index % perPage;
        int col = slot % cols;
        int n = onPage(count, perPage, page);
        if (dir == DOWN) {
            if (slot + cols < n) return index + cols;
            if (col + 1 < Math.min(cols, n)) return page * perPage + col + 1; // the top of the next column
            return (page + 1) % pages * perPage;
        }
        if (slot >= cols) return index - cols;
        if (col > 0) return page * perPage + bottom(n, cols, col - 1);
        if (page == 0) return index;
        int before = onPage(count, perPage, page - 1);
        return (page - 1) * perPage + bottom(before, cols, Math.min(cols, before) - 1);
    }

    /** The lowest slot of column `col` on a page of `n` apps. */
    private static int bottom(int n, int cols, int col) {
        return col + (n - 1 - col) / cols * cols;
    }
}
