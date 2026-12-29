package com.xorume.emisearchplus.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ListScrollTest {
    private static ListScroll list(int size, int visible) {
        ListScroll s = new ListScroll();
        s.reset(size);
        s.setVisible(visible);
        return s;
    }

    private static void at(ListScroll s, int selected, int offset) {
        assertEquals(selected + " from " + offset, s.selected() + " from " + s.offset());
    }

    @Test
    void arrowsKeepTheSelectionInView() {
        ListScroll s = list(20, 8);
        for (int i = 0; i < 8; i++) s.move(1);
        at(s, 8, 1);
        for (int i = 0; i < 8; i++) s.move(-1);
        at(s, 0, 0);
    }

    @Test
    void arrowsWrapAround() {
        ListScroll s = list(20, 8);
        s.move(-1);
        at(s, 19, 12);
        s.move(1);
        at(s, 0, 0);
    }

    @Test
    void pagesStopAtTheEnds() {
        ListScroll s = list(20, 8);
        s.page(1);
        at(s, 8, 1);
        s.page(1);
        s.page(1);
        at(s, 19, 12);
        s.page(-1);
        s.page(-1);
        s.page(-1);
        at(s, 0, 0);
    }

    @Test
    void wheelStopsAtTheEndsAndCarriesTheSelection() {
        ListScroll s = list(20, 8);
        s.wheel(-1);
        at(s, 3, 3);
        s.wheel(-100);
        at(s, 12, 12);
        s.wheel(100);
        at(s, 7, 0);
    }

    @Test
    void smallWheelStepsAddUp() {
        ListScroll s = list(20, 8);
        s.wheel(-0.25);
        assertEquals(0, s.offset());
        s.wheel(-0.25);
        assertEquals(1, s.offset());
    }

    @Test
    void shortListDoesNotScroll() {
        ListScroll s = list(3, 8);
        assertFalse(s.scrolls());
        assertEquals(3, s.rows());
        s.wheel(-5);
        at(s, 0, 0);
        s.page(1);
        at(s, 2, 0);
    }

    @Test
    void lessRoomKeepsTheListFilled() {
        ListScroll s = list(20, 8);
        s.move(-1);
        s.setVisible(10);
        at(s, 19, 10);
    }

    @Test
    void thumbReachesBothEnds() {
        ListScroll s = list(1000, 8);
        assertEquals(0, s.thumbTop(88));
        s.scrollTo(1000);
        assertEquals(88, s.thumbTop(88) + s.thumbHeight(88));
    }

    @Test
    void emptyList() {
        ListScroll s = list(0, 8);
        s.move(1);
        s.page(1);
        s.wheel(-1);
        at(s, 0, 0);
    }
}
