package dev.franprz.battlepass.config;

/** A parsed value plus everything the parser found wrong with it. */
public record ParseResult<T>(T value, ValidationResult validation) {

    public boolean ok() {
        return value != null && !validation.hasErrors();
    }
}
