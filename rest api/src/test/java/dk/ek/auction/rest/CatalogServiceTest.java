package dk.ek.auction.rest;

import dk.ek.auction.rest.exception.ApiException;
import dk.ek.auction.rest.model.*;
import dk.ek.auction.rest.repository.*;
import dk.ek.auction.rest.service.CatalogService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import java.time.OffsetDateTime;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CatalogServiceTest {
    private final ItemRepository itemRepository = mock(ItemRepository.class);
    private final CategoryRepository categoryRepository = mock(CategoryRepository.class);
    private final SellerRepository sellerRepository = mock(SellerRepository.class);
    private final CatalogService catalogService = new CatalogService(itemRepository, categoryRepository, sellerRepository);

    // Kontrollerer at en sælger kan oprette en vare
    @Test
    void createsOwnedItem() {
        ItemRequest request = new ItemRequest("Laptop", "Computer", 1L, 50000L);
        Item expectedItem = exampleItem();
        when(sellerRepository.findById(5)).thenReturn(Optional.of(new Seller(5, "Seller", "Demo")));
        when(categoryRepository.findById(1)).thenReturn(Optional.of(new Category(1, "Elektronik", "Demo")));
        when(itemRepository.create(5, request)).thenReturn(expectedItem);
        assertEquals(expectedItem, catalogService.createItem(5, request));
    }

    // Kontrollerer at en anden bruger ikke kan slette varen
    @Test
    void rejectsOtherOwner() {
        when(itemRepository.findById(1)).thenReturn(Optional.of(exampleItem()));
        ApiException exception = assertThrows(ApiException.class, () -> catalogService.deleteItem(1, 4));
        assertEquals(HttpStatus.FORBIDDEN, exception.getStatus());
        verify(itemRepository, never()).delete(anyLong(), anyLong());
    }

    // Kontrollerer håndteringen af en manglende vare
    @Test
    void rejectsMissingItem() {
        when(itemRepository.findById(999)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ApiException.class, () -> catalogService.findItem(999)).getStatus());
    }

    // Opretter en testvare med kendt ejer
    private Item exampleItem() {
        OffsetDateTime timestamp = OffsetDateTime.now();
        return new Item(1, 5, 1, "Laptop", "Computer", 50000, timestamp, timestamp);
    }
}
