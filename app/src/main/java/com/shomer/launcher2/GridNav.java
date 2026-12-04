package com.shomer.launcher2;

/**
 * D-pad movement over app pages, pure and unit-tested. Rules: Left/Right walk a row and flow onto the
 * previous/next page at the row's edge (same row; after the last page comes the first); Up/Down walk a
 * column and wrap within the page; a move onto an empty slot of a short last page lands on the page's last
 * app. Every app is reachable and no key ever leaves the grid without a focused app.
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
        int pages = pages(count, perPage);
        int page = index / perPage, slot = index % perPage;
        int row = slot / cols, col = slot % cols;
        int n = onPage(count, perPage, page);
        int rows = (n + cols - 1) / cols;
        switch (dir) {
            case RIGHT: {
                if (col < cols - 1 && slot + 1 < n) return index + 1;
                int p = (page + 1) % pages;
                return at(count, cols, perPage, p, row, 0);
            }
            case LEFT: {
                if (col > 0) return index - 1;
                int p = (page - 1 + pages) % pages;
                return at(count, cols, perPage, p, row, cols - 1);
            }
            case DOWN: {
                if (rows <= 1) return index;
                if (row + 1 < rows) {
                    int s = (row + 1) * cols + col;
                    return page * perPage + Math.min(s, n - 1);
                }
                return page * perPage + col; // wrap to the top of the column
            }
            case UP: {
                if (rows <= 1) return index;
                if (row > 0) return index - cols;
                int lastRow = rows - 1;
                int s = lastRow * cols + col;
                return page * perPage + Math.min(s, n - 1);
            }
            default:
                return index;
        }
    }

    /** The app at (row, col) of `page`, or the nearest one before it on that page. */
    static int at(int count, int cols, int perPage, int page, int row, int col) {
        int n = onPage(count, perPage, page);
        int s = Math.min(row * cols + col, n - 1);
        return page * perPage + Math.max(0, s);
    }
}
