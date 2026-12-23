package dk.ek.auction.sse.model;

// Nedtællingen, som klienten selv tæller videre på. Status følger med, så klienten opdager, når en kommende auktion åbner
public record Countdown(AuctionStatus status, long secondsRemaining) {
}
