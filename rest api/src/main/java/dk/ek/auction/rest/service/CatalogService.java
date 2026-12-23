package dk.ek.auction.rest.service;

import dk.ek.auction.rest.exception.ApiException;
import dk.ek.auction.rest.model.*;
import dk.ek.auction.rest.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {
    private final ItemRepository itemRepository;
    private final CategoryRepository categoryRepository;
    private final SellerRepository sellerRepository;

    // Modtager katalogets repositories
    public CatalogService(ItemRepository itemRepository, CategoryRepository categoryRepository,
                          SellerRepository sellerRepository) {
        this.itemRepository = itemRepository;
        this.categoryRepository = categoryRepository;
        this.sellerRepository = sellerRepository;
    }

    // Henter en side af aktive varer
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<Item> findItems(PageQuery query) { return itemRepository.findAll(query); }

    // Henter en side af kategorier
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<Category> findCategories(PageQuery query) { return categoryRepository.findAll(query); }

    // Henter en side af sælgere
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<Seller> findSellers(PageQuery query) { return sellerRepository.findAll(query); }

    // Henter en aktiv vare
    public Item findItem(long itemId) {
        return itemRepository.findById(itemId).orElseThrow(() -> notFound("ITEM_NOT_FOUND"));
    }

    // Henter en kategori
    public Category findCategory(long categoryId) {
        return categoryRepository.findById(categoryId).orElseThrow(() -> notFound("CATEGORY_NOT_FOUND"));
    }

    // Henter en sælger
    public Seller findSeller(long sellerId) {
        return sellerRepository.findById(sellerId).orElseThrow(() -> notFound("SELLER_NOT_FOUND"));
    }

    // Opretter en vare for den autentificerede sælger
    @Transactional
    public Item createItem(long sellerId, ItemRequest request) {
        if (sellerRepository.findById(sellerId).isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_A_SELLER", "Brugeren er ikke registreret som sælger");
        }
        validateCategory(request.categoryId());
        return itemRepository.create(sellerId, request);
    }

    // Opdaterer sælgerens egen vare
    @Transactional
    public Item updateItem(long itemId, long sellerId, ItemRequest request) {
        validateOwner(findItem(itemId), sellerId);
        validateCategory(request.categoryId());
        return itemRepository.update(itemId, sellerId, request).orElseThrow(() -> notFound("ITEM_NOT_FOUND"));
    }

    // Fjerner sælgerens egen vare fra kataloget
    @Transactional
    public void deleteItem(long itemId, long sellerId) {
        validateOwner(findItem(itemId), sellerId);
        if (!itemRepository.delete(itemId, sellerId)) {
            throw notFound("ITEM_NOT_FOUND");
        }
    }

    // Sikrer at kategorien findes
    private void validateCategory(long categoryId) {
        if (categoryRepository.findById(categoryId).isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CATEGORY_NOT_FOUND", "Kategorien findes ikke");
        }
    }

    // Sikrer at brugeren ejer varen
    private void validateOwner(Item item, long sellerId) {
        if (item.sellerId() != sellerId) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_ITEM_OWNER", "Du ejer ikke varen");
        }
    }

    // Opretter en fejl for manglende ressourcer
    private ApiException notFound(String code) {
        return new ApiException(HttpStatus.NOT_FOUND, code, "Ressourcen findes ikke");
    }
}
