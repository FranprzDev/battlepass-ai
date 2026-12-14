package dev.franprz.battlepass.config;

/**
 * One problem found while parsing a configuration file.
 *
 * <p>{@link Severity#ERROR} blocks loading; {@link Severity#WARNING} is reported but the
 * file still loads.</p>
 */
public record ValidationIssue(Severity severity, String path, String message) {

    public enum Severity {
        ERROR,
        WARNING
    }

    public static ValidationIssue error(String path, String message) {
        return new ValidationIssue(Severity.ERROR, path, message);
    }

    public static ValidationIssue warning(String path, String message) {
        return new ValidationIssue(Severity.WARNING, path, message);
    }

    @Override
    public String toString() {
        return severity.name().toLowerCase() + " at " + (path.isEmpty() ? "<root>" : path) + ": " + message;
    }
}
