package dev.franprz.battlepass.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/** Collects {@link ValidationIssue}s for one parsed file. */
public final class ValidationResult {

    private final List<ValidationIssue> issues = new ArrayList<>();

    public void error(String path, String message) {
        issues.add(ValidationIssue.error(path, message));
    }

    public void warning(String path, String message) {
        issues.add(ValidationIssue.warning(path, message));
    }

    public void add(ValidationIssue issue) {
        issues.add(issue);
    }

    public void addAll(ValidationResult other) {
        issues.addAll(other.issues);
    }

    public boolean hasErrors() {
        return issues.stream().anyMatch(i -> i.severity() == ValidationIssue.Severity.ERROR);
    }

    public List<ValidationIssue> errors() {
        return issues.stream()
                .filter(i -> i.severity() == ValidationIssue.Severity.ERROR)
                .collect(Collectors.toList());
    }

    public List<ValidationIssue> warnings() {
        return issues.stream()
                .filter(i -> i.severity() == ValidationIssue.Severity.WARNING)
                .collect(Collectors.toList());
    }

    public List<ValidationIssue> all() {
        return Collections.unmodifiableList(issues);
    }

    public String describe() {
        if (issues.isEmpty()) {
            return "no issues";
        }
        return issues.stream().map(ValidationIssue::toString).collect(Collectors.joining("; "));
    }
}
