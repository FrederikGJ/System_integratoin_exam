package dk.ek.auction.rest.controller;

import dk.ek.auction.rest.model.*;
import dk.ek.auction.rest.service.CatalogService;
import jakarta.validation.Valid;
import org.springframework.hateoas.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import java.net.URI;

@RestController
@RequestMapping("/api/v1")
public class CatalogController {
    private final CatalogService catalogService;
    private final CatalogLinks catalogLinks;

    // Modtager katalogets forretningslogik og linkbygger
    public CatalogController(CatalogService catalogService, CatalogLinks catalogLinks) {
        this.catalogService = catalogService;
        this.catalogLinks = catalogLinks;
    }

    // Viser klienten katalogets tilgængelige ressourcer
    @GetMapping
    public RepresentationModel<?> index() {
        return new RepresentationModel<>()
                .add(Link.of("/api/v1"), Link.of("/api/v1/items", "items"),
                        Link.of("/api/v1/categories", "categories"), Link.of("/api/v1/sellers", "sellers"),
                        Link.of("/api/v1/auth/logout", "logout"));
    }

    // Henter aktive varer med søgning og paginering
    @GetMapping("/items")
    public PagedModel<EntityModel<Item>> findItems(@RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size,
            JwtAuthenticationToken authentication) {
        return catalogLinks.page(catalogService.findItems(new PageQuery(search, page, size)),
                "/items", item -> catalogLinks.item(item, authentication));
    }

    // Henter kategorier med søgning og paginering
    @GetMapping("/categories")
    public PagedModel<EntityModel<Category>> findCategories(@RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return catalogLinks.page(catalogService.findCategories(new PageQuery(search, page, size)),
                "/categories", catalogLinks::category);
    }

    // Henter sælgere med søgning og paginering
    @GetMapping("/sellers")
    public PagedModel<EntityModel<Seller>> findSellers(@RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return catalogLinks.page(catalogService.findSellers(new PageQuery(search, page, size)),
                "/sellers", catalogLinks::seller);
    }

    // Henter en vare med kontekstuelle links
    @GetMapping("/items/{itemId}")
    public EntityModel<Item> findItem(@PathVariable long itemId, JwtAuthenticationToken authentication) {
        return catalogLinks.item(catalogService.findItem(itemId), authentication);
    }

    // Henter en kategori ud fra dens ID
    @GetMapping("/categories/{categoryId}")
    public EntityModel<Category> findCategory(@PathVariable long categoryId) {
        return catalogLinks.category(catalogService.findCategory(categoryId));
    }

    // Henter en sælger ud fra brugerens ID
    @GetMapping("/sellers/{sellerId}")
    public EntityModel<Seller> findSeller(@PathVariable long sellerId) {
        return catalogLinks.seller(catalogService.findSeller(sellerId));
    }

    // Opretter en vare for den autentificerede sælger
    @PostMapping("/items")
    public ResponseEntity<EntityModel<Item>> createItem(@Valid @RequestBody ItemRequest request,
                                                         JwtAuthenticationToken authentication) {
        Item item = catalogService.createItem(catalogLinks.userId(authentication), request);
        return ResponseEntity.created(URI.create("/api/v1/items/" + item.id()))
                .body(catalogLinks.item(item, authentication));
    }

    // Erstatter de redigerbare felter på sælgerens vare
    @PutMapping("/items/{itemId}")
    public EntityModel<Item> updateItem(@PathVariable long itemId, @Valid @RequestBody ItemRequest request,
                                       JwtAuthenticationToken authentication) {
        return catalogLinks.item(catalogService.updateItem(itemId, catalogLinks.userId(authentication), request),
                authentication);
    }

    // Fjerner sælgerens vare fra det aktive katalog
    @DeleteMapping("/items/{itemId}")
    public ResponseEntity<Void> deleteItem(@PathVariable long itemId, JwtAuthenticationToken authentication) {
        catalogService.deleteItem(itemId, catalogLinks.userId(authentication));
        return ResponseEntity.noContent().build();
    }
}
