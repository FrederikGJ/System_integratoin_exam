package dk.ek.auction.rest;

import dk.ek.auction.rest.exception.ApiException;
import dk.ek.auction.rest.model.PageQuery;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PageQueryTest {
    // Kontrollerer søgning og forskydning af sider
    @Test
    void calculatesOffset() {
        PageQuery query = new PageQuery(" laptop ", 2, 10);
        assertEquals("laptop", query.search());
        assertEquals(20, query.offset());
    }

    // Kontrollerer at ugyldig paginering afvises
    @Test
    void rejectsInvalidPages() {
        assertThrows(ApiException.class, () -> new PageQuery("", -1, 10));
        assertThrows(ApiException.class, () -> new PageQuery("", 0, 101));
        assertThrows(ApiException.class, () -> new PageQuery("x".repeat(101), 0, 10));
    }
}
