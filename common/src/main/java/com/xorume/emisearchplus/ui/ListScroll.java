package com.xorume.emisearchplus.ui;

/** Seleção e rolagem de uma lista maior que a área visível (só a conta, sem desenho). */
final class ListScroll {
    /** Linhas por passo da roda do mouse. */
    private static final int WHEEL_ROWS = 3;

    private int size, visible = 1, selected, offset;
    /** Fração de rolagem acumulada (touchpads mandam passos menores que 1). */
    private double wheel;

    void reset(int size) {
        this.size = size;
        selected = 0;
        offset = 0;
        wheel = 0;
    }

    void setVisible(int rows) {
        visible = Math.max(1, rows);
        scrollTo(offset);
    }

    int selected() { return selected; }

    /** Índice da primeira linha mostrada. */
    int offset() { return offset; }

    /** Quantas linhas são mostradas. */
    int rows() { return Math.min(visible, size); }

    boolean scrolls() { return size > visible; }

    /** ↑/↓: dá a volta nas pontas. */
    void move(int by) {
        if (size == 0) return;
        selected = Math.floorMod(selected + by, size);
        reveal();
    }

    /** Page Up/Down: para nas pontas. */
    void page(int by) {
        if (size == 0) return;
        selected = clamp(selected + by * visible, 0, size - 1);
        reveal();
    }

    /** Roda do mouse (positivo = para cima). A seleção fica dentro do que está à vista. */
    void wheel(double amount) {
        wheel += amount * WHEEL_ROWS;
        int rows = (int) wheel;
        wheel -= rows;
        scrollTo(offset - rows);
    }

    void scrollTo(int first) {
        offset = clamp(first, 0, Math.max(0, size - visible));
        if (size > 0) selected = clamp(selected, offset, offset + rows() - 1);
    }

    private void reveal() {
        if (selected < offset) offset = selected;
        else if (selected >= offset + visible) offset = selected - visible + 1;
    }

    /** Altura da alça numa barra de altura h. */
    int thumbHeight(int h) {
        return size == 0 ? h : Math.max(4, (int) ((long) h * rows() / size));
    }

    int thumbTop(int h) {
        int range = size - visible;
        return range <= 0 ? 0 : (int) ((long) (h - thumbHeight(h)) * offset / range);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
