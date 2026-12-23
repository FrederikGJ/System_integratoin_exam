package dk.ek.auction.sse.handler;

import dk.ek.auction.sse.service.AuctionNotFoundException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

// Oversætter fejl til HTTP-svar, før en stream er åbnet. Svarene gentager aldrig klientens egen tekst
@RestControllerAdvice
public class ErrorHandler {

    // Svarer 404, når auktionen ikke findes
    @ExceptionHandler(AuctionNotFoundException.class)
    public ProblemDetail handleAuctionNotFound() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Auktionen findes ikke");
    }

    // Svarer 400, når auktionens id ikke er et helt tal
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleInvalidAuctionId() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "auctionId skal være et helt tal");
    }
}
