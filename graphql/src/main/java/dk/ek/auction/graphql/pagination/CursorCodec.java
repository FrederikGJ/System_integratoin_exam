package dk.ek.auction.graphql.pagination;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import dk.ek.auction.graphql.error.ApiException;
import dk.ek.auction.graphql.error.ErrorCode;
import dk.ek.auction.graphql.validation.InputValidator;

// Oversætter mellem id'er og cursors. En cursor er id'et i base64, så klienten ikke skal kende dens indhold
public final class CursorCodec {

    private static final String INVALID_CURSOR_MESSAGE = "after er ikke en gyldig cursor";

    // Klassen har kun statiske metoder og skal ikke oprettes
    private CursorCodec() {
    }

    // Laver cursoren, der peger på rækken med det givne id
    public static String encode(long id) {
        byte[] idBytes = Long.toString(id).getBytes(StandardCharsets.UTF_8);
        return Base64.getEncoder().encodeToString(idBytes);
    }

    // Læser id'et ud af en cursor og fejler med VALIDATION_ERROR, hvis cursoren ikke er lavet af encode
    public static long decode(String cursor) {
        try {
            byte[] idBytes = Base64.getDecoder().decode(cursor);
            return InputValidator.parseId("after", new String(idBytes, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException | ApiException invalidCursor) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, INVALID_CURSOR_MESSAGE);
        }
    }
}
