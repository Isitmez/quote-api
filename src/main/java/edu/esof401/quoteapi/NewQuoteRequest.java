package edu.esof401.quoteapi;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NewQuoteRequest(@NotBlank @Size(max = 500) String text, @NotBlank @Size(max = 100) String author) {
}
