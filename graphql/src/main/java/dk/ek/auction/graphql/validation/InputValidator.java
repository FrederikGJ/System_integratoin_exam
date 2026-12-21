package dk.ek.auction.graphql.validation;

import java.util.regex.Pattern;

import dk.ek.auction.graphql.error.ApiException;
import dk.ek.auction.graphql.error.ErrorCode;

// Fælles validering af det, klienten sender. Fejlbeskederne gentager aldrig klientens tekst
public final class InputValidator {

    // Et positivt heltal på højst 18 cifre, så det altid kan ligge i en BIGINT
    private static final Pattern ID_PATTERN = Pattern.compile("[1-9][0-9]{0,17}");

    // Klassen har kun statiske metoder og skal ikke oprettes
    private InputValidator() {
    }

    // Læser et id som et positivt heltal og fejler med VALIDATION_ERROR, hvis det er noget andet
    public static long parseId(String fieldName, String value) {
        if (value == null || !ID_PATTERN.matcher(value).matches()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, fieldName + " skal være et positivt heltal");
        }
        return Long.parseLong(value);
    }

    // Fjerner mellemrum i enderne og kontrollerer, at teksten har 1 til maximumLength tegn og ingen kontroltegn
    public static String requireText(String fieldName, String value, int maximumLength) {
        String trimmedValue = value == null ? "" : value.strip();
        if (trimmedValue.isEmpty() || trimmedValue.length() > maximumLength) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    fieldName + " skal være mellem 1 og " + maximumLength + " tegn");
        }
        if (containsControlCharacters(trimmedValue)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, fieldName + " må ikke indeholde kontroltegn");
        }
        return trimmedValue;
    }

    // Fortæller, om teksten har kontroltegn ud over linjeskift og tabulator, fx et nul-tegn som databasen ikke kan gemme
    public static boolean containsControlCharacters(String value) {
        return value.chars().anyMatch(InputValidator::isForbiddenControlCharacter);
    }

    // Fortæller, om et tegn er et kontroltegn, der ikke er linjeskift eller tabulator
    private static boolean isForbiddenControlCharacter(int character) {
        boolean isAllowedWhitespace = character == '\n' || character == '\r' || character == '\t';
        return Character.isISOControl(character) && !isAllowedWhitespace;
    }
}
