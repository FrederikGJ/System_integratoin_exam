package dk.ek.auction.rest.controller;

import dk.ek.auction.rest.model.*;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.Link;
import org.springframework.hateoas.PagedModel;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import java.util.List;
import java.util.function.Function;

@Component
public class CatalogLinks {
    private static final String BASE_PATH = "/api/v1";

    // Tilføjer varelinks og kun tilladte skrivehandlinger
    public EntityModel<Item> item(Item item, JwtAuthenticationToken authentication) {
        String itemPath = BASE_PATH + "/items/" + item.id();
        EntityModel<Item> model = EntityModel.of(item,
                Link.of(itemPath), Link.of(BASE_PATH + "/items", "collection"),
                Link.of(BASE_PATH + "/categories/" + item.categoryId(), "category"),
                Link.of(BASE_PATH + "/sellers/" + item.sellerId(), "seller"));
        if (item.sellerId() == userId(authentication) && canWrite(authentication)) {
            model.add(Link.of(itemPath, "update"), Link.of(itemPath, "delete"));
        }
        return model;
    }

    // Tilføjer links til en kategori og dens samling
    public EntityModel<Category> category(Category category) {
        return EntityModel.of(category, Link.of(BASE_PATH + "/categories/" + category.id()),
                Link.of(BASE_PATH + "/categories", "collection"),
                Link.of(BASE_PATH + "/items", "items"));
    }

    // Tilføjer links til sælgeren og kataloget
    public EntityModel<Seller> seller(Seller seller) {
        return EntityModel.of(seller, Link.of(BASE_PATH + "/sellers/" + seller.id()),
                Link.of(BASE_PATH + "/sellers", "collection"), Link.of(BASE_PATH + "/items", "items"));
    }

    // Tilføjer metadata og navigationslinks til en side
    public <T> PagedModel<EntityModel<T>> page(PageResult<T> result, String resourcePath,
                                               Function<T, EntityModel<T>> mapper) {
        PageQuery query = result.query();
        List<EntityModel<T>> entities = result.content().stream().map(mapper).toList();
        PagedModel.PageMetadata metadata = new PagedModel.PageMetadata(query.size(), query.page(), result.totalElements());
        PagedModel<EntityModel<T>> model = PagedModel.of(entities, metadata);
        long lastPage = Math.max(0, metadata.getTotalPages() - 1);
        model.add(pageLink(resourcePath, query, query.page(), "self"));
        model.add(pageLink(resourcePath, query, 0, "first"));
        model.add(pageLink(resourcePath, query, lastPage, "last"));
        if (query.page() > 0) {
            model.add(pageLink(resourcePath, query, query.page() - 1, "prev"));
        }
        if (query.page() < lastPage) {
            model.add(pageLink(resourcePath, query, query.page() + 1, "next"));
        }
        return model;
    }

    // Henter brugerens ID fra det validerede access token
    public long userId(JwtAuthenticationToken authentication) {
        return Long.parseLong(authentication.getToken().getClaimAsString("user_id"));
    }

    // Kontrollerer om klienten har tilladelse til at skrive
    public boolean canWrite(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("SCOPE_catalog.write"));
    }

    // Bygger et navigationslink der bevarer søgeparametrene
    private Link pageLink(String resourcePath, PageQuery query, long pageNumber, String relation) {
        String href = UriComponentsBuilder.fromPath(BASE_PATH + resourcePath)
                .queryParam("search", "{search}").queryParam("page", pageNumber)
                .queryParam("size", query.size()).encode().buildAndExpand(query.search()).toUriString();
        return Link.of(href, relation);
    }
}
